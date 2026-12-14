package com.mrtgames.core.entities;

import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.spawning.ShipSpec;
import static com.mrtgames.core.entities.ShipProgress.SystemType.*;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Игрок: хранит состояние корабля, управляет движением, стрельбой, прочностью и улучшениями. */
public class Player {
    /** Размер спрайта на игровом поле; сами PNG-файлы имеют повышенное разрешение. */
    private static final Color SCAR_COLOR = new Color(0x592f28);
    private static final double SHIP_SCALE = 1.75;
    private static final int SPRITE_WIDTH = 23;
    private static final int SPRITE_HEIGHT = 22;
    /** Сохраняет прежнее положение изображения относительно координаты столкновения. */
    private static final double SPRITE_CENTER_OFFSET_Y = 3.0;
    /** Запас по краям учитывает разворот спрайта и его небольшую тряску при попадании. */
    private static final int MOVEMENT_MARGIN = 25;
    public static final int MAX_POWER_LEVEL = 5;
    private static final int MAX_SPEED = 6;
    /** Скорость задаётся в пикселях в секунду; симуляция делает 60 шагов в секунду. */
    private static final double FIXED_STEP_SECONDS = 1.0 / GamePanel.UPDATE_RATE;
    private static final double BASE_MAX_VELOCITY = 160.0;
    private static final double SPEED_UPGRADE_BONUS = 10.0;
    private static final double CLASSIC_ACCELERATION = 200.0;
    private static final double BOOST_MULTIPLIER = 1.25;
    private static final int[] DEFAULT_REQUIRED_POWER = {1, 2, 3, 4, 5, 6};
    /** Красный спрайт и тряска длятся столько же, сколько защита после попадания: 1,3 секунды. */
    private static final long DAMAGE_FEEDBACK_DURATION_NANOS = 1_300_000_000L;
    private static final double DAMAGE_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 40_000_000.0;
    private static final int DAMAGE_SHAKE_X_AMPLITUDE = 3;
    private static final int DAMAGE_SHAKE_Y_AMPLITUDE = 2;
    /** Уровни систем и прочность относятся только к текущему забегу. */
    private final ShipProgress progress = new ShipProgress();

    public ShipProgress progress() { return progress; }

    public int volleySize() {
        int count = progress.single() ? 1 : Math.min(5, 1 + progress.upgrades(VOLLEY));
        if (fault == ShipFault.GUN_JAM) count = Math.max(1, count - 1);
        return gameMode.hasLimitedAmmo() ? Math.min(count, ammo) : count;
    }

    // Подбираемые усилители добавляют урон и скорострельность независимо от размера залпа.
    public int damagePercent() {
        return (int) Math.round((100 + 15 * progress.upgrades(POWER) + 10 * powerLevel)
                * progress.evolution().damage());
    }

    public void evolve(Evolution.Hull hull, long seed) {
        progress.evolve(hull, seed);
        armor = Math.min(armor, progress.maxArmor());
    }

    private double scale() { return SHIP_SCALE * progress.evolution().size(); }

    /** Сохраняем исходный баланс первого поколения, затем плавно приближаемся к пределу. */
    private static double softLimit(double value, double start, double limit) {
        if (value <= start) return value;
        double extra = value - start;
        return start + (limit - start) * extra / (limit - start + extra);
    }

    public double volleysPerSecond() { return 1000 / fireDelay(); }

    private double fireDelay() {
        double rate = progress.evolution().rate() * (1 + .05 * Math.max(0, progress.upgrades(VOLLEY) - 4));
        double shotsPerInterval = softLimit(rate, 1.5, 2.5);
        if (fault == ShipFault.OVERHEAT) shotsPerInterval *= .60;
        return (200 - 10 * powerLevel) / shotsPerInterval;
    }

    public void resumeTimers(long elapsed) {
        if (recovering) recoveryTimer += elapsed;
        firingTimer += elapsed;
    }

