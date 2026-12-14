package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.mrtgames.core.ui.UiTheme;

import java.util.ArrayList;
import java.util.function.Predicate;

/** Порядок важен: попадания, награды и распад, затем один контакт с игроком. */
public final class CombatResolver {
    private static final Predicate<Bullet> CONSUMED_BULLET = Bullet::isConsumed;
    private static final Predicate<Enemy> DEAD_ENEMY = Enemy::isDead;
    private final ArrayList<Enemy> defeatedEnemies = new ArrayList<>();

    public RivalFleet resolve(RivalFleet fleet, int waveNumber, long runSeed) {
        resolveShots();
        fleet = resolveDefeats(fleet, waveNumber, runSeed);
        return resolveImpact(fleet, waveNumber);
    }

    private static void resolveShots() {
        // Проверяем попадание каждого снаряда во врагов; квадрат расстояния избавляет от корня.
        shots: for (int i = 0; i < GamePanel.bullets.size(); ++i) {
            Bullet b = GamePanel.bullets.get(i);
            double bx = b.getX();
            double by = b.getY();
            double br = b.getR();
            for (int j = 0; j < GamePanel.enemies.size(); ++j) {
                Enemy e = GamePanel.enemies.get(j);
                var part = e.contact(bx, by, br);
                if (part == BossEncounter.Part.MISS || !b.registerHit(e)) continue;
                e.hitByShot(GamePanel.player.damagePercent() * (b.missile ? 4 : 1), part);
                GamePanel.a_hit.sound();
                if (b.isConsumed()) continue shots;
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
                continue shots;
            }
        }
        GamePanel.bullets.removeIf(CONSUMED_BULLET);
    }

    private RivalFleet resolveDefeats(RivalFleet fleet, int waveNumber, long runSeed) {
        // Удаляем погибших врагов и запускаем их эффекты после столкновений со снарядами.
        for (int i = 0; i < GamePanel.enemies.size(); ++i) {
            Enemy enemy = GamePanel.enemies.get(i);
            if (enemy.isDead()) defeatedEnemies.add(enemy);
        }
        GamePanel.enemies.removeIf(DEAD_ENEMY);
        for (int i = 0; i < defeatedEnemies.size(); ++i) {
            Enemy e = defeatedEnemies.get(i);
            var entry = e.rivalLevel() > 0 ? fleet.find(e.spec().seed()) : null;
            if (entry != null && !entry.dead()) {
                var rival = entry.rival();
                int bounty = 25 * rival.level();
                GamePanel.player.addScore(bounty);
                GamePanel.texts.add(new Text(e.getX(), e.getY(), 1800, rival.name() + "  +" + bounty, UiTheme.GOLD));
                fleet = fleet.record(rival, new RivalFleet.Meeting(waveNumber, RivalFleet.Outcome.DESTROYED, false));
            }
            EnemyRewards.grant(e, runSeed);
        }
        defeatedEnemies.clear();
        return fleet;
    }

    private static RivalFleet resolveImpact(RivalFleet fleet, int waveNumber) {
        // За один такт корабль получает урон максимум от одного контакта.
        if (GamePanel.player.isVulnerable()) {
            int px = GamePanel.player.getX();
            int py = GamePanel.player.getY();
            int pr = GamePanel.player.getR();
            for (int i = 0; i < GamePanel.enemies.size(); ++i) {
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
        return fleet;
    }
}
