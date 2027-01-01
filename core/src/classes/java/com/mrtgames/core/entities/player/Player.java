package com.mrtgames.core.entities.player;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.player.progression.RunStats.Key;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.spawning.ShipSpec;

import static com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.*;

/** Игрок: хранит состояние корабля, управляет движением, стрельбой, прочностью и улучшениями. */
public class Player {
    public double heading() { return flight.headingDegrees; }
    private int coopPower, coopRate;
    public void improveWeapon(boolean power) {
        if (power) coopPower++;
        else coopRate++;
    }
    /** Размер спрайта на игровом поле; сами PNG-файлы имеют повышенное разрешение. */
    private static final double SHIP_SCALE = 1.75;
    static final int SPRITE_HEIGHT = 22;
    static final double BARREL_SPACING = 4;
    /** Сохраняет прежнее положение изображения относительно координаты столкновения. */
    static final double SPRITE_CENTER_OFFSET_Y = 3.0;
    public static final int MAX_POWER_LEVEL = 5;
    private static final int MAX_SPEED = 6;
    private static final int[] REQUIRED_POWER = {1, 2, 3, 4, 5, 6};
    /** Красный спрайт и тряска длятся столько же, сколько защита после попадания: 1,3 секунды. */
    public static final long DAMAGE_FEEDBACK_DURATION_NANOS = 1_300_000_000L;
    /** Уровни систем и прочность относятся только к текущему забегу. */
    private final ShipProgress progress = new ShipProgress();

    public ShipProgress progress() { return progress; }

    private final Reactor reactor = new Reactor();
    public int energyPercent() { return reactor.percent(); }
    public boolean reservePower() { return reactor.reserve(); }
    public double rechargeSeconds() { return reactor.recoverySeconds(progress.loadout()); }
    private final ShipEngineering engineering = new ShipEngineering();
    private final CombatBuffs buffs = new CombatBuffs();
    public CombatBuffs buffs() { return buffs; }
    private Slot damagedSlot;

    public void rechargeForWave() {
        reactor.fill();
        engineering.reset();
        buffs.reset();
        damagedSlot = null;
    }

    /** Подсказка исчезает вместе с защитой после удара, а при ремонте — сразу. */
    public Slot recentModuleHit() {
        return recovery!=Recovery.NONE && damagedSlot != null && progress.loadout().at(damagedSlot).integrity() < 2
                ? damagedSlot : null;
    }
    public int heatPercent() { return engineering.percent(); }
    public int coolingRate() { return ShipEngineering.cooling(progress.loadout()) + buffs.coolingBonus(); }
    public boolean overheated() { return engineering.hot() || fault == ShipFault.OVERHEAT; }
    public boolean venting() { return engineering.venting(); }
    public int ventCooldown() { return engineering.cooldownSeconds(); }
    public boolean sealing() { return engineering.sealing(); }

    public enum WingState { EMPTY, OFFLINE, PASSIVE, EMP, RESERVE, SINGLE, JAMMED, AMMO, READY }

    /** Левое орудие получает первый свободный патрон после центрального залпа. */
    public WingState wingState(Slot slot) {
        if (slot != Slot.LEFT_WING && slot != Slot.RIGHT_WING) throw new IllegalArgumentException(slot.name());
        if (!progress.loadout().installed(slot)) return WingState.EMPTY;
        if (!progress.active().installed(slot)) return WingState.OFFLINE;
        if (progress.evolution().mark() < 2) return WingState.PASSIVE;
        if (fault == ShipFault.EMP) return WingState.EMP;
        if (reactor.reserve()) return WingState.RESERVE;
        if (progress.single()) return WingState.SINGLE;
        int index = centralGuns() + (slot == Slot.RIGHT_WING && progress.active().installed(Slot.LEFT_WING) ? 1 : 0);
        if (index >= availableGuns()) return WingState.JAMMED;
        return index >= volleySize() ? WingState.AMMO : WingState.READY;
    }

