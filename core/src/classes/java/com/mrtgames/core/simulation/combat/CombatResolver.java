package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.entities.player.Player;
import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.player.progression.MissileSpec.Head;
import com.mrtgames.core.entities.player.progression.RunStats.Key;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.effects.Explosion;
import static com.mrtgames.core.entities.player.progression.Perk.*;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.mrtgames.core.ui.UiTheme;

import java.util.ArrayList;
import java.util.SplittableRandom;
import java.util.function.Predicate;

/** Порядок важен: попадания, награды и распад, затем один контакт с игроком. */
public final class CombatResolver {
    private static final Predicate<Bullet> CONSUMED_BULLET = Bullet::isConsumed;
    private static final Predicate<Enemy> DEAD_ENEMY = Enemy::isDead;
    private SplittableRandom rewards = new SplittableRandom(0);

    public void seedRewards(long waveSeed) {
        rewards = new SplittableRandom(waveSeed);
    }

    private final EnemyGrid grid = new EnemyGrid();
    private final ArrayList<Enemy> defeatedEnemies = new ArrayList<>();


    public RivalFleet resolve(RivalFleet fleet, int waveNumber, long runSeed) {
        return resolve(fleet,waveNumber,runSeed,null);
    }

    public RivalFleet resolve(RivalFleet fleet, int waveNumber, long runSeed,Player[] team) {
        resolveShots();
        fleet = resolveDefeats(fleet, waveNumber, runSeed,team);
        return resolveImpact(fleet, waveNumber);
    }

