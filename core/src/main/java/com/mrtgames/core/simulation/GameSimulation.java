package com.mrtgames.core.simulation;

import com.mrtgames.core.spawning.RivalFleet;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.Enemy;
import com.mrtgames.core.entities.Perk;
import com.mrtgames.core.entities.BossEncounter;
import com.mrtgames.core.entities.Evolution;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.Rival;
import com.mrtgames.core.ui.UiTheme;
import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Содержит один шаг игровой логики; GamePanel вызывает его с фиксированной частотой отдельно от рисования.
 * Сущности и экраны пока доступны через общее состояние GamePanel для совместимости.
 */
public final class GameSimulation {
    // Относительные веса бонусов; недоступные для текущего игрока типы исключаются из выбора.
    private static final double ENEMY_POWER_UP_DROP_CHANCE = 0.22;
    private static final int EXTRA_LIFE_WEIGHT = 20;
    private static final int DOUBLE_POWER_WEIGHT = 25;
    private static final int POWER_WEIGHT = 15;
    private static final int SLOW_DOWN_WEIGHT = 12;
    private static final int SCORE_WEIGHT = 8;
    private static final int DOUBLE_DAMAGE_WEIGHT = 6;
    private static final int TRIPLE_DAMAGE_WEIGHT = 5;
    private static final int SPEED_WEIGHT = 9;
    private static final int CRITICAL_AMMO = 187;
    private static final int LOW_AMMO = 375;
    private static final int AMMO_WEIGHT = 28;
    private static final int LOW_AMMO_WEIGHT = 44;
    private static final int CRITICAL_AMMO_WEIGHT = 64;
    private static final int ARMOR_WEIGHT = 12;

    // Время начала волны хранится в наносекундах боя, длительность для HUD — в миллисекундах.
    private long waveStartTimer;
    private long waveStartTimerDiff;
    private int waveNumber;
    private RivalFleet fleet = RivalFleet.EMPTY;
    public RivalFleet fleet() { return fleet; }
    private long runSeed;
    public long runSeed() { return runSeed; }
    private int supplyTicks;

    public Rival rival() { return fleet.leader(); }

    private boolean waveStart = true;
    private static final int WAVE_DELAY = 3000;
    private static final int CARRIED_PICKUPS = 12;
    // Временные усиления игрока и эффекты замедления мира.
    private long slowDownTimer;
    private long slowDownTimerDiff;
    private static final int SLOW_DOWN_LENGTH = 6000;
    private boolean boostHeld;
    private long shiftTimer;
    private long shiftDiffTimer;
    private static final int SHIFT_LENGTH = 8000;
    // Удаления в ArrayList выполняются пакетно, чтобы не сдвигать хвост списка для каждой сущности.
    private static final Predicate<Bullet> OUT_OF_BOUNDS_BULLET = Bullet::update;
    private static final Predicate<Bullet> CONSUMED_BULLET = Bullet::isConsumed;
    private static final Predicate<Enemy> DEAD_ENEMY = Enemy::isDead;
    private static final Predicate<PowerUp> REMOVED_POWER_UP = PowerUp::shouldRemove;
    private static final Predicate<Explosion> FINISHED_EXPLOSION = Explosion::update;
    private static final Predicate<PickupEffect> FINISHED_PICKUP_EFFECT = PickupEffect::update;
    private static final Predicate<Text> FINISHED_TEXT = Text::update;
    private final ArrayList<Enemy> defeatedEnemies = new ArrayList<>();

    /** Сбрасывает номер и таймеры волн, замедления врагов и ускоренного рывка. */
    public void reset() {
        waveStartTimer = 0L;
        waveStartTimerDiff = 0L;
        waveNumber = 0;
        runSeed = ThreadLocalRandom.current().nextLong();
        fleet = RivalFleet.EMPTY;
        boostHeld = false;
        supplyTicks = 0;
        waveStart = true;
        slowDownTimer = 0L;
        slowDownTimerDiff = 0L;
        shiftTimer = 0L;
        shiftDiffTimer = 0L;
        defeatedEnemies.clear();
    }