    private int centralGuns() {
        return Math.min(5, 1 + progress.upgrades(VOLLEY));
    }

    private int wingGuns() {
        if (reactor.reserve() || fault == ShipFault.EMP) return 0;
        if (progress.evolution().mark() < 2) return 0;
        return (progress.active().installed(Slot.LEFT_WING) ? 1 : 0)
                + (progress.active().installed(Slot.RIGHT_WING) ? 1 : 0);
    }

    private int availableGuns() {
        int count = centralGuns() + wingGuns();
        return fault == ShipFault.GUN_JAM ? Math.max(1, count - 1) : count;
    }

    /** Проверяем полный залп даже в одиночном режиме, иначе нельзя вернуться обратно. */
    public boolean canSwitchFire() {
        return gameMode.hasLimitedAmmo() && ammo > 1 && availableGuns() > 1;
    }

    public int volleySize() {
        int count = progress.single() ? 1 : availableGuns();
        return gameMode.hasLimitedAmmo() ? Math.min(count, ammo) : count;
    }

    // Подбираемые усилители добавляют урон и скорострельность независимо от размера залпа.
    public int damagePercent() { return damagePercent(progress.active()); }

    public int damagePercent(Loadout parts) {
        return (int) Math.round((100 + 20 * coopPower + 15 * progress.upgrades(POWER) + 10 * powerLevel)
                * progress.evolution().damage() * parts.damageFactor() * progress.evolution().setPower(parts) * buffs.damageFactor());
    }

    public void evolve(Evolution.Hull hull, long seed) {
        progress.evolve(hull, seed);
        armor = Math.min(armor, progress.maxArmor());
    }

    double scale() { return SHIP_SCALE * GamePanel.shipScale() * progress.evolution().size(); }

    /** Сохраняем исходный баланс первого поколения, затем плавно приближаемся к пределу. */
    static double softLimit(double value, double start, double limit) {
        if (value <= start) return value;
        double extra = value - start;
        return start + (limit - start) * extra / (limit - start + extra);
    }

    /** Выстрел разрешён строго после задержки в целых миллисекундах, на ближайшем такте. */
    public double volleysPerSecond() {
        if (volleySize() == 0) return 0;
        double ticks = Math.ceil((Math.floor(fireDelay()) + 1) * CombatClock.TICKS_PER_SECOND / 1000.0);
        return CombatClock.TICKS_PER_SECOND / ticks;
    }

    public double forwardAcceleration() { return flight.forwardAcceleration(this); }
    public double lateralAcceleration() { return flight.lateralAcceleration(this); }

    private int suppression;
    public void suppress() { suppression = 2; }
    public boolean suppressed() { return suppression > 0 && !progress.evolution().hasAbility(Evolution.Hull.VANGUARD); }

    private double fireDelay() {
        double rate = progress.evolution().rate() * (1 + .05 * Math.max(0, progress.upgrades(VOLLEY) - 4));
        double shotsPerInterval = softLimit(rate, 1.5, 2.5) * buffs.rateFactor();
        // При отказе носового модуля остаётся резервное базовое орудие.
        shotsPerInterval *= .70 + .15 * progress.loadout().at(Slot.NOSE).integrity();
        if (suppressed()) shotsPerInterval *= .8;
        if (overheated()) shotsPerInterval *= progress.evolution().mastered(Evolution.Hull.VANGUARD) ? .8 : .60;
        return (200 - 10 * powerLevel) / (shotsPerInterval * (1 + .12 * coopRate));
    }

