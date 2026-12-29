package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.spawning.ShipSpec;

import java.util.ArrayList;

import static com.mrtgames.core.coop.GamePanel.*;

/** Один канал наведения на весь отряд. Снаряд после запуска независим от стрелка. */
public final class EnemyFire {
    public static final int RADIUS = 5;
    private static final int WINDUP = 48;
    private final ArrayList<Shot> shots = new ArrayList<>();
    private Enemy shooter;
    private int cooldown = 150, charge, next, count;
    private static final double NORMAL_SPEED = 3.2, BOSS_SPEED = 4.1;
    private static final int LOCK_TICKS = 12;
    private double angle, targetX, targetY;

    /** Замораживаем точку перехвата, а не угол от прежнего положения стрелка.
     * Последние 0,2 секунды смена курса игрока уже не влияет на прицел. */
    private void aim(int remaining, double speed, boolean slow) {
        double x = shooter.getX(), y = shooter.getY();
        if (remaining >= LOCK_TICKS) {
            double vx = player.stepX(), vy = player.stepY();
            targetX = player.getX();
            targetY = player.getY();
            // Ограничиваем прогноз при форсаже, замедлении времени и у границ арены.
            for (int i = 0; i < 4; i++) {
                double flight = Math.hypot(targetX-x, targetY-y) / (speed * (slow ? .3 : 1));
                double ticks = Math.min(120, remaining + flight);
                targetX = Math.max(player.getR(), Math.min(fieldWidth()-player.getR(), player.getX()+vx*ticks));
                targetY = Math.max(player.getR(), Math.min(HEIGHT-player.getR(), player.getY()+vy*ticks));
            }
        }
        angle = Math.atan2(targetY-y, targetX-x);
    }


    public static final class Shot {
        private final ShipSpec source;
        private double x, y, dx, dy;

        Shot(Enemy enemy, double angle, double speed) {
            source = enemy.spec();
            x = enemy.getX();
            y = enemy.getY();
            dx = speed * Math.cos(angle);
            dy = speed * Math.sin(angle);
        }

        public double x() { return x; }
        public double y() { return y; }
        public double dx() { return dx; }
        public double dy() { return dy; }
    }

    /** Снаряд поглощается первым кораблём, которого коснулся. */
    public void intercept(com.mrtgames.core.entities.player.Player pilot, int wave) {
        double reach=pilot.getR()+RADIUS;
        for (int i=shots.size()-1;i>=0;i--) {
            var shot=shots.get(i);
            double dx=shot.x-pilot.getX(), dy=shot.y-pilot.getY();
            if (dx*dx+dy*dy>reach*reach) continue;
            shots.remove(i);
            if (pilot.isVulnerable() && !pilot.isDead()) pilot.takeEnemyShot(shot.source,wave,shot.x,shot.y);
        }
    }

    public int size() { return shots.size(); }
    public Shot shot(int i) { return shots.get(i); }
    public Enemy shooter() { return shooter; }
    public int rays() { return count; }
    public double direction(int i) {
        return shooter == null || shooter.boss() == null ? angle : angle + shooter.boss().shotOffset(i, count);
    }
    public double progress() { return charge / (double)(count == 1 ? WINDUP : BossEncounter.WARNING); }

    public void reset() {
        shots.clear();
        beginWave();
    }

    public void beginWave() {
        cancel();
        cooldown = 150;
        next = 0;
    }

    private void cancel() {
        shooter = null;
        charge = count = 0;
    }

    public void resize(double ratio) {
        targetX *= ratio;
        for (Shot shot : shots) shot.x *= ratio;
    }

    public void update(int wave, boolean slow) {
        advance(wave, slow ? .3 : 1);
        if (enemies.isEmpty() || player.isDead()) {
            beginWave();
            return;
        }
        for (int i = 0; i < enemies.size(); i++) {
            Enemy enemy = enemies.get(i);
            if (enemy.boss() != null && !enemy.isDead()) {
                bossAttack(enemy, slow);
                return;
            }
        }
        if (wave < 3) return;
        if (shooter != null) {
            if (shooter.boss() != null || !shooter.canShoot() || !enemies.contains(shooter)) {
                cancel();
                cooldown = 30;
                return;
            }
            charge++;
            aim(WINDUP + 1 - charge, NORMAL_SPEED, slow);
            if (charge > WINDUP) {
                if (Math.hypot(player.getX()-shooter.getX(), player.getY()-shooter.getY()) < 70) {
                    cancel();
                    cooldown = 30;
                    return;
                }
                launch(NORMAL_SPEED);
                cooldown = Math.max(115, 210 - Math.min(wave, 95));
                if (wave < 10) cooldown += 90;
                cooldown += switch (getGameMode()) {
                    case EASY -> 75;
                    case NORMAL -> 0;
                    case HARDCORE -> -25;
                };
            }
            return;
        }
        if (--cooldown > 0) return;
        cooldown = 15;
        for (int i = 0; i < enemies.size(); i++) {
            next %= enemies.size();
            Enemy candidate = enemies.get(next++);
            if (!candidate.canShoot()) continue;
            double dx = player.getX() - candidate.getX(), dy = player.getY() - candidate.getY();
            if (dx * dx + dy * dy < 140 * 140) continue;
            shooter = candidate;
            aim(WINDUP, NORMAL_SPEED, slow);
            count = charge = 1;
            return;
        }
    }

    private void bossAttack(Enemy enemy, boolean slow) {
        BossEncounter boss = enemy.boss();
        // Запуск допустим только после полного предупреждения той же фазы.
        if (boss.clock() == 1) {
            cancel();
            if (!boss.enabled() || boss.reactor() <= 0) return;
            shooter = enemy;
            count = boss.volleySize();
        }
        if (shooter != enemy || !boss.enabled() || boss.volleySize() == 0) {
            cancel();
            return;
        }
        charge = boss.clock();
        double speed = switch (boss.move()) {
            case PINPOINT -> BOSS_SPEED * 1.35;
            case RING_FIRE -> BOSS_SPEED * .85;
            default -> BOSS_SPEED;
        };
        aim(BossEncounter.WARNING + 1 - charge, speed, slow);
        if (charge == BossEncounter.WARNING + 1) launch(speed);
    }

    private void launch(double speed) {
        for (int i = 0; i < count; i++) shots.add(new Shot(shooter, direction(i), speed));
        cancel();
    }

    private void advance(int wave, double scale) {
        double reach = player.getR() + RADIUS;
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot shot = shots.get(i);
            shot.x += scale * shot.dx;
            shot.y += scale * shot.dy;
            double dx = shot.x - player.getX(), dy = shot.y - player.getY();
            if (!player.isDead() && dx * dx + dy * dy <= reach * reach) {
                shots.remove(i);
                if (player.isVulnerable() && !player.isDead())
                    player.takeEnemyShot(shot.source, wave, shot.x, shot.y);
            } else if (shot.x < -RADIUS || shot.x > fieldWidth() + RADIUS
                    || shot.y < -RADIUS || shot.y > HEIGHT + RADIUS) shots.remove(i);
        }
    }
}
