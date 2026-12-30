package com.mrtgames.core.verification.graphics;

import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.RunStats.Key;
import com.mrtgames.core.simulation.combat.CombatResolver;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import java.util.Set;

import static com.mrtgames.core.entities.enemy.BossEncounter.Part.CORE;
import static com.mrtgames.core.entities.player.progression.Loadout.Part.*;
import static com.mrtgames.core.coop.GamePanel.*;

final class ArsenalCheck {
    private static Enemy target(ShipSpec.Mod... mods) {
        return new Enemy(new ShipSpec(ShipSpec.Role.TANK, 3, ShipSpec.Rarity.values()[mods.length],
                Set.of(mods), ShipSpec.Boss.NONE, 0, 42), 1);
    }
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Проверка вооружения");
    }
    private static void advance(Enemy target, int frames) {
        for (int i = 0; i < frames; i++) target.update();
    }
    static void run() {
        var fire = target();
        int hp = fire.remainingHealth();
        fire.hitByShot(100, CORE, INCENDIARY);
        advance(fire, 59);
        fire.hitByShot(100, CORE, INCENDIARY);
        advance(fire, 1);
        check(fire.remainingHealth() == hp - 225);
        advance(fire, 239);
        check(!fire.burning() && fire.remainingHealth() == hp - 300);
        check(player.progress().stats().get(Key.FIRE) == 100);
        var ice = target(ShipSpec.Mod.RESIST);
        ice.hitByShot(100, CORE, CRYO);
        advance(ice, 89);
        check(ice.chilled());
        advance(ice, 1);
        check(!ice.chilled());
        var shield = target(ShipSpec.Mod.SHIELD);
        hp = shield.remainingHealth();
        shield.hitByShot(100, CORE, ENERGY);
        check(shield.overloaded() && shield.remainingHealth() == hp);
        shield.hit(100);
        check(shield.remainingHealth() == hp - 100);
        advance(shield, 180);
        check(!shield.overloaded());
        shield.hit(100);
        check(shield.remainingHealth() == hp - 100);
        var plasma = Loadout.STOCK.with(Slot.HULL,PLASMA_HULL).with(Slot.STERN,PLASMA_STERN);
        var barrier = target(ShipSpec.Mod.SHIELD);
        barrier.hitByShot(100,CORE,STOCK,plasma);
        advance(barrier,29);
        check(barrier.overloaded());
        advance(barrier,1);
        check(!barrier.overloaded());
        var frost = Loadout.STOCK.with(Slot.HULL,CRYO_HULL).with(Slot.STERN,CRYO_STERN);
        var chilled = target(ShipSpec.Mod.RESIST);
        chilled.hitByShot(100,CORE,STOCK,frost);
        advance(chilled,14);
        check(chilled.chilled());
        advance(chilled,1);
        check(!chilled.chilled());
        var plate = target(ShipSpec.Mod.ARMOR);
        plate.hitByShot(100, CORE, AP);
        plate.hit(100);
        check(plate.remainingHealth() == hp - 100);
        var ship = player.progress();
        ship.equip(Loadout.STOCK.with(Loadout.Slot.NOSE, EXPLOSIVE));
        var one = target();
        var two = target();
        enemies.clear();
        enemies.add(one);
        enemies.add(two);
        bullets.add(new Bullet(0, (int)one.getX(), (int)one.getY(), ship));
        ship.stats().add(Key.FIRED, 1);
        new CombatResolver().resolve(RivalFleet.EMPTY, 1, 42);
        check(ship.stats().get(Key.BLAST) == 40 && ship.stats().get(Key.GUN) == 80);
        ship.equip(Loadout.STOCK.with(Slot.HULL,DEMOLITION_HULL).with(Slot.STERN,DEMOLITION_STERN));
        bullets.add(new Bullet(0,(int)one.getX(),(int)one.getY(),ship));
        ship.stats().add(Key.FIRED,1);
        new CombatResolver().resolve(RivalFleet.EMPTY,1,42);
        check(ship.stats().get(Key.BLAST)==50);
        ship.equip(Loadout.STOCK.with(Slot.HULL,RICOCHET_HULL).with(Slot.STERN,RICOCHET_STERN));
        check(new Bullet(0,100,100,ship).canBounce() && !new Bullet(0,100,100,ship,true).canBounce());
        ship.equip(Loadout.STOCK);
        for (var perk : com.mrtgames.core.entities.player.progression.Perk.ALL) {
            ship.upgrade(perk);
            ship.upgrade(perk);
        }
        var perks = com.mrtgames.core.entities.player.progression.Perk.ALL;
        for (int i=0; i<4; i++) for (int j=i+1; j<4; j++) {
            check(ship.synergy(perks.get(i), perks.get(j)) == 1);
            for (int k=j+1; k<4; k++) check(ship.synergy(perks.get(i), perks.get(j), perks.get(k)) == 1);
        }
        var b = new Bullet(180, 0, 100, ship);
        check(b.registerHit(one) && !b.reflected() && b.bounceFrom(one) && b.beforeBounce() == 1 && b.reflected());
        check(b.spendWave() && !b.spendWave() && b.spendScrap() && !b.spendScrap());
        check(ship.stats().accuracy() == 100 && ship.stats().get(Key.HITS) == 2);
        var pilot = new com.mrtgames.core.entities.player.Player();
        pilot.resetForNewRun(com.mrtgames.core.coop.GameMode.NORMAL);
        var gear = Loadout.STOCK.with(Slot.LEFT_WING, INFERNO_LEFT_WING)
                .with(Slot.RIGHT_WING, BASTION_RIGHT_WING).with(Slot.LEFT_SIDE, INFERNO_LEFT_SIDE);
        pilot.progress().equip(gear);
        check(pilot.volleySize()==1 && gear.fireTier()==1);
        for (int mark=2; mark<=3; mark++) {
            var progress = pilot.progress();
            progress.earn(progress.xpToEvolution(), 42);
            progress.evolve(progress.evolution().choices(42).get(0),42);
            check(pilot.volleySize()==7);
        }
        double weight = pilot.payloadKg();
        pilot.gainArmor(1);
        while (pilot.getArmor()>0) {
            pilot.takeImpact(one.spec(),1,pilot.getX()-10,pilot.getY()-5);
            check(!pilot.progress().loadout().needsRepair());
        }
        pilot.takeImpact(one.spec(),1,pilot.getX()-10,pilot.getY()-5);
        check(pilot.progress().loadout().at(Slot.LEFT_WING).worn() && pilot.volleySize()==7);
        check(pilot.progress().active().fireTier()==gear.fireTier() && pilot.payloadKg()==weight);
        pilot.takeImpact(one.spec(),1,pilot.getX()-10,pilot.getY()-5);
        check(pilot.progress().loadout().at(Slot.LEFT_WING).broken() && pilot.volleySize()==6);
        check(pilot.progress().active().fireTier()==0 && pilot.payloadKg()==weight);
        pilot.clearFault();
        var saved = pilot.progress().snapshot();
        pilot.progress().restore(com.mrtgames.core.coop.GameMode.NORMAL,saved);
        check(pilot.volleySize()==6);
        pilot.gainLife();
        check(pilot.volleySize()==7 && pilot.progress().active().equals(gear));
        pilot.launchMissile();
        check(bullets.get(bullets.size()-1).round==INCENDIARY && pilot.missiles==0);
        bullets.remove(bullets.size()-1);
    }
}