    private static final int COLLISION_RADIUS = (int) Math.round(8 * SHIP_SCALE);
    final ShipFlight flight = new ShipFlight();
    private int speed = 3;
    /** Состояние стрельбы и время, когда был произведён последний выстрел. */
    private boolean firing = false;
    private long firingTimer;
    public enum Recovery { NONE, ARMOR, HULL, RESPAWN }
    private Recovery recovery=Recovery.NONE;
    private long recoveryTimer = 0L;
    /** Игровые показатели и накопленная энергия оружия. */
    private int score = 0;
    private int powerLevel;
    private int power;
    private GameMode gameMode = GameMode.NORMAL;
    private static final double ROUND_KG = 0.1;
    private static final double MISSILE_KG = 10;
    private static final int STARTING_MISSILES = 1;
    public int missiles = STARTING_MISSILES;

    /** Бесконечная стрельба не требует запаса патронов на борту. */
    public double payloadKg() { return payloadKg(progress.loadout()); }

    public double payloadKg(Loadout parts) {
        return parts.massKg() + missiles * MISSILE_KG + (gameMode.hasLimitedAmmo() ? ammo * ROUND_KG : 0);
    }

    /** Стартовая загрузка нейтральна. С ростом массы штраф плавно приближается к 30%. */
    public double thrustFactor() { return thrustFactor(progress.active(), payloadKg()); }

    public double thrustFactor(Loadout parts) {
        return thrustFactor(parts, payloadKg(parts));
    }

    private double thrustFactor(Loadout parts, double kg) {
        double startingKg = STARTING_MISSILES * MISSILE_KG + Math.max(0, gameMode.getStartingAmmo()) * ROUND_KG;
        double excessKg = kg - startingKg;
        double penalty = excessKg > 0 && progress.evolution().hasAbility(Evolution.Hull.TITAN) ? .15 : .30;
        if (excessKg > 0 && progress.evolution().mastered(Evolution.Hull.TITAN)) penalty = 0;
        return parts.thrustFactor() * (1 - penalty * excessKg / (120 + Math.abs(excessKg)));
    }

    public void launchMissile() {
        if (missiles <= 0) return;
        missiles--;
        Sfx.MISSILE.play();
        progress.stats().add(Key.FIRED, 1);
        flight.fired(1);
        // Обе установки используют общий боезапас. На одно нажатие уходит одна ракета.
        boolean left = progress.evolution().mark() >= 3 && progress.active().installed(Slot.LEFT_SIDE);
        boolean right = progress.evolution().mark() >= 3 && progress.active().installed(Slot.RIGHT_SIDE);
        Slot pod = left && (!right || (missiles & 1) == 0) ? Slot.LEFT_SIDE : right ? Slot.RIGHT_SIDE : null;
        double side = pod == null ? 0 : (pod == Slot.LEFT_SIDE ? -12 : 12) * scale();
        double angle = Math.toRadians(flight.headingDegrees);
        GamePanel.bullets.add(new Bullet(270 + flight.headingDegrees,
                getX() + (int)Math.round(side*Math.cos(angle)), getY() + (int)Math.round(side*Math.sin(angle)), progress, true, pod));
    }

    /** В Easy и Normal значение -1 означает бесконечный боезапас. */
    private int ammo = GameMode.NORMAL.getStartingAmmo();
    private ShipFault fault;
    private int faultTicks, faultDuration;
    private int regenTicks;
    private int armor = GameMode.NORMAL.getStartingArmor();

    public Player() {
        this.firingTimer = CombatClock.nanos();
    }

    public void separate(double dx,double dy) {
        int margin=ShipFlight.movementMargin(progress.evolution().size());
        flight.x=Math.max(margin,Math.min(GamePanel.fieldWidth()-margin,flight.x+dx));
        flight.y=Math.max(margin,Math.min(GamePanel.HEIGHT-margin,flight.y+dy));
    }

    public double renderX() { return flight.x; }
    public double renderY() { return flight.y; }

    public int getX() {
        return (int) Math.round(flight.x);
    }

    public int getY() {
        return (int) Math.round(flight.y);
    }

    /** Бонус должен оставаться доступным и после роста корабля при эволюции. */
    public static int pickupMargin() {
        return ShipFlight.movementMargin(Evolution.MAX_SIZE);
    }

