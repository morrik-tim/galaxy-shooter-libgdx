package com.mrtgames.core.main;

import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.spawning.ShipSpec;

import static com.mrtgames.core.main.GamePanel.*;

/** Прогоняем кадры без окна, системного аудио и профиля игрока. */
public final class PauseCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void checkReactor(GamePanel panel, float step) {
        restartRun();
        panel.advanceFrame(step);
        var ship = player.progress();
        ship.earn(ship.xpToEvolution(),42);
        ship.evolve(ship.evolution().choices(42).get(0),42);
        // Во время выбора награды симуляция остановлена. Сначала завершаем все выборы MK I.
        while (ship.awaitingPart()) ship.choosePart(new com.mrtgames.core.screens.menu.PartsMenu(42,ship).choice());
        ship.equip(Loadout.STOCK.with(Slot.LEFT_WING,Part.INFERNO_LEFT_WING)
                .with(Slot.RIGHT_WING,Part.INFERNO_RIGHT_WING));
        var snapshot = ship.snapshot();
        int center = player.volleySize()-2;
        for (int wings=0;wings<=2;wings++) {
            bullets.clear();
            player.restoreFromCheckpoint(snapshot,0,0,0,3,GameMode.HARDCORE,center+wings,0);
            player.setFiring(true);
            for (int i=0;i<20 && bullets.isEmpty();i++) panel.advanceFrame(step);
            check(player.getAmmo()==0 && bullets.size()==center+wings && player.energyPercent()==100-wings
                    && player.heatPercent()==(90 + 12*(center+wings-1))/60,
                    "Расход энергии за фактический залп " + wings + " / " + bullets.size() + " / " + player.energyPercent());
        }
        int heat = player.heatPercent();
        states = STATES.MENU;
        for (int i=0;i<60;i++) panel.advanceFrame(step);
        check(heat>0 && player.heatPercent()==heat, "На паузе тепло не меняется");
        states = STATES.PLAY;
        player.restoreFromCheckpoint(snapshot,0,0,0,3,GameMode.NORMAL,0,0);
        check(player.heatPercent()==0, "Контрольная точка с холодными орудиями");
        player.setShifting(true);
        for (int i=0;i<384;i++) player.update();
        check(player.reservePower() && player.volleySize()==center,"Основное орудие в резерве");
        player.setShifting(false);
        for (int i=0;i<72;i++) player.update();
        check(!player.reservePower() && player.volleySize()==center+2,"Возврат боковых орудий");
    }

    private static void checkResupply(ProgressSave profile, GamePanel panel, float step) {
        resizeArena(1920, 1080);
        profile.save(new ProgressSave.Checkpoint(21, 80, 2, 0, 0, 3, GameMode.HARDCORE, 0, 0, true));
        check(continueSavedRun(), "Восстановление Hardcore с пустым магазином");
        mouseX = 0;
        mouseY = player.getY();
        player.setUp(true);
        for (int i = 0; i < 360; i++) player.update();
        player.setUp(false);
        check(player.getX() < 150, "Игрок у левой границы");
        powerUps.add(new PowerUp(PowerUp.TYPE_AMMO, fieldWidth() - 50, 300));
        // Держим одного врага у входа на арену, чтобы проверить только таймер снабжения.
        for (int tick = 1; tick <= 720; tick++) {
            enemies.clear();
            enemies.add(new Enemy(ShipSpec.drone(1), 21));
            panel.advanceFrame(step);
            check(powerUps.size() == (tick < 360 ? 1 : 2), "Срок выдачи или дублирование боезапаса");
        }
        check(Math.abs(powerUps.get(1).getX() - player.getX()) <= 204, "Ящик доступен со своего края");
    }

    private static void checkCombat(GamePanel panel, float step) {
        restartRun();
        panel.advanceFrame(step);
        var target = new Enemy(ShipSpec.drone(10), 1);
        enemies.add(target);
        int score = player.getScore();
        target.hit(100000);
        panel.advanceFrame(step);
        check(enemies.isEmpty() && player.getScore() == score + target.reward()
                && player.progress().kills() == 1, "Награда за уничтожение");
        powerUps.clear();
        int missiles = player.missiles;
        for (int type : new int[]{2, 3, 7, PowerUp.TYPE_MISSILE, PowerUp.TYPE_AMMO}) {
            powerUps.add(new PowerUp(type, player.getX(), player.getY()));
        }
        panel.advanceFrame(step);
        check(player.getSpeed() == 4 && player.getPowerLevel() == 2 && player.missiles == missiles + 1
                && player.getAmmo() == 540 && powerUps.isEmpty(), "Одновременный подбор бонусов");
        panel.advanceFrame(step);
        check(player.progress().kills() == 1 && player.getScore() == score + target.reward()
                && player.missiles == missiles + 1, "Нет повторной награды");
    }

    private static void click(GamePanel panel, int x, int y) {
        mouseX = x;
        mouseY = y;
        leftMouse = true;
        panel.advanceFrame(0);
        leftMouse = false;
    }

    private static void checkScreens(GamePanel panel, float step) {
        var checkpoint = getSavedProgress();
        check(checkpoint != null && checkpoint.gameMode() == GameMode.HARDCORE, "Профиль перед паузой");
        states = STATES.MENU;
        panel.resizeFrame(400, 600);
        mouseX = 200;
        mouseY = 301;
        leftMouse = true;
        panel.drawFrame();
        panel.drawFrame();
        check(states == STATES.MENU, "Рисование не выполняет перезапуск");
        panel.advanceFrame(0);
        check(states == STATES.CONFIRM_RESTART, "Запрос перезапуска при обновлении");
        click(panel, 200, 307);
        check(states == STATES.MENU && checkpoint == getSavedProgress(), "Отмена сохраняет волну");
        click(panel, 200, 493);
        check(states == STATES.REPORT, "Отчёт о корабле");
        click(panel, 200, 540);
        panel.drawFrame();
        click(panel, 282, 485);
        panel.drawFrame();
        click(panel, 200, 540);
        check(states == STATES.REPORT, "Из справочника возвращаемся в отчёт");
        click(panel, 313, 540);
        check(states == STATES.MENU, "Из отчёта возвращаемся в паузу");
        click(panel, 200, 365);
        check(states == STATES.MENUDEF, "Главное меню");
        toggleSelectedMode();
        check(getSelectedMode() != getGameMode(), "Выбор нового режима не влияет на текущий");
        click(panel, 200, 352);
        check(states == STATES.PLAY && getSelectedMode() == GameMode.HARDCORE
                && player.missiles == checkpoint.missiles(), "Продолжение с сохранёнными ресурсами");
        var ship = player.progress();
        ship.earn(ship.xpToEvolution(), activeSeed());
        panel.advanceFrame(step);
        check(states == STATES.EVOLUTION, "Открытие эволюции");
        click(panel, 200, 258);
        var chosen = evolutionMenu.choice();
        mouseY = 534;
        leftMouse = true;
        panel.drawFrame();
        panel.drawFrame();
        check(states == STATES.EVOLUTION && ship.evolution().mark() == 1, "Рисование не подтверждает эволюцию");
        panel.advanceFrame(0);
        check(states == STATES.PLAY && ship.evolution().current() == chosen
                && ship.evolution().mark() == 2, "Один клик устанавливает один корпус");
        player.setUp(true);
        player.gainSpeed();
        for (int i = 0; i < 30; i++) player.update();
        restartRun();
        player.update();
        check(player.getSpeed() == 3 && player.getX() == Math.round(fieldWidth() / 2.0) && player.getY() == 500,
                "Новый забег сбрасывает скорость, положение и тягу");
    }

    public static void run(ProgressSave temporary) {
        var panel = new GamePanel();
        var sim = panel.initializeRun(temporary);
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
            check(!player.isVulnerable() && player.getShifting() && player.energyPercent() == 99 && sim.getSlowDownTimerDiff() == 16,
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
            check(player.energyPercent() == 99, "Новая волна восстанавливает заряд");
            for (int tick = 1; tick < 480; tick++) player.update();
            setBoostHeld(true);
            check(!player.getShifting() && player.energyPercent() == 0, "Без повторного нажатия рывок не начинается заново");
            checkReactor(panel, step);
            checkResupply(temporary, panel, step);
            checkCombat(panel, step);
            checkScreens(panel, step);
            WaveEventCheck.run(sim, temporary);
            restartRun();
            double rate = player.volleysPerSecond();
            player.setFiring(true);
            for (int tick = 0; tick < 130; tick++) sim.update();
            player.setFiring(false);
            check(Math.abs(rate * 130 / 60 - player.progress().stats().get(
                    com.mrtgames.core.entities.player.progression.RunStats.Key.FIRED)) < .001,
                    "Отображаемая скорострельность отличается от фактической");
        } finally {
            resizeArena(400, 768);
            panel.dispose();
        }
    }
}
