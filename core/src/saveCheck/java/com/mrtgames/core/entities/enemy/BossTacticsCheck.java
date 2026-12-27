package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.Boss;
import com.mrtgames.core.entities.enemy.BossEncounter.Move;
import com.mrtgames.core.entities.enemy.BossEncounter.Part;
import java.util.Set;

public final class BossTacticsCheck {
    private static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }

    private static BossEncounter fight(Boss type) {
        return new BossEncounter(new ShipSpec(ShipSpec.Role.FIGHTER, 1, ShipSpec.Rarity.COMMON,
                Set.of(), type, 0, 9), 100);
    }

    private static void interrupt(Boss type, Part part, Move reserve) {
        var boss = fight(type);
        for (int i = 0; i < BossEncounter.WARNING; i++) boss.tick(1, 0);
        boss.damage(part, 1500);
        for (int i = 0; i < 45; i++) {
            check(boss.exposed() && !boss.enabled(), "Сорванная атака " + type);
            check(!boss.tick(.85, 1), "Преждевременный удар " + type);
        }
        check(boss.move() == reserve && boss.angle() == 1, "Запасная тактика " + type);
        for (int i = 1; i <= BossEncounter.WARNING; i++) {
            check(boss.warning() && boss.clock() == i && !boss.exposed(), "Предупреждение " + type);
            check(boss.tick(.85, 2) == (i == BossEncounter.WARNING), "Момент удара " + type);
        }
        check(boss.active(), "Атака резерва " + type);
    }

    private static void secondCycle(Boss type, Move expected, int rays) {
        var boss = fight(type);
        for (int i = 0; i < 241; i++) boss.tick(1, 0);
        check(boss.move() == expected && boss.warning() && boss.volleySize() == rays, "Второй приём " + type);
        double first = boss.shotOffset(0, rays);
        double last = boss.shotOffset(rays - 1, rays);
        switch (expected) {
            case PINPOINT -> check(Math.abs(last - first - Math.toRadians(10)) < 1e-8, "Узкий залп");
            case RING_FIRE -> check(Math.abs(last - Math.PI * 1.6) < 1e-8, "Круговой обстрел");
            case CROSSFIRE -> check(first < 0 && last > 0 && boss.shotOffset(3, rays) == -first, "Коридор");
            default -> throw new AssertionError(expected);
        }
        boss.damage(Part.REACTOR, 1500);
        check(!boss.enabled() && boss.volleySize() == 0, "Реактор отключает залп");
    }

    public static void run() {
        secondCycle(Boss.MINI, Move.PINPOINT, 3);
        secondCycle(Boss.DREADNOUGHT, Move.RING_FIRE, 5);
        secondCycle(Boss.FLAGSHIP, Move.CROSSFIRE, 6);
        interrupt(Boss.MINI, Part.ENGINE, Move.GRAVITY);
        interrupt(Boss.DREADNOUGHT, Part.TURRET, Move.OVERDRIVE);
        interrupt(Boss.FLAGSHIP, Part.HANGAR, Move.BARRIER);
        var boss = fight(Boss.MINI);
        boss.tick(1, 0);
        boss.damage(Part.SHIELD, 1500);
        boss.tick(.85, 0);
        check(boss.clock() == 2 && boss.warning(), "Щит не влияет на рывок");
        boss.damage(Part.REACTOR, 1500);
        for (int i = 0; i < 45; i++) boss.tick(.70, 0);
        check(boss.move() == Move.OVERDRIVE && boss.volleySize() == 0, "Резерв без реактора");
        for (int i = 0; i < BossEncounter.WARNING; i++) boss.tick(.70, 0);
        boss.damage(Part.ENGINE, 1500);
        check(!boss.active() && boss.exposed(), "Прерывание форсажа");
        for (int i = 0; i < 500; i++) check(!boss.tick(.3, 0), "Нет исправных модулей");
        check(!boss.enabled() && !boss.exposed() && !boss.warning(), "Нет ложных предупреждений");
    }
}