    public int getR() {
        return (int) Math.round(COLLISION_RADIUS * GamePanel.shipScale() * progress.evolution().hitbox());
    }

    public int getScore() {
        return this.score;
    }

    public void addScore(int i) {
        this.score += i;
    }

    /** Эквивалент оставшихся попаданий для старого поля в файле профиля. */
    public int getLives() {
        return (progress.hp() + ShipProgress.HIT - 1) / ShipProgress.HIT;
    }

    public int getAmmo() {
        return this.ammo;
    }

    public int getArmor() {
        return this.armor;
    }

    public void gainLife() {
        progress.repair();
        engineering.repair();
        progress.sealBreach();
        clearFault();
    }

    /** Повреждает корпус, уменьшает счёт на 3 очка и включает 1,3 секунды защиты и визуальной реакции на урон. */
    public void loseLife() {
        progress.damage();
        buffs.hullHit(progress.hp(), progress.maxHp());
        if (this.score >= 3) {
            this.score -= 3;
        }
        startRecovery(Recovery.HULL);
    }

    /** Во всех режимах сначала расходует пластину брони и сохраняет обычную неуязвимость после удара. */
    public void takeDamage() { takeDamage(null); }

    /** Тяжёлый таран может вскрыть обшивку только при прямом попадании по корпусу. */
    public void takeImpact(ShipSpec enemy, int wave) {
        boolean exposed = armor == 0;
        takeDamage(ShipFault.from(enemy.role()));
        if (isDead()) progress.stats().destroyedBy(enemy.role().name());
        if (exposed && (enemy.role() == ShipSpec.Role.BERSERKER || enemy.boss() != ShipSpec.Boss.NONE)) {
            progress.breach(wave);
        }
    }

    public boolean needsSystemRepair() { return fault != null || progress.loadout().needsRepair() || progress.breachThroughWave() > 0; }

    public ShipFault fault() { return fault; }
    public int faultTicks() { return faultTicks; }
    public int faultDuration() { return faultDuration; }

    /** Угол контакта переводится в локальные координаты корабля. */
    public void takeImpact(ShipSpec enemy, int wave, double x, double y) {
        if (armor > 0 || progress.active() == Loadout.STOCK) {
            takeImpact(enemy, wave);
            return;
        }
        double angle = Math.atan2(y-flight.y, x-flight.x) - Math.toRadians(flight.headingDegrees);
        double lateral = Math.cos(angle), forward = -Math.sin(angle);
        Slot slot;
        if (Math.abs(lateral) < .35) slot = forward > 0 ? Slot.NOSE : Slot.STERN;
        else if (Math.abs(lateral) < .65) slot = forward > 0 ? Slot.COCKPIT : Slot.HULL;
        else if (forward > 0) slot = lateral < 0 ? Slot.LEFT_WING : Slot.RIGHT_WING;
        else slot = lateral < 0 ? Slot.LEFT_SIDE : Slot.RIGHT_SIDE;
        // Локальное повреждение заменяет случайный сбой того же столкновения.
        if (progress.active().installed(slot)) {
            progress.damageModule(slot);
            takeDamage();
            damagedSlot = slot;
            if (isDead()) progress.stats().destroyedBy(enemy.role().name());
        } else takeImpact(enemy, wave);
    }

    /** Лёгкий выстрел не ломает модули. Залп босса действует как прямое попадание. */
    public void takeEnemyShot(ShipSpec source, int wave, double x, double y) {
        if (source.boss() != ShipSpec.Boss.NONE) {
            takeImpact(source, wave, x, y);
        } else if (armor > 0) {
            takeDamage();
        } else {
            Sfx.DAMAGE.play();
            progress.lightShot();
            buffs.hullHit(progress.hp(), progress.maxHp());
            startRecovery(Recovery.HULL);
            if (isDead()) {
                clearFault();
                progress.stats().destroyedBy(source.role().name());
            }
        }
    }

    public void clearFault() {
        suppression = 0;
        fault = null;
        faultTicks = faultDuration = 0;
    }