    private double x;
    private double y;
    private double velocityX;
    private double velocityY;
    private double headingDegrees;
    private double flamePhase;
    private static final int COLLISION_RADIUS = (int) Math.round(8 * SHIP_SCALE);
    private int speed = 3;
    /** A/D поворачивают, W включает основной двигатель, S тормозит текущий дрейф. */
    private boolean left;
    private boolean right;
    private boolean up;
    private boolean down;
    /** Состояние стрельбы и время, когда был произведён последний выстрел. */
    private boolean firing = false;
    private long firingTimer;
    /** Рывок удваивает перемещение до отпускания клавиши Shift. */
    private boolean shifting;
    private boolean recovering = false;
    private long recoveryTimer = 0L;
    /** Игровые показатели и накопленная энергия оружия. */
    private int score = 0;
    private int powerLevel;
    private int power;
    private GameMode gameMode = GameMode.NORMAL;
    /** В обычном режиме значение -1 означает бесконечный боезапас. */
    private static final double ROUND_KG = 0.1;
    private static final double MISSILE_KG = 10;
    private static final int STARTING_MISSILES = 1;
    public int missiles = STARTING_MISSILES;

    /** Бесконечная стрельба не требует запаса патронов на борту. */
    public double payloadKg() {
        return missiles * MISSILE_KG + (gameMode.hasLimitedAmmo() ? ammo * ROUND_KG : 0);
    }

    /** Стартовая загрузка нейтральна. С ростом массы штраф плавно приближается к 30%. */
    public double thrustFactor() {
        double startingKg = STARTING_MISSILES * MISSILE_KG + Math.max(0, gameMode.getStartingAmmo()) * ROUND_KG;
        double excessKg = payloadKg() - startingKg;
        return 1 - .30 * excessKg / (120 + Math.abs(excessKg));
    }

    public void launchMissile() {
        if (missiles <= 0) return;
        missiles--;
        GamePanel.bullets.add(new Bullet(270 + headingDegrees, getX(), getY(), progress, true));
    }
    private int ammo = GameMode.NORMAL.getStartingAmmo();
    private ShipFault fault;
    private int faultTicks;
    private int regenTicks;
    private int armor = GameMode.NORMAL.getStartingArmor();
    /** Порог энергии, необходимый для перехода на каждый уровень оружия. */
    private final int[] requiredPower = DEFAULT_REQUIRED_POWER.clone();
    public final BufferedImage img;
    public final BufferedImage imgI;

    public Player() {
        this.x = GamePanel.fieldWidth() / 2.0;
        this.y = GamePanel.HEIGHT / 2.0 + 200;
        this.firingTimer = System.nanoTime();
        this.img = loadImage("/com/mrtGames/res/img/ship.png");
        this.imgI = loadImage("/com/mrtGames/res/img/ship2.png");
    }

    public int getX() {
        return (int) Math.round(this.x);
    }

    public int getY() {
        return (int) Math.round(this.y);
    }

    public int getR() {
        return (int) Math.round(COLLISION_RADIUS * progress.evolution().hitbox());
    }

    public int getScore() {
        return this.score;
    }

    public void addScore(int i) {
        this.score += i;
    }

    public void gainScore() {
        this.score += 1 + (int)(Math.random() * 5.0);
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
        progress.sealBreach();
        clearFault();
    }

    /** Повреждает корпус, уменьшает счёт на 3 очка и включает 1,3 секунды защиты и визуальной реакции на урон. */
    public void loseLife() {
        progress.damage();
        if (this.score >= 3) {
            this.score -= 3;
        }
        this.startDamageRecovery();
    }

    /** Во всех режимах сначала расходует пластину брони и сохраняет обычную неуязвимость после удара. */
    public void takeDamage() { takeDamage(null); }

    /** Тяжёлый таран может вскрыть обшивку только при прямом попадании по корпусу. */
    public void takeImpact(ShipSpec enemy, int wave) {
        boolean exposed = armor == 0;
        takeDamage(ShipFault.from(enemy.role()));
        if (exposed && (enemy.role() == ShipSpec.Role.BERSERKER || enemy.boss() != ShipSpec.Boss.NONE)) {
            progress.breach(wave);
        }
    }

    public boolean needsSystemRepair() { return fault != null || progress.breachThroughWave() > 0; }

    public ShipFault fault() { return fault; }
    public int faultTicks() { return faultTicks; }

    public void clearFault() {
        fault = null;
        faultTicks = 0;
    }

