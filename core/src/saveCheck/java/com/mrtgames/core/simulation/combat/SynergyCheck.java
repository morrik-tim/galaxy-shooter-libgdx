package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.RunStats;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.SplittableRandom;

import static com.mrtgames.core.coop.GamePanel.*;
import static com.mrtgames.core.entities.enemy.BossEncounter.Part.MISS;
import static com.mrtgames.core.simulation.combat.CollisionCheck.check;
import static com.mrtgames.core.simulation.combat.CollisionCheck.missileTarget;

/** Сочетания бонусов в настоящем обработчике попаданий и выдачи наград. */
final class SynergyCheck {
    private SynergyCheck() {}

    static void run() {
        secondaryBlast();
        combo(20,0,Perk.PIERCE,Perk.SHOCK);
        combo(20,0,Perk.BOUNCE,Perk.SHOCK);
        combo(0,15,Perk.PIERCE,Perk.SALVAGE);
        combo(0,15,Perk.BOUNCE,Perk.SALVAGE);
        combo(38,0,Perk.PIERCE,Perk.BOUNCE,Perk.SHOCK);
        combo(0,30,Perk.PIERCE,Perk.BOUNCE,Perk.SALVAGE);
        combo(20,25,Perk.BOUNCE,Perk.SHOCK,Perk.SALVAGE);
        cascade();
        regeneration();
    }

    private static void reset() {
        player.resetForNewRun(GameMode.NORMAL);
        enemies.clear();
        bullets.clear();
        powerUps.clear();
        explosions = new ArrayList<>();
        texts = new ArrayList<>();
    }

    private static CombatResolver withRoll(int roll) {
        for (long seed=0;seed<10000;seed++) {
            if (new SplittableRandom(seed).nextInt(100)==roll) {
                var combat = new CombatResolver();
                combat.seedRewards(seed);
                return combat;
            }
        }
        throw new AssertionError("Нет начального значения для броска " + roll);
    }

    private static void cascade() {
        for (int level=1;level<=3;level++) {
            reset();
            var ship = player.progress();
            for (int i=0;i<level;i++) {
                ship.upgrade(Perk.PIERCE);
                ship.upgrade(Perk.BOUNCE);
            }
            var shot = new Bullet(0,100,100,ship);
            var first = fragileDrone(90);
            check(shot.registerHit(first) && shot.bounceFrom(first), "Отскок Каскада");
            var target = missileTarget(100,ShipSpec.Boss.NONE,false);
            int hp = target.remainingHealth();
            enemies.add(target);
            bullets.add(shot);
            new CombatResolver().resolve(RivalFleet.EMPTY,1,42);
            check(hp-target.remainingHealth()==100+10*(level-1), "Ранг Каскада " + level);
        }
    }

    private static void regeneration() {
        for (int roll : new int[]{19,20}) {
            reset();
            var ship = player.progress();
            ship.damage();
            ship.equip(Loadout.STOCK.with(Loadout.Slot.NOSE,Loadout.Part.EXPLOSIVE));
            for (var perk : new Perk[]{Perk.SHOCK,Perk.SALVAGE}) {
                ship.upgrade(perk);
                ship.upgrade(perk);
            }
            enemies.add(fragileDrone(100));
            enemies.add(fragileDrone(140));
            bullets.add(new Bullet(0,100,100,ship,false,Loadout.Slot.NOSE));
            withRoll(roll).resolve(RivalFleet.EMPTY,1,42);
            check(scraps()==(roll<20 ? 1 : 0), "Порог регенерации");
        }
    }

    private static long scraps() {
        return powerUps.stream().filter(p -> p.getType()==PowerUp.TYPE_SCRAP).count();
    }

    private static Enemy fragileDrone(int x) {
        var drone = new Enemy(ShipSpec.drone(x), 1) {
            @Override public double getX() { return x; }
            @Override public double getY() { return 100; }
            @Override public BossEncounter.Part contact(double px, double py, double radius) {
                return !isDead() && Math.abs(px-x) <= 5 ? BossEncounter.Part.CORE : MISS;
            }
        };
        drone.hit(drone.remainingHealth() - 1);
        return drone;
    }

    private static void secondaryBlast() {
        // После пробития вторая цель запускает волну. Крайний дрон достижим только цепным взрывом.
        for (boolean explosive : new boolean[]{false, true}) {
            reset();
            var ship = player.progress();
            ship.damage();
            for (var perk : new Perk[]{Perk.PIERCE, Perk.SHOCK, Perk.SALVAGE}) {
                ship.upgrade(perk);
                ship.upgrade(perk);
            }
            if (explosive) ship.equip(Loadout.STOCK.with(Loadout.Slot.NOSE, Loadout.Part.EXPLOSIVE));
            int reward = 0;
            for (int x : new int[]{100, 100, 140, 150}) {
                var drone = fragileDrone(x);
                enemies.add(drone);
                reward += drone.reward();
            }
            var outside = fragileDrone(190);
            enemies.add(outside);
            bullets.add(new Bullet(0,100,100,ship,false,Loadout.Slot.NOSE));
            var combat = new CombatResolver();
            combat.resolve(RivalFleet.EMPTY,1,42);
            check(enemies.size()==1 && enemies.get(0)==outside, "Вторичные убийства не создают новую волну");
            check(ship.stats().get(RunStats.Key.GUN)==(explosive ? 1 : 2)
                    && ship.stats().get(RunStats.Key.BLAST)==(explosive ? 3 : 2), "Раздельный учёт прямого урона и взрыва");
            check(scraps()==1,
                    "Боевой ремонт даёт одну деталь за несколько жертв");
            check(player.getScore()==reward, "Одна награда за каждого дрона");
            combat.resolve(RivalFleet.EMPTY,1,42);
            check(player.getScore()==reward, "Повторный шаг не дублирует награды");
        }
    }

    // Предыдущая цель уже убита. Проверяем эффекты следующего попадания до и после порога выпадения.
    private static void combo(int blastDamage, int scrapChance, Perk... perks) {
        for (int roll : new int[]{Math.max(0, scrapChance-1), scrapChance}) {
            reset();
            var ship = player.progress();
            ship.damage();
            for (var perk : perks) {
                ship.upgrade(perk);
                ship.upgrade(perk);
            }
            var shot = new Bullet(0,100,100,ship);
            var first = fragileDrone(90);
            check(shot.registerHit(first), "Первый контакт");
            shot.recordKill();
            shot.bounceFrom(first);
            var nearby = missileTarget(140, ShipSpec.Boss.NONE, false);
            enemies.add(fragileDrone(100));
            enemies.add(nearby);
            bullets.add(shot);
            var combat = withRoll(roll);
            int hp = nearby.remainingHealth();
            combat.resolve(RivalFleet.EMPTY,1,42);
            String recipe = Arrays.toString(perks);
            check(hp-nearby.remainingHealth()==blastDamage, "Сила вторичной волны " + recipe);
            check(scraps()==(roll<scrapChance ? 1 : 0),
                    "Шанс ремонта " + recipe);
        }
    }
}