    /** Броня поглощает и удар, и неисправность. Повторный удар не продлевает таймер. */
    public void takeDamage(ShipFault incoming) {
        if (this.armor > 0) {
            Sfx.ARMOR.play();
            progress.stats().add(Key.BLOCKED, 1);
            --this.armor;
            buffs.plateLost();
            startRecovery(Recovery.ARMOR);
            return;
        }
        Sfx.DAMAGE.play();
        this.loseLife();
        if (isDead()) clearFault();
        else if (incoming != null && fault == null && !(incoming == ShipFault.EMP && progress.evolution().mastered(Evolution.Hull.PHANTOM))) {
            fault = incoming;
            if (fault == ShipFault.EMP) {
                flight.shifting = false;
                reactor.emp();
            }
            faultTicks = progress.evolution().hasAbility(Evolution.Hull.PHANTOM) ? incoming.duration * 7 / 10 : incoming.duration;
            if (fault == ShipFault.EMP || fault == ShipFault.MANEUVER)
                faultTicks = ShipEngineering.stabilizedDuration(progress.loadout(), faultTicks);
            faultDuration = faultTicks;
        }
    }

    public Recovery recovery() { return recovery; }

    public long recoveryElapsedNanos() {
        return recovery!=Recovery.NONE ? Math.max(0L,CombatClock.nanos()-recoveryTimer) : -1L;
    }

    public long hitElapsedNanos() {
        return recovery==Recovery.RESPAWN ? -1L : recoveryElapsedNanos();
    }

    private void startRecovery(Recovery reason) {
        recovery=reason;
        damagedSlot = null;
        this.recoveryTimer = CombatClock.nanos();
    }

    /** В Hardcore ящик даёт больше патронов по мере роста залпа, даже при пустом магазине. */
    public int collectAmmo() {
        int amount = gameMode.getAmmoPickupAmount();
        if (gameMode == GameMode.HARDCORE) {
            amount += 10 * Math.min(4, progress.upgrades(VOLLEY));
        }
        return gainAmmo(amount);
    }

    /** Защищаем счётчик от переполнения в долгом забеге. */
    public int gainAmmo(int amount) {
        if (!this.gameMode.hasLimitedAmmo() || amount <= 0) return 0;
        int previousAmmo = this.ammo;
        this.ammo = (int) Math.min(Integer.MAX_VALUE, (long) this.ammo + amount);
        return this.ammo - previousAmmo;
    }

    /** Восстанавливает броню до предела, заданного режимом и уровнем брони. */
    public int gainArmor(int amount) {
        if (amount <= 0) return 0;
        int previousArmor = this.armor;
        this.armor = Math.min(progress.maxArmor(), this.armor + amount);
        return this.armor - previousArmor;
    }

    public void gainSpeed() {
        if (this.speed < MAX_SPEED) {
            ++this.speed;
        }
    }

    public int getSpeed() {
        return this.speed;
    }

    public boolean isDead() {
        return progress.hp() <= 0;
    }

    public boolean isVulnerable() {
        return recovery==Recovery.NONE;
    }

    /** Включает боковую тягу влево. */
    public void setLeft(boolean b) {
        flight.left = b;
    }

    /** Включает боковую тягу вправо. */
    public void setRight(boolean b) {
        flight.right = b;
    }

    /** Включает тягу вперёд вдоль текущего курса (клавиша W). */
    public void setUp(boolean b) {
        flight.up = b;
    }

    /** Включает обратную тягу. */
    public void setDown(boolean b) {
        flight.down = b;
    }

    public void setFiring(boolean b) {
        this.firing = b;
    }

    public void setWorldRelative(boolean enabled) { flight.worldRelative = enabled; }

    public void setShifting(boolean b) {
        flight.shifting = b && fault != ShipFault.EMP && (flight.shifting || reactor.canBoost());
    }