    /** Броня поглощает и удар, и неисправность. Повторный удар не продлевает таймер. */
    public void takeDamage(ShipFault incoming) {
        if (this.armor > 0) {
            --this.armor;
            this.startDamageRecovery();
            return;
        }
        this.loseLife();
        if (isDead()) clearFault();
        else if (incoming != null && fault == null) {
            fault = incoming;
            if (fault == ShipFault.EMP) shifting = false;
            faultTicks = incoming.duration;
        }
    }

    private void startDamageRecovery() {
        this.recovering = true;
        this.recoveryTimer = System.nanoTime();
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
        return !this.recovering;
    }

    /** Возвращает время начала защиты, чтобы экранный эффект начинался вместе с красным спрайтом. */
    public long getRecoveryStartedAtNanos() {
        return this.recoveryTimer;
    }

    /** Включает боковую тягу влево. */
    public void setLeft(boolean b) {
        this.left = b;
    }

    /** Включает боковую тягу вправо. */
    public void setRight(boolean b) {
        this.right = b;
    }

    /** Включает тягу вперёд вдоль текущего курса (клавиша W). */
    public void setUp(boolean b) {
        this.up = b;
    }

    /** Включает обратную тягу. */
    public void setDown(boolean b) {
        this.down = b;
    }

    public void setFiring(boolean b) {
        this.firing = b;
    }

    public void setShifting(boolean b) {
        this.shifting = b && fault != ShipFault.EMP;
    }

    public boolean getShifting() {
        return this.shifting;
    }

