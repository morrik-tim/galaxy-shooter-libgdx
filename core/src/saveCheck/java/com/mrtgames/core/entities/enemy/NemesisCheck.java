package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.mrtgames.core.spawning.rivals.RivalFleet.*;

import java.util.List;
import java.util.Set;

import static com.mrtgames.core.entities.enemy.BossEncounter.Part.CORE;
import static com.mrtgames.core.main.GamePanel.enemies;

/** Проверяем живые попадания, отложенный выстрел и единственный резерв отряда. */
public final class NemesisCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run() {
        var before = GamePanel.player;
        var ships = List.copyOf(enemies);
        try {
            resistance(Outcome.FIRE, Part.INCENDIARY);
            resistance(Outcome.CRYO, Part.CRYO);
            resistance(Outcome.ENERGY, Part.ENERGY);
            resistance(Outcome.MISSILE, Part.STOCK);
            hunt(false);
            hunt(true);
        } finally {
            GamePanel.player = before;
            enemies.clear();
            enemies.addAll(ships);
        }
    }

    private static void resistance(Outcome attack, Part round) {
        var target = new Enemy(new ShipSpec(ShipSpec.Role.TANK, 2, ShipSpec.Rarity.COMMON,
                Set.of(), ShipSpec.Boss.NONE, 2, 42), 40);
        var officer = new Rival(2, 2, 2, 42);
        var entry = new Entry(officer, List.of(new Meeting(1, attack, true), new Meeting(2, attack, false)));
        target.restoreRival(entry);
        int hp = target.remainingHealth();
        if (attack == Outcome.MISSILE) target.hitByMissile(100, CORE);
        else target.hitByShot(100, CORE, round);
        check(target.remainingHealth() == hp - 75 && target.escapeRecord(3).outcome() == attack,
                "Сопротивление " + attack);
        target.hitByShot(100, CORE);
        check(target.remainingHealth() == hp - 175 && target.escapeRecord(3).outcome() == Outcome.GUNFIRE,
                "Смешанный обстрел " + attack);
    }

    private static void hunt(boolean dodge) {
        class Pilot extends Player {
            int hits, offset;
            @Override public int getX() { return 200 + offset; }
            @Override public int getY() { return 300; }
            @Override public void takeImpact(ShipSpec ship, int wave, double x, double y) { hits++; }
        }
        var pilot = new Pilot();
        GamePanel.player = pilot;
        enemies.clear();
        var fleet = RivalFleet.legacy(new Rival(2, 1, 3, 200));
        int total = CreateNewEnemies.planFleet(47, fleet, 123).size();
        CreateNewEnemies.spawnFleet(enemies, 47, fleet, 123);
        var leader = enemies.get(0);
        check(enemies.size() == total - 1, "Резерв появился раньше времени");
        for (int i = 0; i < 500 && !leader.targeting(); i++) leader.update();
        check(leader.targeting(), "Командир не захватил цель");
        if (dodge) pilot.offset = 100;
        for (int i = 0; i < 59; i++) leader.update();
        check(leader.targeting() && pilot.hits == 0, "Слишком ранний удар");
        leader.update();
        check(!leader.targeting() && pilot.hits == (dodge ? 0 : 1), "Прицел должен оставаться на месте");
        check(enemies.size() == total, "Не появился резерв");
        for (int i = 0; i < 300; i++) leader.update();
        check(enemies.size() == total, "Повторный вызов подкрепления");
    }
}