    public float engineDemand() {
        if (flight.up==flight.down && flight.left==flight.right) return 0;
        float power=flight.up!=flight.down ? (flight.up ? .75f : .45f) : .35f;
        return flight.shifting ? 1f : power;
    }

    public boolean getShifting() {
        return flight.shifting;
    }

    /** Накапливает энергию оружия и повышает его уровень при достижении порога. */
    public void increasePower(int i) {
        if (i <= 0 || this.powerLevel >= MAX_POWER_LEVEL) {
            return;
        }
        this.power += i;
        while (this.powerLevel < MAX_POWER_LEVEL
                && this.power >= REQUIRED_POWER[this.powerLevel]) {
            this.power -= REQUIRED_POWER[this.powerLevel];
            ++this.powerLevel;
        }
        if (this.powerLevel >= MAX_POWER_LEVEL) {
            this.power = 0;
        }
    }

    public int getPowerLevel() {
        return this.powerLevel;
    }

    public int getPower() {
        return this.power;
    }

    public int getRequiredPower() {
        return REQUIRED_POWER[this.powerLevel];
    }

    /** Возвращает пилота в строй с прежним счётом, развитием и боезапасом. */
    public void reviveForWave(int wave, double position) {
        if (!isDead()) return;
        progress.revive();
        progress.beginWave(wave);
        flight.reset();
        resizeField(position);
        clearFault();
        rechargeForWave();
        firing = false;
        startRecovery(Recovery.RESPAWN);
    }

    /** Аварийный ремонт на месте: боезапас, опыт и оборудование сохраняются. */
    public void rescue() {
        if (!isDead()) return;
        progress.rescue();
        clearFault();
        firing = false;
        setUp(false); setDown(false); setLeft(false); setRight(false);
        startRecovery(Recovery.RESPAWN);
    }

    /** Сбрасывает забег и выдаёт стартовые ресурсы выбранного режима. */
    public void resetForNewRun(GameMode mode) {
        flight.reset();
        rechargeForWave();
        speed = 3;
        this.firing = false;
        this.firingTimer = CombatClock.nanos();
        recovery=Recovery.NONE;
        this.recoveryTimer = 0L;
        this.score = 0;
        this.powerLevel = 0;
        this.power = 0;
        this.gameMode = mode == null ? GameMode.NORMAL : mode;
        progress.reset(this.gameMode);
        clearFault();
        regenTicks = 0;
        missiles = STARTING_MISSILES;
        this.ammo = this.gameMode.getStartingAmmo();
        this.armor = this.gameMode.getStartingArmor();
    }

    /** Восстанавливает постоянные характеристики корабля из контрольного пункта волны. */
    public void restoreFromCheckpoint(ShipProgress.Snapshot saved, int score, int powerLevel, int power, int speed,
            GameMode mode, int ammo, int armor) {
        this.resetForNewRun(mode);
        progress.restore(this.gameMode, saved);
        this.score = Math.max(0, score);
        this.powerLevel = Math.max(0, Math.min(MAX_POWER_LEVEL, powerLevel));
        this.speed = Math.max(3, Math.min(MAX_SPEED, speed));
        this.ammo = this.gameMode.hasLimitedAmmo()
                ? Math.max(0, ammo)
                : this.gameMode.getStartingAmmo();
        this.armor = Math.max(0, Math.min(progress.maxArmor(), armor));
        int maxStoredPower = this.powerLevel == MAX_POWER_LEVEL
                ? 0
                : REQUIRED_POWER[this.powerLevel] - 1;
        this.power = Math.max(0, Math.min(maxStoredPower, power));
    }

    /** Сообщает, достигнута ли максимальная мощность оружия. */
    public boolean isPowerMaxed() {
        return this.powerLevel >= MAX_POWER_LEVEL;
    }

