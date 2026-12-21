package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.player.progression.RunStats.Key;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.effects.Explosion;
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
    private final EnemyGrid grid = new EnemyGrid();
    private final ArrayList<Enemy> defeatedEnemies = new ArrayList<>();

    public RivalFleet resolve(RivalFleet fleet, int waveNumber, long runSeed) {
        resolveShots();
        fleet = resolveDefeats(fleet, waveNumber, runSeed);
        return resolveImpact(fleet, waveNumber);
    }

    private void resolveShots() {
        var enemies = GamePanel.enemies;
        int count = enemies.size();
        // Малый залп не окупает построение индекса. Точная форма цели по-прежнему задаётся contact().
        boolean indexed = count >= 16 && GamePanel.bullets.size() >= 32;
        if (indexed) grid.build(enemies, GamePanel.fieldWidth());
        // Проверяем попадание каждого снаряда во врагов; квадрат расстояния избавляет от корня.
        shots: for (int i = 0; i < GamePanel.bullets.size(); ++i) {
            Bullet b = GamePanel.bullets.get(i);
            double bx = b.getX();
            double by = b.getY();
            double br = b.getR();
            if (indexed) {
                for (int link = grid.first(bx, by); link != -1; link = grid.next(link)) {
                    if (hit(b, enemies.get(grid.target(link)))) continue shots;
                }
            } else {
                for (int j = 0; j < count; j++) {
                    if (hit(b, enemies.get(j))) continue shots;
                }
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

    /** Возвращает true только если после попадания снаряд больше не летит. */
    private static boolean hit(Bullet shot, Enemy enemy) {
        var part = enemy.contact(shot.getX(), shot.getY(), shot.getR());
        if (part == BossEncounter.Part.MISS || !shot.registerHit(enemy)) return false;
        enemy.contactPoint(shot.getX(),shot.getY());
        var stats = GamePanel.player.progress().stats();
        if (shot.contacts() == 1) stats.add(Key.CONNECTED, 1);
        stats.add(Key.HITS, 1);
        int before = enemy.remainingHealth();
        int damage = GamePanel.player.damagePercent() * (shot.missile ? 4 : 1);
        if (shot.round == Part.STOCK) enemy.hitByShot(damage, part);
        else enemy.hitByShot(damage, part, shot.round);
        GamePanel.a_hit.sound();
        if (shot.round == Part.EXPLOSIVE && shot.contacts() == 1) blast(enemy, damage / 2);
        int dealt = before - enemy.remainingHealth();
        stats.add(shot.missile ? Key.MISSILE : Key.GUN, dealt);
        if (part == BossEncounter.Part.ENGINE) stats.add(Key.ENGINE, dealt);
        if (part == BossEncounter.Part.REACTOR) stats.add(Key.REACTOR, dealt);
        return shot.isConsumed();
    }

    /** Взрыв не порождает новые снаряды. Вторичные цели не меняют список до выдачи наград. */
    private static void blast(Enemy center, int damage) {
        double x = center.getX(), y = center.getY();
        GamePanel.explosions.add(new Explosion(x, y, 2, 55));
        for (var target : GamePanel.enemies) {
            if (target == center || target.isDead()) continue;
            double dx = target.getX() - x, dy = target.getY() - y, reach = 55 + target.getR();
            if (dx * dx + dy * dy > reach * reach) continue;
            int before = target.remainingHealth();
            target.hit(damage);
            GamePanel.player.progress().stats().add(Key.BLAST, before - target.remainingHealth());
        }
    }

    private RivalFleet resolveDefeats(RivalFleet fleet, int waveNumber, long runSeed) {
        // Удаляем погибших врагов и запускаем их эффекты после столкновений со снарядами.
        for (int i = 0; i < GamePanel.enemies.size(); ++i) {
            Enemy enemy = GamePanel.enemies.get(i);
            if (enemy.isDead()) defeatedEnemies.add(enemy);
        }
        if (defeatedEnemies.isEmpty()) return fleet;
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
                e.contactPoint(px,py);
                int before = e.remainingHealth();
                e.hit(100, part);
                GamePanel.player.progress().stats().add(Key.RAM, before - e.remainingHealth());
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
