package com.mrtgames.core.simulation;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.Enemy;
import com.mrtgames.core.entities.Player;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.spawning.CreateNewEnemies;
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
    private static final int AMMO_WEIGHT = 28;
    private static final int LOW_AMMO_WEIGHT = 44;
    private static final int CRITICAL_AMMO_WEIGHT = 64;
    private static final int ARMOR_WEIGHT = 12;

    // Таймеры волн измеряются через nanoTime; разность переводится в миллисекунды.
    private long waveStartTimer;
    private long waveStartTimerDiff;
    private int waveNumber;
    private boolean waveStart = true;
    private static final int WAVE_DELAY = 3000;
    // Временные усиления игрока и эффекты замедления мира.
    private long slowDownTimer;
    private long slowDownTimerDiff;
    private static final int SLOW_DOWN_LENGTH = 6000;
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
        waveStart = true;
        slowDownTimer = 0L;
        slowDownTimerDiff = 0L;
        shiftTimer = 0L;
        shiftDiffTimer = 0L;
        defeatedEnemies.clear();
    }

    /** Подготавливает новый забег так, чтобы первый шаг начался с указанной сохранённой волны. */
    public void resumeAtWave(int wave) {
        if (wave < 1 || wave > 21) {
            reset();
            return;
        }
        reset();
        waveNumber = wave - 1;
    }

    /** Запускает отсчёт перед волной и обновляет контрольную точку забега. */
    public void beginWave(int number) {
        waveNumber = number;
        waveStart = false;
        waveStartTimer = System.nanoTime();
        waveStartTimerDiff = 0L;
        if (number <= 21) GamePanel.saveProgress();
        else GamePanel.clearSavedProgress();
    }

    public int getWaveNumber() {
        return waveNumber;
    }

    /** Сбрасывает номер волны; имя сохранено ради совместимости со старым кодом. */
    public int setWaveNumber() {
        waveNumber = 0;
        return 0;
    }

    /** Сбрасывает таймер начала волны. */
    public long setWaveStartTimer() {
        waveStartTimer = 0L;
        return 0L;
    }

    /** Сбрасывает сохранённую длительность ожидания волны. */
    public long setWaveStartTimerDiff() {
        waveStartTimerDiff = 0L;
        return 0L;
    }

    /** Разрешает создать следующую волну. */
    public boolean setWaveStart() {
        waveStart = true;
        return true;
    }

    /** Запускает таймер рывка или сбрасывает его, если передано 0. */
    public long setShiftTimer(long value) {
        shiftTimer = value;
        if (value == 0L) shiftDiffTimer = 0L;
        return shiftTimer;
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
        double dy;
        double dx;
        int i;
        int px;
        int i2;
        // Новая волна начинается после уничтожения всех врагов; перед следующим составом есть пауза.
        if (waveStartTimer == 0L && GamePanel.enemies.size() == 0) {
            beginWave(waveNumber + 1);
        } else {
            waveStartTimerDiff = (System.nanoTime() - waveStartTimer) / 1000000L;
            if (waveStartTimerDiff > WAVE_DELAY) {
                waveStart = true;
                waveStartTimer = 0L;
                waveStartTimerDiff = 0L;
            }
        }
        if (waveStart && GamePanel.enemies.size() == 0) {
            CreateNewEnemies.createNewEnemies();
        }
        GamePanel.player.update();
        GamePanel.bullets.removeIf(OUT_OF_BOUNDS_BULLET);
        for (i2 = 0; i2 < GamePanel.enemies.size(); ++i2) {
            GamePanel.enemies.get(i2).update();
        }
        for (int powerUpIndex = 0; powerUpIndex < GamePanel.powerUps.size(); powerUpIndex++) {
            GamePanel.powerUps.get(powerUpIndex).update();
        }
        // Проверяем попадание каждого снаряда во врагов; квадрат расстояния избавляет от корня.
        block2: for (i2 = 0; i2 < GamePanel.bullets.size(); ++i2) {
            Bullet b = GamePanel.bullets.get(i2);
            double bx = b.getX();
            double by = b.getY();
            double br = b.getR();
            for (int j = 0; j < GamePanel.enemies.size(); ++j) {
                Enemy e = GamePanel.enemies.get(j);
                double ex = e.getX();
                double ey = e.getY();
                double er = e.getR();
                double dx2 = bx - ex;
                double dy2 = by - ey;
                double radii = br + er;
                double distanceSquared = dx2 * dx2 + dy2 * dy2;
                if (!(distanceSquared < radii * radii)) continue;
                e.hit();
                b.consume();
                GamePanel.a_hit.sound();
                GamePanel.a_hit.setVolume();
                continue block2;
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
                GamePanel.a_hit.setVolume();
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
            this.tryDropPowerUp(e);
            GamePanel.player.addScore((e.getType() + e.getRank()) / 2);
            GamePanel.a_dead.sound();
            GamePanel.a_dead.setVolume();
            e.explode();
            GamePanel.explosions.add(new Explosion(e.getX(), e.getY(), e.getR(), e.getR() + 30));
        }
        defeatedEnemies.clear();
        // Сначала завершаем проверки столкновений, затем переключаем состояние экрана.
        if (!GamePanel.player.isRecovering()) {
            px = GamePanel.player.getX();
            int py = GamePanel.player.getY();
            int pr = GamePanel.player.getR();
            for (i = 0; i < GamePanel.enemies.size(); ++i) {
                Enemy e = GamePanel.enemies.get(i);
                double ex = e.getX();
                double ey = e.getY();
                double er = e.getR();
                dx = (double)px - ex;
                dy = (double)py - ey;
                double radii = (double) pr + er;
                double distanceSquared = dx * dx + dy * dy;
                if (!(distanceSquared < radii * radii)) continue;
                // При столкновении оба участника получают урон; броня и защита игрока работают как обычно.
                e.hit();
                GamePanel.player.takeDamage();
                GamePanel.a_hit.sound();
                GamePanel.a_hit.setVolume();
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
            if (type == 1) {
                GamePanel.player.gainLife();
                showPickupFeedback(p, "EXTRA LIFE");
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == 2) {
                GamePanel.player.increasePower(1);
                showPickupFeedback(p, "POWER UP");
                GamePanel.a_powerup.sound();
                GamePanel.a_powerup.setVolume();
            }
            if (type == 3) {
                GamePanel.player.increasePower(2);
                showPickupFeedback(p, "DOUBLE POWER");
                GamePanel.a_powerup.sound();
                GamePanel.a_powerup.setVolume();
            }
            if (type == 4) {
                this.slowDownTimer = System.nanoTime();
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setSlow(true);
                }
                showPickupFeedback(p, "SLOW TIME");
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == 5) {
                int previousScore = GamePanel.player.getScore();
                GamePanel.player.gainScore();
                int scoreGained = GamePanel.player.getScore() - previousScore;
                showPickupFeedback(p, "+" + scoreGained + " SCORE");
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == 6) {
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setDoubDamage();
                }
                showPickupFeedback(p, "DOUBLE DAMAGE");
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == 7) {
                GamePanel.player.gainSpeed();
                showPickupFeedback(p, "SPEED BOOST");
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == 8) {
                for (j = 0; j < GamePanel.enemies.size(); ++j) {
                    GamePanel.enemies.get(j).setTripleDamage();
                }
                showPickupFeedback(p, "TRIPLE DAMAGE");
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == PowerUp.TYPE_AMMO) {
                int gainedAmmo = GamePanel.player.gainAmmo(GamePanel.getGameMode().getAmmoPickupAmount());
                showPickupFeedback(p, "AMMO +" + gainedAmmo);
                GamePanel.a_pickup.sound();
                GamePanel.a_pickup.setVolume();
            }
            if (type == PowerUp.TYPE_ARMOR) {
                int gainedArmor = GamePanel.player.gainArmor(1);
                showPickupFeedback(p, "ARMOR +" + gainedArmor);
                GamePanel.a_powerup.sound();
                GamePanel.a_powerup.setVolume();
            }
            p.markCollected();
        }
        GamePanel.powerUps.removeIf(REMOVED_POWER_UP);
        // Даём игроку подобрать жизнь в тот же шаг, в котором он получил смертельный удар.
        if (GamePanel.player.isDead()) {
            GamePanel.clearSavedProgress();
            GamePanel.a_dead.sound();
            GamePanel.a_dead.setVolume();
            GamePanel.states = GamePanel.STATES.GAMEOVER;
        }
        GamePanel.explosions.removeIf(FINISHED_EXPLOSION);
        GamePanel.pickupEffects.removeIf(FINISHED_PICKUP_EFFECT);
        GamePanel.texts.removeIf(FINISHED_TEXT);
        if (this.slowDownTimer != 0L) {
            int j;
            this.slowDownTimerDiff = (System.nanoTime() - this.slowDownTimer) / 1000000L;
            if (this.slowDownTimerDiff > SLOW_DOWN_LENGTH) {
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
            this.shiftDiffTimer = (System.nanoTime() - shiftTimer) / 1000000L;
            if (this.shiftDiffTimer > SHIFT_LENGTH || !GamePanel.player.getShifting()) {
                shiftTimer = 0L;
                shiftDiffTimer = 0L;
                GamePanel.player.setShifting(false);
            }
        }
        GamePanel.records.update();
        // После двадцать первой волны создаётся пустой состав, и игра показывает финальный экран.
        if (waveNumber == 22 && !GamePanel.player.isDead()) {
            GamePanel.clearSavedProgress();
            GamePanel.states = GamePanel.STATES.GAMEEND;
        }
    }

    /** Создаёт частицы и всплывающую подпись в цвет квадрата подобранного бонуса. */
    private static void showPickupFeedback(PowerUp powerUp, String message) {
        GamePanel.pickupEffects.add(new PickupEffect(powerUp.getX(), powerUp.getY(), powerUp.getColor()));
        GamePanel.texts.add(new Text(GamePanel.player.getX(), GamePanel.player.getY(),
                1_700L, message, powerUp.getColor()));
    }

    /** С вероятностью 22% выбирает бонус по весам, исключая уже достигнутые пределы игрока. */
    private void tryDropPowerUp(Enemy defeatedEnemy) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // Последнее попадание может потратить весь запас; гарантируем патроны, чтобы забег не застрял.
        if (GamePanel.isHardcoreRun() && GamePanel.player.getAmmo() == 0) {
            GamePanel.powerUps.add(new PowerUp(PowerUp.TYPE_AMMO,
                    defeatedEnemy.getX(), defeatedEnemy.getY()));
            return;
        }
        if (random.nextDouble() >= ENEMY_POWER_UP_DROP_CHANCE) return;

        boolean canDropLife = GamePanel.player.getLives() < 10;
        boolean canDropPower = GamePanel.player.getPowerLevel() < Player.MAX_POWER_LEVEL
                && GamePanel.player.getPower() < GamePanel.player.getRequiredPower();
        boolean canDropDoubleDamage = !defeatedEnemy.getDoubDamage()
                && !defeatedEnemy.getTripleDamage();
        boolean canDropTripleDamage = !defeatedEnemy.getTripleDamage();
        boolean canDropSpeed = GamePanel.player.getSpeed() < 6;
        boolean canDropAmmo = GamePanel.isHardcoreRun()
                && GamePanel.player.getAmmo() < GamePanel.getGameMode().getMaxAmmo();
        int ammoWeight = canDropAmmo ? getAmmoDropWeight() : 0;
        boolean canDropArmor = GamePanel.isHardcoreRun()
                && GamePanel.player.getArmor() < GamePanel.getGameMode().getMaxArmor();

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
        int maximumAmmo = GamePanel.getGameMode().getMaxAmmo();
        if (ammo <= maximumAmmo / 4) return CRITICAL_AMMO_WEIGHT;
        if (ammo <= maximumAmmo / 2) return LOW_AMMO_WEIGHT;
        return AMMO_WEIGHT;
    }
}