    /** Накапливает энергию оружия и повышает его уровень при достижении порога. */
    public void increasePower(int i) {
        if (i <= 0 || this.powerLevel >= MAX_POWER_LEVEL) {
            return;
        }
        this.power += i;
        while (this.powerLevel < MAX_POWER_LEVEL
                && this.power >= this.requiredPower[this.powerLevel]) {
            this.power -= this.requiredPower[this.powerLevel];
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
        return this.requiredPower[this.powerLevel];
    }

    /** Сбрасывает забег и выдаёт стартовые ресурсы выбранного режима. */
    public void resetForNewRun(GameMode mode) {
        this.x = (double) GamePanel.fieldWidth() / 2;
        this.y = (double) GamePanel.HEIGHT / 2 + 200;
        this.velocityX = 0.0;
        this.velocityY = 0.0;
        this.headingDegrees = 0.0;
        this.flamePhase = 0.0;
        this.speed = 3;
        this.left = false;
        this.right = false;
        this.up = false;
        this.down = false;
        this.firing = false;
        this.firingTimer = System.nanoTime();
        this.shifting = false;
        this.recovering = false;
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
        System.arraycopy(DEFAULT_REQUIRED_POWER, 0, this.requiredPower, 0, DEFAULT_REQUIRED_POWER.length);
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
                : this.requiredPower[this.powerLevel] - 1;
        this.power = Math.max(0, Math.min(maxStoredPower, power));
    }

    /** Сообщает, достигнута ли максимальная мощность оружия. */
    public boolean isPowerMaxed() {
        return this.powerLevel >= MAX_POWER_LEVEL;
    }

    /** Обновляет движение и стрельбу; этот метод вызывается фиксированным шагом симуляции. */
    public void update() {
        this.updateRotation();
        progress.tick();
        int guardians = progress.evolution().count(Evolution.Hull.GUARDIAN);
        if (guardians > 0 && armor < progress.maxArmor()) {
            if (++regenTicks >= Math.max(300, 1200 / guardians)) {
                gainArmor(1);
                regenTicks = 0;
            }
        } else regenTicks = 0;
        this.updateVelocity();
        this.updatePosition();
        this.updateRotation();
        this.flamePhase += 0.47;

        if (this.firing && ((System.nanoTime() - this.firingTimer) / 1000000L) > fireDelay()
                && (!this.gameMode.hasLimitedAmmo() || this.ammo > 0)) {
            this.firingTimer = System.nanoTime();
            int projectileCount = volleySize();
            double headingRadians = Math.toRadians(this.headingDegrees);
            double spreadX = Math.cos(headingRadians);
            double spreadY = Math.sin(headingRadians);
            double forwardX = Math.sin(headingRadians);
            double forwardY = -Math.cos(headingRadians);
            for (int projectile = 0; projectile < projectileCount; projectile++) {
                double offset = projectile - (projectileCount - 1) / 2.0;
                double sideOffset = scale() * 4 * offset;
                int spawnX = (int) Math.round(this.x + forwardX * (SPRITE_HEIGHT * scale() / 2.0)
                        + spreadX * sideOffset);
                int spawnY = (int) Math.round(this.y + SPRITE_CENTER_OFFSET_Y
                        + forwardY * (SPRITE_HEIGHT * scale() / 2.0) + spreadY * sideOffset);
                GamePanel.bullets.add(new Bullet(270.0 + 5 * offset + this.headingDegrees,
                        spawnX, spawnY, progress));
            }
            if (this.gameMode.hasLimitedAmmo()) this.ammo -= projectileCount;
            if (projectileCount > 0) GamePanel.a_fire.playPolyphonic();
        }
        if (faultTicks > 0 && --faultTicks == 0) clearFault();
        if (this.recovering && System.nanoTime() - this.recoveryTimer >= DAMAGE_FEEDBACK_DURATION_NANOS) {
            this.recovering = false;
            this.recoveryTimer = 0L;
        }
    }

    /** Тяга задаётся относительно носа. Поворот меняет направление ускорения, накопленная скорость сохраняется. */
    private void updateVelocity() {
        double boost = this.shifting ? BOOST_MULTIPLIER : 1.0;
        int horizontalInput = (this.right ? 1 : 0) - (this.left ? 1 : 0);
        int verticalInput = (this.down ? 1 : 0) - (this.up ? 1 : 0);
        double handling = softLimit((1 + progress.upgrades(HANDLING) * .10)
                * progress.evolution().handling(), 1.65, 2.2) - 1;
        double response = thrustFactor() * (fault == ShipFault.MANEUVER ? .75 : 1);
        if (horizontalInput == 0 && verticalInput == 0) {
            double drag = Math.exp(-3 * Math.max(0, handling) * response * FIXED_STEP_SECONDS);
            velocityX *= drag;
            velocityY *= drag;
            if (fault == ShipFault.DRIVE) limitSpeed(boost);
            return;
        }

        double inputLength = Math.hypot(horizontalInput, verticalInput);
        double acceleration = CLASSIC_ACCELERATION * (1 + handling) * response * boost * FIXED_STEP_SECONDS / inputLength;
        double heading = Math.toRadians(headingDegrees);
        double cos = Math.cos(heading);
        double sin = Math.sin(heading);
        velocityX += (horizontalInput * cos - verticalInput * sin) * acceleration;
        velocityY += (horizontalInput * sin + verticalInput * cos) * acceleration;

        limitSpeed(boost);
    }

    public double cruiseSpeed() {
        double maxVelocity = (BASE_MAX_VELOCITY + (this.speed - 3) * SPEED_UPGRADE_BONUS)
                * softLimit((1 + .05 * progress.upgrades(THRUST)) * progress.evolution().speed(), 1.32, 1.55);
        if (fault == ShipFault.DRIVE) maxVelocity *= .70;
        return maxVelocity * (1 + thrustFactor()) / 2;
    }

    private void limitSpeed(double boost) {
        double maxVelocity = cruiseSpeed() * boost;
        double currentSpeed = Math.hypot(this.velocityX, this.velocityY);
        if (currentSpeed > maxVelocity) {
            double scale = maxVelocity / currentSpeed;
            this.velocityX *= scale;
            this.velocityY *= scale;
        }
    }

    /** Нос корабля направлен вверх либо следует за прицелом в координатах игрового поля. */
    private void updateRotation() {
        if (!GamePanel.usesMouseAim()) {
            this.headingDegrees = 0.0;
            return;
        }
        double dx = GamePanel.mouseX - this.x;
        double dy = GamePanel.mouseY - (this.y + SPRITE_CENTER_OFFSET_Y);
        if (dx * dx + dy * dy >= 1.0) {
            this.headingDegrees = Math.toDegrees(Math.atan2(dx, -dy));
        }
    }

    /** Поле притяжения сдвигает корабль плавно, оставляя возможность выйти из зоны. */
    void pullTowards(double cx, double cy, double radius) {
        double distance = Math.hypot(cx - x, cy - y);
        if (distance < 1 || distance > radius) return;
        x += (cx - x) * .8 / distance;
        y += (cy - y) * .8 / distance;
    }

    /** Перемещает корабль по накопленной скорости и останавливает его у границы поля. */
    private void updatePosition() {
        this.x += this.velocityX * FIXED_STEP_SECONDS;
        this.y += this.velocityY * FIXED_STEP_SECONDS;
        int margin = (int) Math.ceil(MOVEMENT_MARGIN * progress.evolution().size());
        if (this.x < margin) {
            this.x = margin;
            if (this.velocityX < 0.0) this.velocityX = 0.0;
        } else if (this.x > GamePanel.fieldWidth() - margin) {
            this.x = GamePanel.fieldWidth() - margin;
            if (this.velocityX > 0.0) this.velocityX = 0.0;
        }
        if (this.y < margin) {
            this.y = margin;
            if (this.velocityY < 0.0) this.velocityY = 0.0;
        } else if (this.y > GamePanel.HEIGHT - margin) {
            this.y = GamePanel.HEIGHT - margin;
            if (this.velocityY > 0.0) this.velocityY = 0.0;
        }
    }

    /** Рисует двигатели позади повёрнутого корабля и мигающий спрайт защиты при попадании. */
    public void draw(Graphics2D g) {
        int shakeX = 0;
        int shakeY = 0;
        if (this.recovering) {
            // Смещается только изображение: координаты движения и столкновений игрока не меняются.
            double phase = (System.nanoTime() - this.recoveryTimer) * DAMAGE_SHAKE_ANGULAR_SPEED;
            shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SHAKE_X_AMPLITUDE);
            shakeY = (int) Math.round(Math.cos(phase * 1.3) * DAMAGE_SHAKE_Y_AMPLITUDE);
        }

        double drawCenterX = this.x + shakeX;
        double drawCenterY = this.y + SPRITE_CENTER_OFFSET_Y + shakeY;
        if (up && !down) drawMainEngineFlame(g, drawCenterX, drawCenterY);
        if (down && !up) drawReversePuffs(g, drawCenterX, drawCenterY);
        if (left != right) drawRotationPuffs(g, drawCenterX, drawCenterY, left ? 1 : -1);

        Graphics2D shipGraphics = (Graphics2D) g.create();
        shipGraphics.translate(drawCenterX, drawCenterY);
        shipGraphics.scale(scale(), scale());
        shipGraphics.rotate(Math.toRadians(this.headingDegrees));
        drawHull(shipGraphics, progress.evolution(), recovering ? imgI : img);
        // Три фиксированные отметины растут с числом попаданий в корпус.
        shipGraphics.setColor(SCAR_COLOR);
        for (int i = 0; i < progress.scars(); i++) {
            int x = i == 1 ? 5 : -5 + i;
            int y = i * 4 - 5;
            shipGraphics.drawLine(x, y, x + 2, y + 3);
            shipGraphics.drawLine(x + 2, y + 3, x + 1, y + 5);
        }
        if (progress.breachThroughWave() > 0) {
            shipGraphics.setColor(UiTheme.CYAN);
            int drift = (int) (flamePhase * 2) % 7;
            shipGraphics.drawLine(-6 - drift, 3 + drift, -9 - drift, 5 + drift);
        }
        if (fault != null) {
            // Искры привязаны к месту поломки на повёрнутом корпусе.
            int side = fault == ShipFault.DRIVE ? 0 : (faultTicks / 18 % 2 == 0 ? -1 : 1);
            int x0 = side * 9;
            int y0 = switch (fault) {
                case DRIVE -> 10;
                case MANEUVER -> 8;
                case OVERHEAT, GUN_JAM -> -5;
                case EMP -> 0;
            };
            for (int i = 0; i < 3; i++) {
                int age = (fault.duration - faultTicks + 5 * i) % 15;
                shipGraphics.setColor(i == 0 ? UiTheme.GOLD : UiTheme.DANGER);
                shipGraphics.fillRect(x0 + (side + i - 1) * age / 4, y0 + age / 2, 1, 2);
            }
        }
        shipGraphics.dispose();
    }