    private void resolveShots() {
        var enemies = GamePanel.enemies;
        int count = enemies.size();
        // Малый залп не окупает построение индекса. Точная форма цели по-прежнему задаётся contact().
        boolean indexed = count >= 6 && GamePanel.bullets.size() >= 16;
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
                Sfx.HIT.play();
                if (destroyed) {
                    GamePanel.pickupEffects.add(new PickupEffect(
                            powerUp.getX(), powerUp.getY(), powerUp.getColor()));
                }
                continue shots;
            }
        }
        GamePanel.bullets.removeIf(CONSUMED_BULLET);
    }

    /** После рикошета новая траектория проверяется со следующего шага симуляции. */
    private boolean hit(Bullet shot, Enemy enemy) {
        var part = enemy.contact(shot.getX(), shot.getY(), shot.getR());
        if (part == BossEncounter.Part.MISS || !shot.registerHit(enemy)) return false;
        var lead=GamePanel.player;
        if (shot.shooter!=null) GamePanel.player=shot.shooter;
        try { return applyHit(shot,enemy,part); }
        finally { GamePanel.player=lead; }
    }

    private boolean applyHit(Bullet shot,Enemy enemy,BossEncounter.Part part) {
        enemy.contactPoint(shot.getX(),shot.getY());
        var stats = GamePanel.player.progress().stats();
        if (shot.contacts() == 1) {
            stats.add(Key.CONNECTED, 1);
            if (!shot.missile) GamePanel.player.buffs().bulletResult(true);
        }
        stats.add(Key.HITS, 1);
        int before = enemy.remainingHealth();
        int damage = (shot.shooter == null ? GamePanel.player : shot.shooter).damagePercent(shot.firingParts) * (shot.missile ? shot.firingParts.missileFactor() : 1);
        if (shot.wornWing) damage = Math.max(1, damage * 3 / 4);
        if (enemy.boss() != null) damage = GamePanel.player.progress().evolution().bossDamage(damage);
        if (enemy.boss() != null && part != BossEncounter.Part.CORE
                && GamePanel.player.progress().evolution().mastered(com.mrtgames.core.entities.player.progression.Evolution.Hull.DESTROYER))
            damage += damage / 4;
        // Первый контакт после отскока ещё не является пробитием. У AP бонус уже есть.
        if (shot.contacts() > shot.beforeBounce() + 1 && shot.round != Part.AP && enemy.corroding())
            damage += damage / 4;
        if (shot.beforeBounce() > 0) {
            int rank = GamePanel.player.progress().synergy(PIERCE, BOUNCE);
            damage += damage * rank * Math.min(shot.beforeBounce(), 3) / 10;
        }
        if (shot.missile) enemy.hitByMissile(damage, part);
        else if (shot.firingParts.fireTier()>0 || shot.firingParts.plasma()>0 || shot.firingParts.frost()>0)
            enemy.hitByShot(damage, part, shot.round, shot.firingParts);
        else if (shot.round == Part.STOCK) enemy.hitByShot(damage, part);
        else enemy.hitByShot(damage, part, shot.round);
        Sfx.HIT.play();
        // Полный Inferno поджигает одного соседа. Тики пожара не вызывают новое распространение.
        if (shot.firingParts.fireTier()==4 && !shot.missile && shot.contacts()==1 && before > enemy.remainingHealth()) {
            for (var other : GamePanel.enemies) {
                if (other == enemy || other.isDead() || other.burning()) continue;
                double dx = other.getX()-enemy.getX(), dy = other.getY()-enemy.getY();
                if (dx*dx + dy*dy <= 75*75) {
                    other.ignite(Math.max(1,damage/10));
                    if (other.burning()) break;
                }
            }
        }
        if (shot.missile && shot.guidance.head() != Head.STANDARD) warhead(shot, enemy, damage);
        else if (!shot.missile || shot.firingParts.blastPercent()>0) resolveCombos(shot, enemy, damage);
        int dealt = before - enemy.remainingHealth();
        stats.add(shot.missile ? Key.MISSILE : Key.GUN, dealt);
        if (part == BossEncounter.Part.ENGINE) stats.add(Key.ENGINE, dealt);
        if (part == BossEncounter.Part.REACTOR) stats.add(Key.REACTOR, dealt);
        if (shot.isConsumed()) return true;
        if (!shot.bounceFrom(enemy)) return false;
        Sfx.BOUNCE.play();
        return true;
    }

    /** На один снаряд разрешена одна вторичная волна и одна дополнительная деталь.
     * При пересечении рецептов берём сильнейший бонус, без сложения одинаковых наград. */
    private void resolveCombos(Bullet shot, Enemy enemy, int damage) {
        var ship = GamePanel.player.progress();
        int wave = shot.contacts()==1 ? (shot.round==Part.EXPLOSIVE ? 50 : 0) + shot.firingParts.blastPercent() : 0;
        int repair = 0;
        if (enemy.isDead()) {
            int kills = shot.recordKill();
            if (shot.contacts() > 1) wave = Math.max(wave, 20 * ship.synergy(PIERCE, SHOCK));
            if (kills > 1) repair = 15 * ship.synergy(PIERCE, SALVAGE);
            if (shot.reflected()) {
                wave = Math.max(wave, 20 * ship.synergy(BOUNCE, SHOCK));
                repair = Math.max(repair, 15 * ship.synergy(BOUNCE, SALVAGE));
                if (shot.contacts() > 1) {
                    wave = Math.max(wave, 35 * ship.synergy(PIERCE, BOUNCE, SHOCK));
                    repair = Math.max(repair, 30 * ship.synergy(PIERCE, BOUNCE, SALVAGE));
                }
                if (wave > 0) repair = Math.max(repair, 25 * ship.synergy(BOUNCE, SHOCK, SALVAGE));
            }
        }
        if (wave > 0 && shot.spendWave()) {
            int victims = blast(enemy, Math.max(1, damage * wave / 100),
                    shot.missile ? shot.guidance.radius() : 55, Head.STANDARD);
            if (victims > 0) repair = Math.max(repair, 20 * ship.synergy(SHOCK, SALVAGE));
            if (victims >= 2 && ship.synergy(PIERCE, SHOCK, SALVAGE) > 0) repair = 100;
        }
        if (repair > 0 && ship.hp() < ship.maxHp() && shot.spendScrap()
                && rewards.nextInt(100) < repair) {
            GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_SCRAP, enemy.getX(), enemy.getY()));
        }
    }

    /** Кассета при контакте разлетается на три разные соседние цели, минуя основную. */
    private static void warhead(Bullet shot, Enemy center, int damage) {
        var spec = shot.guidance;
        int bonus = shot.firingParts.blastPercent();
        int percent = switch (spec.head()) {
            case CLUSTER -> 35;
            case THERMOBARIC -> 55;
            default -> 0;
        };
        boolean field = spec.head() == Head.EMP || spec.head() == Head.CRYO;
        if (field) center.missileField(spec.head() == Head.EMP);
        blast(center, damage * (percent + bonus) / 100, spec.radius(), spec.head());
    }

    /** Вторичные попадания не запускают новые взрывы и не изменяют список целей. */
    private static int blast(Enemy center, int damage, int radius, Head head) {
        int fragments = 3;
        int victims = 0;
        double x = center.getX(), y = center.getY();
        GamePanel.explosions.add(new Explosion(x, y, 2, radius));
        for (var target : GamePanel.enemies) {
            if (target == center || target.isDead()) continue;
            double dx = target.getX() - x, dy = target.getY() - y, reach = radius + target.getR();
            if (dx * dx + dy * dy > reach * reach) continue;
            int before = target.remainingHealth();
            if (damage > 0) target.hit(damage);
            if (head == Head.EMP || head == Head.CRYO) target.missileField(head == Head.EMP);
            if (head == Head.CLUSTER) GamePanel.explosions.add(new Explosion(target.getX(), target.getY(), 2, 18));
            if (target.isDead()) victims++;
            GamePanel.player.progress().stats().add(Key.BLAST, before - target.remainingHealth());
            if (head == Head.CLUSTER && --fragments == 0) break;
        }
        return victims;
    }

    private RivalFleet resolveDefeats(RivalFleet fleet, int waveNumber, long runSeed,Player[] team) {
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
            EnemyRewards.grant(e, runSeed, rewards);
            if (team!=null) for (int k=0;k<team.length;k++) {
                var pilot=team[k];
                if (pilot!=null && pilot!=GamePanel.player && !pilot.isDead())
                    EnemyRewards.shareVictory(e,pilot,runSeed^k);
            }
        }
        defeatedEnemies.clear();
        return fleet;
    }

    public static RivalFleet resolveImpact(RivalFleet fleet, int waveNumber) {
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
                GamePanel.player.takeImpact(e.spec(), waveNumber, e.getX(), e.getY());
                var known = fleet.find(e.spec().seed());
                boolean eligible = e.rivalLevel() > 0 ? known != null && !known.dead()
                        : known == null && fleet.active().size() < 3;
                Rival promoted = eligible ? e.retreatAfterHit(known == null ? null : known.rival(), brokePlate) : null;
                if (promoted != null) {
                    // Отступление не считается победой: нет очков, распада и добычи.
                    fleet = fleet.record(promoted, e.escapeRecord(waveNumber));
                    GamePanel.enemies.remove(i);
                    GamePanel.texts.add(new Text(ex, ey, 1700, promoted.name() + " " + tr("combatresolver.escaped"), UiTheme.GOLD));
                }
                break;
            }
        }
        return fleet;
    }
}
