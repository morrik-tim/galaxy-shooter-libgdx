package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.*;
import java.util.List;
import java.util.Set;

public final class SquadCheck {
    private static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }

    private static Enemy at(Role role, int x, long seed) {
        var spec = new ShipSpec(role, 1, Rarity.COMMON, Set.of(), Boss.NONE, 0, seed);
        return new Enemy(spec, 50) {
            @Override boolean inFormation() { return !isDead(); }
            @Override public double getX() { return x; }
            @Override public double getY() { return 200; }
        };
    }

    public static void run() {
        var left = at(Role.INTERCEPTOR, 120, 6);
        var right = at(Role.INTERCEPTOR, 160, 8);
        var guard = at(Role.GUARDIAN, 180, 2);
        var pair = List.of(left, guard, right);
        check(SquadTactics.flank(left, pair) == -SquadTactics.flank(right, pair), "Парный заход");
        var medic = at(Role.SUPPORT, 180, 3);
        var engineer = at(Role.ENGINEER, 180, 4);
        var tank = at(Role.TANK, 200, 5);
        var sniper = at(Role.SNIPER, 220, 7);
        var far = at(Role.CARRIER, 430, 9);
        var fleet = List.of(left, guard, tank, sniper, far);
        check(SquadTactics.partner(tank, fleet) == sniper, "Танк прикрывает дальнюю линию");
        check(Math.cos(SquadTactics.standoff(sniper, 250, 200, 220)) < 0, "Отход снайпера");
        check(Math.cos(SquadTactics.standoff(sniper, 510, 200, 220)) > 0, "Сближение снайпера");
        check(Math.abs(Math.cos(SquadTactics.standoff(sniper, 440, 200, 220))) < .01, "Боковое движение");
        check(SquadTactics.partner(guard, fleet) == sniper, "Прикрытие снайпера");
        check(Math.cos(SquadTactics.heading(guard, sniper, 380, 200)) > 0, "Выход перед целью");
        check(Math.sin(SquadTactics.heading(medic, sniper, 380, 200)) < 0
                && Math.sin(SquadTactics.heading(engineer, sniper, 380, 200)) > 0, "Разные стороны тыла");
        left.hit(left.remainingHealth() / 2);
        check(SquadTactics.partner(medic, fleet) == left, "Приоритет раненого");
        var plated = new Enemy(new ShipSpec(Role.SNIPER, 1, Rarity.ENHANCED,
                Set.of(Mod.ARMOR), Boss.NONE, 0, 1), 50) {
            @Override boolean inFormation() { return true; }
            @Override public double getX() { return 181; }
            @Override public double getY() { return 200; }
        };
        check(SquadTactics.partner(engineer, List.of(plated, tank)) == tank, "Броня нужна танку");
        guard.hit(guard.remainingHealth() * 3 / 4);
        check(SquadTactics.partner(guard, fleet) == tank
                && Math.cos(SquadTactics.heading(guard, tank, 380, 200)) < 0, "Отход за танк");
        tank.hit(tank.remainingHealth());
        check(SquadTactics.partner(guard, fleet) == null, "Уничтоженное прикрытие");
        check(SquadTactics.partner(medic, List.of(medic, far)) == null, "Граница отряда");
        check(SquadTactics.partner(medic, List.of(new Enemy(ShipSpec.drone(1), 1))) == null, "До входа на арену");
    }
}