    /** Обновляет движение и стрельбу; этот метод вызывается фиксированным шагом симуляции. */
    public void update() {
        if (suppression > 0) suppression--;
        progress.tick();
        double threshold = .75 * cruiseSpeed() / CombatClock.TICKS_PER_SECOND;
        buffs.tick(stepX() * stepX() + stepY() * stepY() >= threshold * threshold);
        engineering.tick(progress, reactor, fault, buffs.coolingBonus());
        int guardians = progress.evolution().count(Evolution.Hull.GUARDIAN);
        if (guardians > 0 && armor < progress.maxArmor()) {
            int recharge = (armor == 0 && progress.evolution().hasAbility(Evolution.Hull.GUARDIAN))
                    || (armor == 1 && progress.evolution().mastered(Evolution.Hull.GUARDIAN)) ? 2 : 1;
            regenTicks += recharge;
            if (regenTicks >= Math.max(300, 1200 / guardians)) {
                gainArmor(1);
                regenTicks = 0;
            }
        } else regenTicks = 0;
        flight.advance(this);
        flight.shifting = reactor.tick(progress.loadout(), flight.shifting, fault == ShipFault.EMP);

        if (this.firing && ((CombatClock.nanos() - this.firingTimer) / 1000000L) > fireDelay()
                && (!this.gameMode.hasLimitedAmmo() || this.ammo > 0)) {
            this.firingTimer = CombatClock.nanos();
            int projectileCount = volleySize();
            double headingRadians = Math.toRadians(flight.headingDegrees);
            double spreadX = Math.cos(headingRadians);
            double spreadY = Math.sin(headingRadians);
            double forwardX = Math.sin(headingRadians);
            double forwardY = -Math.cos(headingRadians);
            int central = Math.min(projectileCount, centralGuns());
            for (int projectile = 0; projectile < projectileCount; projectile++) {
                boolean wing = projectile >= central;
                int side = projectile == central && progress.active().installed(Slot.LEFT_WING) ? -1 : 1;
                Slot mount = !wing ? Slot.NOSE : side < 0 ? Slot.LEFT_WING : Slot.RIGHT_WING;
                double offset = wing ? side : projectile - (central - 1) / 2.0;
                double sideOffset = scale() * (wing ? 9 * side : BARREL_SPACING * offset);
                int spawnX = (int) Math.round(flight.x + forwardX * (SPRITE_HEIGHT * scale() / 2.0)
                        + spreadX * sideOffset);
                int spawnY = (int) Math.round(flight.y + SPRITE_CENTER_OFFSET_Y
                        + forwardY * (SPRITE_HEIGHT * scale() / 2.0) + spreadY * sideOffset);
                GamePanel.bullets.add(new Bullet(270.0 + 5 * offset + flight.headingDegrees,
                        spawnX, spawnY, progress, false, mount));
            }
            // Учитываем только реально выпущенные боковые снаряды, включая неполный залп в Hardcore.
            reactor.fire(projectileCount - central);
            engineering.volley(projectileCount, progress, reactor, fault);
            if (this.gameMode.hasLimitedAmmo()) this.ammo -= projectileCount;
            if (projectileCount > 0) {
                progress.stats().add(Key.FIRED, projectileCount);
                flight.fired(projectileCount);
                Sfx.FIRE.play();
            }
        }
        if (faultTicks > 0 && --faultTicks == 0) clearFault();
        if (recovery!=Recovery.NONE && CombatClock.nanos() - this.recoveryTimer >= DAMAGE_FEEDBACK_DURATION_NANOS) {
            recovery=Recovery.NONE;
            this.recoveryTimer = 0L;
        }
    }

    /** Скорость в координатах арены за один такт независимо от поворота корпуса. */
    public double stepX() { return flight.stepX(); }
    public double stepY() { return flight.stepY(); }

    public double cruiseSpeed() { return flight.cruiseSpeed(this); }

    /** Внешнее притяжение босса действует без изменения направления тяги. */
    public void pullTowards(double cx, double cy, double radius) { flight.pullTowards(cx, cy, radius); }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        flight.x *= ratio;
    }
}