    /** Превью и боевой спрайт собираются из одних и тех же деталей. */
    public static void drawHull(Graphics2D g, Evolution model, BufferedImage sprite) {
        var hull = model.current();
        if (hull != null) {
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            for (int side : new int[]{-1, 1}) {
                var wing = (Graphics2D) g.create();
                wing.scale(side, 1);
                // Контур правой консоли зеркально повторяется слева.
                var outline = switch (hull) {
                    case INTERCEPTOR -> new int[]{3,5, 9,-12, 10,3, 7,10};
                    case DESTROYER -> new int[]{4,5, 8,-8, 10,-8, 10,-3, 13,-3, 12,8, 6,10};
                    case FORTRESS -> new int[]{3,1, 6,-6, 10,-5, 13,1, 12,8, 5,10};
                    case PHANTOM -> new int[]{4,3, 12,-8, 9,1, 13,10, 6,7};
                    case VANGUARD -> new int[]{3,0, 11,-7, 10,0, 13,5, 8,10};
                    case TITAN -> new int[]{4,2, 9,-2, 14,-2, 14,8, 11,11, 5,10};
                    case REAPER -> new int[]{4,3, 11,-2, 13,-9, 14,2, 10,9, 5,9};
                    case OVERDRIVE -> new int[]{4,3, 9,-3, 12,1, 12,10, 6,10};
                    case GUARDIAN -> new int[]{3,1, 8,-5, 12,0, 13,6, 7,10};
                    case SINGULARITY -> new int[]{4,2, 11,-4, 13,4, 9,10, 5,6};
                };
                var path = new Path2D.Double();
                path.moveTo(outline[0], outline[1]);
                for (int i = 2; i < outline.length; i += 2) path.lineTo(outline[i], outline[i + 1]);
                path.closePath();
                wing.setPaint(new java.awt.GradientPaint(6, -3, new Color(0xffc334), 11, 9, new Color(0xac3106)));
                wing.fill(path);
                wing.setColor(hull.color);
                wing.setStroke(new java.awt.BasicStroke(.65f));
                wing.draw(path);
                var clip = wing.getClip();
                wing.clip(path);
                wing.setColor(new Color(0x142b46));
                wing.fillPolygon(new int[]{7, 10, 13, 9}, new int[]{7, -5, 7, 10}, 4);
                wing.setColor(hull.color);
                wing.drawLine(9, 6, 10, -1);
                wing.setClip(clip);
                if (hull == Evolution.Hull.OVERDRIVE || hull == Evolution.Hull.TITAN) {
                    wing.setColor(new Color(0x142b46));
                    wing.fillRoundRect(7, 8, 5, 3, 2, 2);
                    wing.setColor(hull.color);
                    wing.fillRect(8, 10, 3, hull == Evolution.Hull.OVERDRIVE ? 4 : 1);
                }
                wing.dispose();
            }
        }
        if (sprite != null) g.drawImage(sprite, -SPRITE_WIDTH / 2, -SPRITE_HEIGHT / 2, SPRITE_WIDTH, SPRITE_HEIGHT, null);
        if (hull == null) return;
        g.setColor(new Color(0x142b46));
        g.fillOval(-3, -6, 6, 6);
        g.setColor(hull.color);
        g.fillOval(-2, -5, 4, 4);
        for (int i = 0; i < Math.min(4, model.mark() - 1); i++) g.fillRect(-1, 1 + i * 2, 2, 1);
        if (hull == Evolution.Hull.GUARDIAN || hull == Evolution.Hull.SINGULARITY) {
            g.setStroke(new java.awt.BasicStroke(.5f));
            g.drawOval(-13, -13, 26, 26);
        }
    }

