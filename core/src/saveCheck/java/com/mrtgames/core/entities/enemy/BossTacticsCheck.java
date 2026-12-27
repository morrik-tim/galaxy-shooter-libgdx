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

    private static double enterSecondPhase(BossEncounter boss) {
        double remaining = (boss.phases().get(1).startPercent() - 1) / 100.0;
        boss.tick(remaining, 0);
        check(boss.phase() == 1 && boss.comboStep() == 1 && boss.clock() == 1, "Начало серии");
        return remaining;
    }

    private static void combo(Boss type, Move finisher) {
        var boss = fight(type);
        double remaining = enterSecondPhase(boss);
        for (int i = 1; i <= BossEncounter.WARNING; i++)
            check(boss.tick(remaining, 0) == (i == BossEncounter.WARNING), "Первый удар " + type);
        for (int i = 0; i < 100 && boss.active(); i++) boss.tick(remaining, 0);
        for (int i = 0; i < 45; i++) {
            check(boss.exposed() && boss.comboStep() == 1, "Контратака между ударами");
            boss.tick(remaining, 1);
        }
        check(boss.move() == finisher && boss.comboStep() == 2 && boss.angle() == 1, "Новое наведение");
        for (int i = 1; i <= BossEncounter.WARNING; i++) {
            check(boss.warning() && boss.clock() == i, "Предупреждение перед вторым ударом");
            check(boss.tick(remaining, 2) == (i == BossEncounter.WARNING), "Второй удар " + type);
        }
        for (int i = 0; i < 120; i++) check(!boss.tick(remaining, 0), "Нет третьего удара");
        check(boss.comboStep() == 0, "Завершение серии");
    }

    private static void cancelCombo() {
        var boss = fight(Boss.DREADNOUGHT);
        double remaining = enterSecondPhase(boss);
        // Турель не нужна для первого приёма, но необходима для кругового залпа.
        boss.damage(Part.TURRET, 1500);
        check(boss.warning() && boss.comboStep() == 0, "Отмена только второго удара");
        for (int i = 1; i < 225; i++) {
            boss.tick(remaining, 0);
            check(boss.clock() == i + 1, "Нет досрочного залпа без турели");
        }
        boss = fight(Boss.FLAGSHIP);
        remaining = enterSecondPhase(boss);
        for (int i = 0; i < 200 && boss.comboStep() == 1; i++) boss.tick(remaining, 0);
        check(boss.comboStep() == 2, "Подготовка второго удара");
        boss.tick(.01, 2);
        check(boss.phase() == 3 && boss.comboStep() == 1 && boss.clock() == 1, "Смена фазы сбрасывает серию");
        check(boss.move() == boss.phases().get(3).move(), "Новый приём вместо старого залпа");
    }

    private static void rageAndCriticals() {
        var boss = fight(Boss.MINI);
        boss.tick(.26, 0);
        check(!boss.enraged(), "До порога ярости");
        boss.tick(.25, 0);
        check(boss.enraged() && boss.clock() == 2, "Ярость не прерывает телеграф");
        boss.tick(.28, 0);
        check(boss.enraged(), "Регенерация не сбрасывает ярость");
        var enemy = new Enemy(new ShipSpec(ShipSpec.Role.FIGHTER,1,ShipSpec.Rarity.COMMON,
                Set.of(),Boss.DREADNOUGHT,0,20),25);
        boss = enemy.boss();
        boss.tick(1,0);
        Part first = boss.weakPoint();
        check(first != Part.MISS, "Есть уязвимый модуль");
        int hp = enemy.remainingHealth();
        enemy.hit(100,first);
        check(hp - enemy.remainingHealth() == 150 && boss.criticalFlash(), "Критический урон");
        for (int i=0; i<240; i++) boss.tick(1,0);
        check(boss.weakPoint()!=first && !boss.criticalFlash(), "Метка сменила модуль");
        boss.damage(boss.weakPoint(), 100000);
        check(boss.weakPoint()==Part.MISS, "Уничтоженная точка недоступна");
    }

    public static void run() {
        rageAndCriticals();
        combo(Boss.MINI, Move.PINPOINT);
        combo(Boss.DREADNOUGHT, Move.RING_FIRE);
        combo(Boss.FLAGSHIP, Move.CROSSFIRE);
        cancelCombo();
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