    /** Подготавливает новый забег так, чтобы первый шаг начался с указанной сохранённой волны. */
    public void resumeAtWave(int wave, RivalFleet savedFleet, long seed) {
        if (wave < 1) {
            reset();
            return;
        }
        reset();
        runSeed = seed;
        fleet = savedFleet;
        waveNumber = wave - 1;
    }

    /** Запускает отсчёт перед волной и обновляет контрольную точку забега. */
    public void beginWave(int number) {
        // Оставляем свежие жетоны. Внутри волны бонусы по-прежнему не исчезают по таймеру.
        int excess = GamePanel.powerUps.size() - CARRIED_PICKUPS;
        if (excess > 0) GamePanel.powerUps.subList(0, excess).clear();
        GamePanel.player.clearFault();
        GamePanel.player.progress().beginWave(number);
        waveNumber = number;
        waveStart = false;
        waveStartTimer = CombatClock.nanos();
        waveStartTimerDiff = 0L;
        GamePanel.saveProgress();
    }

    public int getWaveNumber() {
        return waveNumber;
    }

    /** Удержание кнопки через паузу не перезапускает восьмисекундный рывок. */
    public void setBoostHeld(boolean held) {
        if (boostHeld == held) return;
        boostHeld = held;
        GamePanel.player.setShifting(held);
        shiftTimer = GamePanel.player.getShifting() ? CombatClock.nanos() : 0L;
        shiftDiffTimer = 0L;
    }

    public long getWaveStartTimer() {
        return waveStartTimer;
    }

    public long getWaveStartTimerDiff() {
        return waveStartTimerDiff;
    }

    public int getWaveDelay() {
        return WAVE_DELAY;
    }

    public boolean isSlowDownActive() {
        return slowDownTimer != 0L;
    }

    public long getSlowDownTimerDiff() {
        return slowDownTimerDiff;
    }

    public int getSlowDownLength() {
        return SLOW_DOWN_LENGTH;
    }

    public boolean isShiftActive() {
        return shiftTimer != 0L;
    }

    public long getShiftDiffTimer() {
        return shiftDiffTimer;
    }

    public int getShiftLength() {
        return SHIFT_LENGTH;
    }