    /** Рисует короткое красно-оранжевое пламя основного двигателя при нажатом W. */
    private void drawMainEngineFlame(Graphics2D g, double centerX, double centerY) {
        double pulse = 0.5 + 0.5 * Math.sin(this.flamePhase);
        float outerLength = (float) (7.0 + pulse * 4.0);
        Graphics2D flameGraphics = (Graphics2D) g.create();
        flameGraphics.translate(centerX, centerY);
        flameGraphics.scale(scale(), scale());
        flameGraphics.rotate(Math.toRadians(this.headingDegrees));
        drawFlameShape(flameGraphics, outerLength, 4.2f,
                new Color(235, 43, 30, 210));
        drawFlameShape(flameGraphics, outerLength * 0.72f, 2.8f,
                new Color(255, 112, 23, 235));
        drawFlameShape(flameGraphics, outerLength * 0.43f, 1.3f,
                UiTheme.GOLD);
        flameGraphics.dispose();
    }

    /** Строит узкое пламя локально за соплом, чтобы оно поворачивалось вместе с корпусом. */
    private static void drawFlameShape(Graphics2D g, float length,
            float width, Color color) {
        final float startY = 10.0f;
        Path2D.Float flame = new Path2D.Float();
        flame.moveTo(-width * 0.5f, startY);
        flame.curveTo(-width * 0.7f, startY + length * 0.35f,
                -width * 0.35f, startY + length * 0.8f, 0.0f, startY + length);
        flame.curveTo(width * 0.35f, startY + length * 0.8f,
                width * 0.7f, startY + length * 0.35f, width * 0.5f, startY);
        flame.closePath();
        g.setColor(color);
        g.fill(flame);
    }

