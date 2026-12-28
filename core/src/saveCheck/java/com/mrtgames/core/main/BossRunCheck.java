package com.mrtgames.core.main;

import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.spawning.ShipSpec.Boss;
import com.mrtgames.core.spawning.WaveEvent;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.util.function.Supplier;

import static com.mrtgames.core.main.GamePanel.*;

/** Проверяем стык автосохранения, событий и победы над боссом в отдельном профиле. */
public final class BossRunCheck {
    private BossRunCheck() {}

    public static void run(Supplier<ProgressSave> reopen) {
        for (var mode : GameMode.values()) {
            for (var event : WaveEvent.values()) {
                if (event == WaveEvent.NONE) continue;
                checkWave(reopen, mode, event, 10, Boss.MINI);
                checkWave(reopen, mode, event, 25, Boss.DREADNOUGHT);
                checkWave(reopen, mode, event, 100, Boss.FLAGSHIP);
            }
        }
        System.out.println("Boss checkpoints: 27 scenarios passed");
    }

    private static void checkWave(Supplier<ProgressSave> reopen, GameMode mode, WaveEvent event,
                                  int wave, Boss type) {
        String scenario = mode + "/" + type + "/" + event;
        long seed = 1;
        while (seed < 1000 && WaveEvent.at(wave, seed) != event) seed++;
        var panel = new GamePanel();
        try {
            var sim = panel.initializeRun(reopen.get());
            while (getSelectedMode() != mode) toggleSelectedMode();
            restartRun();
            var gear = Loadout.STOCK.with(Loadout.Slot.HULL, Loadout.Part.PLASMA_HULL)
                    .with(Loadout.Slot.LEFT_SIDE, Loadout.Part.PLASMA_LEFT_SIDE);
            player.progress().equip(gear);
            sim.resumeAtWave(wave, RivalFleet.EMPTY, seed);
            sim.update();
            var initial = getSavedProgress();
            sim = panel.initializeRun(reopen.get());
            if (!initial.equals(getSavedProgress()) || !continueSavedRun()) throw new AssertionError(scenario);
            sim.update();
            if (sim.event() != event || getGameMode() != mode || !player.progress().loadout().equals(gear))
                throw new AssertionError("Восстановление сборки " + scenario);
            for (int i = 0; i < 180; i++) sim.update();
            var boss = enemies.stream().filter(e -> e.spec().boss() == type).findFirst()
                    .orElseThrow(() -> new AssertionError("Состав волны " + scenario));
            // Дозированные попадания вместо зависимости от точности бота. Обработку гибели выполняет игра.
            for (int i = 0; i < 200 && boss.boss().turret() > 0 && !boss.isDead(); i++)
                boss.hitByShot(100, BossEncounter.Part.TURRET);
            if (boss.boss().turret() > 0 || boss.isDead()) throw new AssertionError("Турель " + scenario);
            for (int tick = 0; tick < 30 && !enemies.isEmpty(); tick++) {
                for (var enemy : enemies) {
                    for (int i = 0; i < 50 && !enemy.isDead(); i++) enemy.hit(100000);
                }
                sim.update();
            }
            int combatScore = player.getScore();
            sim.update();
            var won = getSavedProgress();
            if (won.waveNumber() != wave + 1 || player.progress().bosses() != 1
                    || combatScore < boss.reward() || won.score() != combatScore + event.score) throw new AssertionError("Награда " + scenario);
            sim = panel.initializeRun(reopen.get());
            if (!won.equals(getSavedProgress()) || !continueSavedRun()) throw new AssertionError("Загрузка " + scenario);
            sim.update();
            if (player.getScore() != won.score() || player.progress().bosses() != 1
                    || player.getAmmo() != won.ammo() || player.missiles != won.missiles())
                throw new AssertionError("Повторная награда " + scenario);
        } finally {
            panel.dispose();
        }
    }
}