    /** Выполняет один шаг симуляции: волны, движение, столкновения, бонусы и таймеры эффектов. */
    public void update() {
        CombatClock.advance();
        double dy;
        double dx;
        int i;
        int px;
        int i2;
        // Новая волна начинается после уничтожения всех врагов; перед следующим составом есть пауза.
        if (waveStartTimer == 0L && GamePanel.enemies.isEmpty()) {
            beginWave(waveNumber + 1);
        } else if (waveStartTimer != 0L) {
            waveStartTimerDiff = (CombatClock.nanos() - waveStartTimer) / 1000000L;
            if (waveStartTimerDiff >= WAVE_DELAY) {
                waveStart = true;
                waveStartTimer = 0L;
                waveStartTimerDiff = 0L;
            }
        }
        if (waveStart && GamePanel.enemies.isEmpty()) {
            CreateNewEnemies.spawnFleet(GamePanel.enemies, waveNumber, fleet, runSeed);
        }
        GamePanel.player.update();
        // Если боец остался без патронов против крепкого врага, через 6 секунд появится один запас.
        if (GamePanel.getGameMode().hasLimitedAmmo() && GamePanel.player.getAmmo() == 0 && !GamePanel.enemies.isEmpty()) {
            if (++supplyTicks >= 360) {
                supplyTicks = 0;
                // На широкой арене далёкий ящик не должен блокировать помощь у другого края.
                double pilotX = GamePanel.player.getX();
                double reach = GamePanel.WIDTH / 2.0;
                if (GamePanel.powerUps.stream().noneMatch(p -> p.getType() == PowerUp.TYPE_AMMO
                        && !p.shouldRemove() && Math.abs(p.getX() - pilotX) <= GamePanel.WIDTH)) {
                    double center = GamePanel.fieldWidth() / 2.0;
                    double supplyX = Math.max(pilotX - reach, Math.min(center, pilotX + reach));
                    GamePanel.powerUps.add(new PowerUp(PowerUp.TYPE_AMMO, supplyX, GamePanel.HEIGHT / 2.0));
                }
            }
        } else {
            supplyTicks = 0;
        }
        GamePanel.bullets.removeIf(OUT_OF_BOUNDS_BULLET);
        for (int index = 0, size = GamePanel.enemies.size(); index < size; index++) {
            GamePanel.enemies.get(index).update();
        }
        for (int powerUpIndex = 0; powerUpIndex < GamePanel.powerUps.size(); powerUpIndex++) {
            var pickup = GamePanel.powerUps.get(powerUpIndex);
            pickup.attract(GamePanel.player.getX(), GamePanel.player.getY(),
                    GamePanel.player.progress().evolution().count(Evolution.Hull.SINGULARITY));
            pickup.update();
        }
        // Проверяем попадание каждого снаряда во врагов; квадрат расстояния избавляет от корня.
        block2: for (i2 = 0; i2 < GamePanel.bullets.size(); ++i2) {
            Bullet b = GamePanel.bullets.get(i2);
            double bx = b.getX();
            double by = b.getY();
            double br = b.getR();
            for (int j = 0; j < GamePanel.enemies.size(); ++j) {
                Enemy e = GamePanel.enemies.get(j);
                var part = e.contact(bx, by, br);
                if (part == BossEncounter.Part.MISS || !b.registerHit(e)) continue;
                e.hitByShot(GamePanel.player.damagePercent() * (b.missile ? 4 : 1), part);
                GamePanel.a_hit.sound();
                if (b.isConsumed()) continue block2;
            }
            for (int powerUpIndex = 0; powerUpIndex < GamePanel.powerUps.size(); powerUpIndex++) {
                PowerUp powerUp = GamePanel.powerUps.get(powerUpIndex);
                if (powerUp.isDestroyed() || powerUp.isCollected()) continue;
                double dx2 = bx - powerUp.getX();
                double dy2 = by - powerUp.getY();
                double radii = br + powerUp.getBulletHitRadius();
                if (dx2 * dx2 + dy2 * dy2 >= radii * radii) continue;
                boolean destroyed = powerUp.hitByBullet();
                b.consume();
                GamePanel.a_hit.sound();
                if (destroyed) {
                    GamePanel.pickupEffects.add(new PickupEffect(
                            powerUp.getX(), powerUp.getY(), powerUp.getColor()));
                }
                continue block2;
            }
        }
        GamePanel.bullets.removeIf(CONSUMED_BULLET);
        // Удаляем погибших врагов и запускаем их эффекты после столкновений со снарядами.
        defeatedEnemies.clear();
        for (i2 = 0; i2 < GamePanel.enemies.size(); ++i2) {
            Enemy enemy = GamePanel.enemies.get(i2);
            if (enemy.isDead()) defeatedEnemies.add(enemy);
        }
        GamePanel.enemies.removeIf(DEAD_ENEMY);
        for (i2 = 0; i2 < defeatedEnemies.size(); ++i2) {
            Enemy e = defeatedEnemies.get(i2);
            var entry = e.rivalLevel() > 0 ? fleet.find(e.spec().seed()) : null;
            if (entry != null && !entry.dead()) {
                var rival = entry.rival();
                int bounty = 25 * rival.level();
                GamePanel.player.addScore(bounty);
                GamePanel.texts.add(new Text(e.getX(), e.getY(), 1800, rival.name() + "  +" + bounty, UiTheme.GOLD));
                fleet = fleet.record(rival, new RivalFleet.Meeting(waveNumber, RivalFleet.Outcome.DESTROYED, false));
            }
            if (e.boss() != null) rewardBoss(e);
            this.tryDropPowerUp(e);
            if (ThreadLocalRandom.current().nextDouble() < .08) GamePanel.powerUps.add(new PowerUp(PowerUp.TYPE_MISSILE, e.getX(), e.getY()));
            GamePanel.player.addScore(e.reward());
            GamePanel.player.progress().onKill(e.boss() != null);
            GamePanel.player.progress().earn(e.experience(), runSeed);
            GamePanel.a_dead.sound();
            int firstFragment = GamePanel.enemies.size();
            e.explode();
            applyPerks(e, firstFragment);
            GamePanel.explosions.add(new Explosion(e.getX(), e.getY(), e.getR(), e.getR() + 30));
        }
        defeatedEnemies.clear();
        // Сначала завершаем проверки столкновений, затем переключаем состояние экрана.
        if (GamePanel.player.isVulnerable()) {
            px = GamePanel.player.getX();
            int py = GamePanel.player.getY();
            int pr = GamePanel.player.getR();
            for (i = 0; i < GamePanel.enemies.size(); ++i) {
                Enemy e = GamePanel.enemies.get(i);
                double ex = e.getX();
                double ey = e.getY();
                var part = e.contact(px, py, pr);
                if (part == BossEncounter.Part.MISS) continue;
                e.hit(100, part);
                boolean brokePlate = GamePanel.player.getArmor() > 0;
                GamePanel.player.takeImpact(e.spec(), waveNumber);
                var known = fleet.find(e.spec().seed());
                boolean eligible = e.rivalLevel() > 0 ? known != null && !known.dead()
                        : known == null && fleet.active().size() < 3;
                Rival promoted = eligible ? e.retreatAfterHit(known == null ? null : known.rival(), brokePlate) : null;
                if (promoted != null) {
                    // Отступление не считается победой: нет очков, распада и добычи.
                    fleet = fleet.record(promoted, e.escapeRecord(waveNumber));
                    GamePanel.enemies.remove(i);
                    GamePanel.texts.add(new Text(ex, ey, 1700, promoted.name() + " ESCAPED", UiTheme.GOLD));
                }
                GamePanel.a_hit.sound();
                break;
            }
        }
        px = GamePanel.player.getX();
        int py = GamePanel.player.getY();
        int pr = GamePanel.player.getR();
        // Проверяем подбор плавающих бонусов; собранные и уничтоженные удалятся после прохода.
        for (i = 0; i < GamePanel.powerUps.size(); ++i) {
            int j;
            PowerUp p = GamePanel.powerUps.get(i);
            if (p.isDestroyed() || p.isCollected()) continue;
            double x = p.getX();
            double y = p.getY();
            double r = p.getR();
            dx = (double)px - x;
            dy = (double)py - y;
            double radii = (double) pr + r;
            double distanceSquared = dx * dx + dy * dy;
            if (!(distanceSquared < radii * radii)) continue;
            int type = p.getType();
            if (type == PowerUp.TYPE_MISSILE && GamePanel.player.missiles < Integer.MAX_VALUE) {
                GamePanel.player.missiles++;
                showPickupFeedback(p, "+1 MISSILE");
                GamePanel.a_pickup.sound();
            }
            if (type == 1) {
                boolean damaged = GamePanel.player.needsSystemRepair();
                GamePanel.player.gainLife();
                showPickupFeedback(p, damaged ? "SYSTEMS REPAIRED" : "HULL REPAIR");
                GamePanel.a_pickup.sound();
            }
            if (type == 2) {
                GamePanel.player.increasePower(1);
                showPickupFeedback(p, "POWER UP");
                GamePanel.a_powerup.sound();
            }
            if (type == 3) {
                GamePanel.player.increasePower(2);
                showPickupFeedback(p, "DOUBLE POWER");
                GamePanel.a_powerup.sound();
            }
            if (type == 4) {
                this.slowDownTimer = CombatClock.nanos();
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setSlow(true);
                }
                showPickupFeedback(p, "SLOW TIME");
                GamePanel.a_pickup.sound();
            }
            if (type == 5) {
                int previousScore = GamePanel.player.getScore();
                GamePanel.player.gainScore();
                int scoreGained = GamePanel.player.getScore() - previousScore;
                showPickupFeedback(p, "+" + scoreGained + " SCORE");
                GamePanel.a_pickup.sound();
            }
            if (type == 6) {
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setDoubDamage();
                }
                showPickupFeedback(p, "DOUBLE DAMAGE");
                GamePanel.a_pickup.sound();
            }
            if (type == 7) {
                GamePanel.player.gainSpeed();
                showPickupFeedback(p, "SPEED BOOST");
                GamePanel.a_pickup.sound();
            }
            if (type == 8) {
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setTripleDamage();
                }
                showPickupFeedback(p, "TRIPLE DAMAGE");
                GamePanel.a_pickup.sound();
            }
            if (type == PowerUp.TYPE_AMMO) {
                int gainedAmmo = GamePanel.player.collectAmmo();
                showPickupFeedback(p, "AMMO +" + gainedAmmo);
                GamePanel.a_pickup.sound();
            }
            if (type == PowerUp.TYPE_ARMOR) {
                int gainedArmor = GamePanel.player.gainArmor(1);
                showPickupFeedback(p, "ARMOR +" + gainedArmor);
                GamePanel.a_powerup.sound();
            }
            var perk = Perk.fromToken(type);
            if (perk != null) {
                var ship = GamePanel.player.progress();
                String value = ship.upgrade(perk) ? " LV " + ship.perk(perk) : " MAX";
                showPickupFeedback(p, perk.name() + value);
                GamePanel.a_powerup.sound();
            } else if (type == PowerUp.TYPE_SCRAP) {
                int restored = GamePanel.player.progress().repairFromScrap();
                showPickupFeedback(p, restored == 0 ? "HULL FULL" : "REPAIR +" + restored);
                GamePanel.a_pickup.sound();
            }
            p.markCollected();
        }
        GamePanel.powerUps.removeIf(REMOVED_POWER_UP);
        // После разрушения корпуса ремонт уже не может вернуть корабль в бой.
        if (GamePanel.player.isDead()) {
            GamePanel.clearSavedProgress();
            GamePanel.a_dead.sound();
            // Удержание огня в момент гибели не должно нажать кнопку на экране поражения.
            GamePanel.leftMouse = false;
            GamePanel.states = GamePanel.STATES.GAMEOVER;
        }
        GamePanel.explosions.removeIf(FINISHED_EXPLOSION);
        GamePanel.pickupEffects.removeIf(FINISHED_PICKUP_EFFECT);
        GamePanel.texts.removeIf(FINISHED_TEXT);
        if (this.slowDownTimer != 0L) {
            int j;
            this.slowDownTimerDiff = (CombatClock.nanos() - this.slowDownTimer) / 1000000L;
            if (this.slowDownTimerDiff >= SLOW_DOWN_LENGTH) {
                this.slowDownTimer = 0L;
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setSlow(false);
                }
            } else if (this.slowDownTimerDiff < SLOW_DOWN_LENGTH) {
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setSlow(true);
                }
            }
        }
        if (shiftTimer != 0L) {
            this.shiftDiffTimer = (CombatClock.nanos() - shiftTimer) / 1000000L;
            if (this.shiftDiffTimer >= SHIFT_LENGTH || !GamePanel.player.getShifting()) {
                shiftTimer = 0L;
                shiftDiffTimer = 0L;
                GamePanel.player.setShifting(false);
            }
        }
        GamePanel.updateBestScore();
    }

    /** Создаёт частицы и всплывающую подпись в цвет квадрата подобранного бонуса. */
    private static void showPickupFeedback(PowerUp powerUp, String message) {
        GamePanel.pickupEffects.add(new PickupEffect(powerUp.getX(), powerUp.getY(), powerUp.getColor()));
        GamePanel.texts.add(new Text(GamePanel.player.getX(), GamePanel.player.getY(),
                1_700L, message, powerUp.getColor()));
    }

    /** Особый жетон выпадает дополнительно, сохраняя обычные шансы ремонта и боезапаса. */
    private void applyPerks(Enemy enemy, int firstFragment) {
        var ship = GamePanel.player.progress();
        double x = enemy.getX(), y = enemy.getY();
        double offset = x < GamePanel.fieldWidth() / 2.0 ? 30 : -30;
        var random = ThreadLocalRandom.current();
        if (enemy.boss() != null || random.nextDouble() < 0.05) {
            Perk chosen = null;
            int eligible = 0;
            for (var perk : Perk.ALL) {
                if (ship.perk(perk) < Perk.LIMIT && random.nextInt(++eligible) == 0) chosen = perk;
            }
            if (chosen != null) GamePanel.powerUps.add(new PowerUp(chosen.token, x + offset, y));
        }
        if (enemy.getRank() < 2 && enemy.getR() < 20 && enemy.boss() == null) return;
        if (ship.perk(Perk.SALVAGE) > 0 && ship.hp() < ship.maxHp()) {
            double scrapY = y < GamePanel.HEIGHT / 2.0 ? y + 30 : y - 30;
            GamePanel.powerUps.add(new PowerUp(PowerUp.TYPE_SCRAP, x, scrapY));
        }
        // Волна задевает только что отделившиеся фрагменты. Их гибель обработает следующий такт.
        int shock = ship.effectivePerk(Perk.SHOCK);
        if (shock > 0 && firstFragment < GamePanel.enemies.size()) {
            for (int i = firstFragment; i < GamePanel.enemies.size(); i++) {
                GamePanel.enemies.get(i).hit(100 * shock);
            }
            GamePanel.explosions.add(new Explosion(x, y, 2, enemy.getR() + 45));
        }
    }

    /** Гарантированная награда начисляется при удалении босса, отдельно от случайной добычи. */
    private void rewardBoss(Enemy enemy) {
        var player = GamePanel.player;
        int tier = enemy.spec().boss().ordinal();
        int bonus = tier * 30;
        int before = player.progress().hp();
        for (int i = 0; i < tier; i++) player.gainLife();
        int repaired = player.progress().hp() - before;
        int plates = player.gainArmor(tier - 1);
        int ammo = player.gainAmmo(20 * tier);
        player.progress().earn(bonus, runSeed);
        String text = "BOSS +" + bonus + " XP" + (repaired > 0 ? "  +" + repaired + " HP" : "")
                + (plates > 0 ? "  +" + plates + " ARM" : "") + (ammo > 0 ? "  +" + ammo + " AMMO" : "");
        GamePanel.texts.add(new Text(GamePanel.fieldWidth() / 2, 100, 2200, text, UiTheme.GOLD));
    }

    /** С вероятностью 22% выбирает бонус по весам, исключая уже достигнутые пределы игрока. */
    private void tryDropPowerUp(Enemy defeatedEnemy) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // Последнее попадание может потратить весь запас; гарантируем патроны, чтобы забег не застрял.
        boolean limited = GamePanel.getGameMode().hasLimitedAmmo();
        if (limited && GamePanel.player.getAmmo() == 0) {
            GamePanel.powerUps.add(new PowerUp(PowerUp.TYPE_AMMO,
                    defeatedEnemy.getX(), defeatedEnemy.getY()));
            return;
        }
        // Отдельный бросок снабжения при низком запасе сохраняет шанс обычных бонусов.
        int ammo = GamePanel.player.getAmmo();
        double supplyChance = ammo <= CRITICAL_AMMO ? .35 : ammo <= LOW_AMMO ? .16 : 0;
        boolean supplied = limited && supplyChance > 0 && random.nextDouble() < supplyChance;
        if (supplied) GamePanel.powerUps.add(new PowerUp(PowerUp.TYPE_AMMO,
                defeatedEnemy.getX(), defeatedEnemy.getY()));
        if (random.nextDouble() >= ENEMY_POWER_UP_DROP_CHANCE) return;

        boolean canDropLife = GamePanel.player.needsSystemRepair() || GamePanel.player.progress().hp() < GamePanel.player.progress().maxHp();
        boolean canDropPower = !GamePanel.player.isPowerMaxed()
                && GamePanel.player.getPower() < GamePanel.player.getRequiredPower();
        boolean canDropDoubleDamage = defeatedEnemy.canDropDoubleDamage();
        boolean canDropTripleDamage = defeatedEnemy.canDropTripleDamage();
        boolean canDropSpeed = GamePanel.player.getSpeed() < 6;
        boolean canDropAmmo = limited && !supplied;
        int ammoWeight = canDropAmmo ? getAmmoDropWeight() : 0;
        boolean canDropArmor = GamePanel.player.getArmor() < GamePanel.player.progress().maxArmor();

        // Суммируем только доступные категории, чтобы выбранный интервал всегда соответствовал бонусу.
        int totalWeight = (canDropLife ? EXTRA_LIFE_WEIGHT : 0)
                + (canDropPower ? DOUBLE_POWER_WEIGHT + POWER_WEIGHT : 0)
                + SLOW_DOWN_WEIGHT
                + SCORE_WEIGHT
                + (canDropDoubleDamage ? DOUBLE_DAMAGE_WEIGHT : 0)
                + (canDropTripleDamage ? TRIPLE_DAMAGE_WEIGHT : 0)
                + (canDropSpeed ? SPEED_WEIGHT : 0)
                + ammoWeight
                + (canDropArmor ? ARMOR_WEIGHT : 0);
        int selection = random.nextInt(totalWeight);
        int type = 0;

        if (canDropLife) {
            if (selection < EXTRA_LIFE_WEIGHT) type = 1;
            else selection -= EXTRA_LIFE_WEIGHT;
        }
        if (type == 0 && canDropPower) {
            if (selection < DOUBLE_POWER_WEIGHT) type = 3;
            else selection -= DOUBLE_POWER_WEIGHT;
        }
        if (type == 0 && canDropPower) {
            if (selection < POWER_WEIGHT) type = 2;
            else selection -= POWER_WEIGHT;
        }
        if (type == 0) {
            if (selection < SLOW_DOWN_WEIGHT) type = 4;
            else selection -= SLOW_DOWN_WEIGHT;
        }
        if (type == 0) {
            if (selection < SCORE_WEIGHT) type = 5;
            else selection -= SCORE_WEIGHT;
        }
        if (type == 0 && canDropDoubleDamage) {
            if (selection < DOUBLE_DAMAGE_WEIGHT) type = 6;
            else selection -= DOUBLE_DAMAGE_WEIGHT;
        }
        if (type == 0 && canDropTripleDamage) {
            if (selection < TRIPLE_DAMAGE_WEIGHT) type = 8;
            else selection -= TRIPLE_DAMAGE_WEIGHT;
        }
        if (type == 0 && canDropSpeed) {
            if (selection < SPEED_WEIGHT) type = 7;
            else selection -= SPEED_WEIGHT;
        }
        if (type == 0 && canDropAmmo) {
            if (selection < ammoWeight) type = PowerUp.TYPE_AMMO;
            else selection -= ammoWeight;
        }
        if (type == 0 && canDropArmor && selection < ARMOR_WEIGHT) type = PowerUp.TYPE_ARMOR;

        if (type != 0) GamePanel.powerUps.add(new PowerUp(type, defeatedEnemy.getX(), defeatedEnemy.getY()));
    }

    /** Чаще выбирает патроны по мере опустошения запаса, сохраняя общую частоту выпадения бонусов. */
    private static int getAmmoDropWeight() {
        int ammo = GamePanel.player.getAmmo();
        if (ammo <= CRITICAL_AMMO) return CRITICAL_AMMO_WEIGHT;
        if (ammo <= LOW_AMMO) return LOW_AMMO_WEIGHT;
        return AMMO_WEIGHT;
    }
}
