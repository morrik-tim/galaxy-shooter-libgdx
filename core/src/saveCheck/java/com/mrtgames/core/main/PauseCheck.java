package com.mrtgames.core.main;

import com.mrtgames.core.audio.Audio;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.simulation.CombatClock;
import static com.mrtgames.core.main.GamePanel.*;

/** Прогоняем кадры без окна, системного аудио и профиля игрока. */
public final class PauseCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(ProgressSave temporary) {
        var panel = new GamePanel();
        var sim = panel.initializeRun(temporary);
        a_pickup = a_fire = new Audio("", 0);
        a_fire.setLevel(0);
        try {
            restartRun();
            player.takeDamage();
            player.setFiring(true);
            setBoostHeld(true);
            powerUps.add(new PowerUp(4, player.getX(), player.getY()));
            float step = 1f / UPDATE_RATE;
            panel.advanceFrame(step);
            check(sim.isSlowDownActive() && !pickupEffects.isEmpty(), "Подбор замедления");
            long paused = CombatClock.nanos();
            for (var screen : STATES.values()) {
                if (screen == STATES.PLAY) continue;
                states = screen;
                for (int i = 0; i < 600; i++) panel.advanceFrame(step);
                check(CombatClock.nanos() == paused, "Таймеры остановлены на экране " + screen);
            }
            states = STATES.PLAY;
            setBoostHeld(true);
            panel.advanceFrame(step);
            check(!player.isVulnerable() && sim.getShiftDiffTimer() == 33 && sim.getSlowDownTimerDiff() == 16,
                    "После паузы защита и бонусы продолжаются с прежнего места");
            check(bullets.isEmpty() && !texts.isEmpty() && !pickupEffects.isEmpty(), "Пауза не ускоряет стрельбу и эффекты");
            for (int tick = 3; tick <= 181; tick++) {
                panel.advanceFrame(step);
                if (tick == 15) {
                    check(!bullets.isEmpty(), "Стрельба возобновлена");
                    player.setFiring(false);
                }
                if (tick == 77) check(!player.isVulnerable(), "Защита не истекла раньше срока");
                if (tick == 78) check(player.isVulnerable(), "Защита длится 1,3 секунды");
                if (tick == 180) check(enemies.isEmpty(), "Отсчёт перед волной");
            }
            check(!enemies.isEmpty() && texts.isEmpty() && pickupEffects.isEmpty(), "Волна через три секунды");
            // Сбрасываем отсчёт до появления противников, чтобы проверить длительные эффекты без боя.
            enemies.clear();
            for (int tick = 182; tick <= 480; tick++) {
                if (tick % 120 == 0) sim.beginWave(1);
                panel.advanceFrame(step);
                if (tick == 360) check(sim.isSlowDownActive(), "Замедление ещё активно");
                if (tick == 361) check(!sim.isSlowDownActive(), "Замедление длится шесть секунд");
                if (tick == 479) check(player.getShifting(), "Рывок ещё активен");
            }
            setBoostHeld(true);
            check(!player.getShifting(), "Без повторного нажатия рывок не начинается заново");
        } finally {
            panel.dispose();
        }
    }
}