    /** Показывает мягкие бело-голубые пшики маневрового сопла при повороте A/D. */
    private void drawRotationPuffs(Graphics2D g, double centerX, double centerY, int side) {
        double pulse = 0.5 + 0.5 * Math.sin(this.flamePhase * 1.7 + 0.8);
        Graphics2D puffGraphics = (Graphics2D) g.create();
        puffGraphics.translate(centerX, centerY);
        puffGraphics.scale(scale(), scale());
        puffGraphics.rotate(Math.toRadians(this.headingDegrees));
        for (int puff = 0; puff < 4; puff++) {
            double distance = 1.5 + puff * (1.7 + pulse * 0.5);
            int size = 4 - puff / 2;
            int alpha = 205 - puff * 38;
            int puffX = (int) Math.round(side * (9.0 + distance));
            int puffY = (int) Math.round(1.0 + distance * 0.45);
            puffGraphics.setColor(new Color(136, 215, 255, Math.max(45, alpha / 2)));
            puffGraphics.fillOval(puffX - size / 2 - 1, puffY - size / 2 - 1, size + 2, size + 2);
            puffGraphics.setColor(new Color(239, 249, 255, alpha));
            puffGraphics.fillOval(puffX - size / 2, puffY - size / 2, size, size);
        }
        puffGraphics.dispose();
    }

    /** Показывает короткие холодные струи у носа при тяге в сторону кормы. */
    private void drawReversePuffs(Graphics2D g, double centerX, double centerY) {
        double pulse = 0.5 + 0.5 * Math.sin(this.flamePhase * 1.4);
        Graphics2D puffGraphics = (Graphics2D) g.create();
        puffGraphics.translate(centerX, centerY);
        puffGraphics.scale(scale(), scale());
        puffGraphics.rotate(Math.toRadians(this.headingDegrees));
        for (int engineSide : new int[] {-1, 1}) {
            for (int puff = 0; puff < 3; puff++) {
                double distance = 1.5 + puff * (1.8 + pulse * 0.4);
                int size = 4 - puff / 2;
                int alpha = 205 - puff * 48;
                int puffX = (int) Math.round(engineSide * (3.0 + distance * 0.35));
                int puffY = (int) Math.round(-9.0 - distance);
                puffGraphics.setColor(new Color(136, 215, 255, Math.max(45, alpha / 2)));
                puffGraphics.fillOval(puffX - size / 2 - 1, puffY - size / 2 - 1,
                        size + 2, size + 2);
                puffGraphics.setColor(new Color(239, 249, 255, alpha));
                puffGraphics.fillOval(puffX - size / 2, puffY - size / 2, size, size);
            }
        }
        puffGraphics.dispose();
    }

    private static BufferedImage loadImage(String resourcePath) {
        try (InputStream input = Player.class.getResourceAsStream(resourcePath)) {
            if (input == null) return null;
            BufferedImage image = ImageIO.read(input);
            // Уменьшаем большими ступенями один раз, чтобы при поворотах не мерцали тонкие края.
            while (image != null && image.getWidth() > 320) {
                var smaller = new BufferedImage(image.getWidth() / 2, image.getHeight() / 2,
                        BufferedImage.TYPE_INT_ARGB_PRE);
                var graphics = smaller.createGraphics();
                graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                        java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(image, 0, 0, smaller.getWidth(), smaller.getHeight(), null);
                graphics.dispose();
                image = smaller;
            }
            return image;
        }
        catch (java.io.IOException e) {
            return null;
        }
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        x *= ratio;
    }
}
