package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.Evolution.Hull;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GameMode;
import java.util.List;

/** Проверяет границу MK IV и сохранение последней специализации в Lab. */
final class HullAbilityCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void run() {
        String key = "galaxy.experimental";
        String old = System.getProperty(key);
        try {
            System.setProperty(key, "false");
            check(ship(Hull.TITAN).progress().evolution().ability() == Hull.TITAN, "Способность в стабильной версии");
            double strafe = ship(Hull.INTERCEPTOR).forwardAcceleration() / 3600;
            double boost = ship(Hull.OVERDRIVE).forwardAcceleration() * 1.25 / 3600;
            System.setProperty(key, "true");
            checkLevelReward();
            for (var hull : Hull.values()) {
                var third = new Evolution(List.of(hull, hull));
                check(third.ability() == null, "Раннее открытие " + hull);
                var fourth = third.with(hull);
                check(fourth.ability() == hull && !hull.description().isBlank(), "MK IV " + hull);
                var other = hull == Hull.TITAN ? Hull.REAPER : Hull.TITAN;
                check(!fourth.with(other).hasAbility(hull), "Сложение способностей " + hull);
                check(fourth.mastered(hull) && !third.mastered(hull), "Порог мастерства");
                var mixed = new Evolution(List.of(hull, other, hull, other, hull));
                check(mixed.mastered(hull) && !mixed.with(other).mastered(hull), "Смена профиля");
                var player = ship(hull);
                var saved = player.progress().snapshot();
                var restored = new ShipProgress();
                restored.restore(GameMode.NORMAL, saved);
                check(restored.evolution().ability() == hull, "Загрузка " + hull);
            }
            check(Math.abs(step(Hull.INTERCEPTOR) / strafe - 1.25) < 1e-6, "Стрейф");
            check(Math.abs(step(Hull.OVERDRIVE) / boost - 1.15) < 1e-6, "Форсаж");
            var master = new ShipProgress();
            master.restore(GameMode.NORMAL, new ShipProgress.Snapshot(List.of(1,1,1,1,1,1),0,100,false,
                    List.of(Hull.FORTRESS,Hull.TITAN,Hull.FORTRESS,Hull.TITAN,Hull.FORTRESS)));
            master.lightShot();
            check(master.hp()==96, "Защита лёгкого калибра");
            var fortress = ship(Hull.FORTRESS);
            fortress.gainArmor(1);
            fortress.takeDamage();
            check(fortress.progress().hp() == 100, "Броня");
            fortress.takeDamage();
            check(fortress.progress().hp() == 80, "Укрепление корпуса");
            check(fortress.progress().evolution().bossDamage(100) == 100, "Старый корпус");
            check(ship(Hull.DESTROYER).progress().evolution().bossDamage(100) == 115, "Босс");
            var ghost = ship(Hull.PHANTOM);
            ghost.takeDamage(ShipFault.EMP);
            check(ghost.faultTicks() == ShipFault.EMP.duration * 7 / 10, "Время ЭМИ");
            var vanguard = ship(Hull.VANGUARD);
            vanguard.suppress();
            check(!vanguard.suppressed(), "Подавление");
            var titan = ship(Hull.TITAN);
            titan.missiles += 50;
            fortress.missiles += 50;
            check(Math.abs(2 * titan.thrustFactor() - fortress.thrustFactor() - 1) < 1e-8, "Штраф массы");
            var reaper = ship(Hull.REAPER).progress();
            reaper.onKill(false);
            check(reaper.hp() == 103, "Лечение");
            var guardian = ship(Hull.GUARDIAN);
            for (int i = 0; i < 600; i++) guardian.update();
            check(guardian.getArmor() == 1, "Первая пластина");
            for (int i = 0; i < 600; i++) guardian.update();
            check(guardian.getArmor() == 1, "Ускорение последующих пластин");
            var bonus = new PowerUp(1, 100, 100);
            for (int i = 0; i < 10; i++) bonus.attract(170, 100, 1, true);
            bonus.update();
            check(Math.abs(bonus.getX() - 150) < 10, "Скорость магнита");
        } finally {
            if (old == null) System.clearProperty(key);
            else System.setProperty(key, old);
        }
    }

    private static void checkLevelReward() {
        var ship = new ShipProgress();
        ship.earn(ship.xpToEvolution() - 1, 42);
        check(ship.level() == 35 && ship.pending() == 7 && ship.awaitingPart(), "Выбор на уровне 35");
        var restored = new ShipProgress();
        restored.restore(GameMode.NORMAL, ship.snapshot());
        check(restored.awaitingPart() && restored.pending() == 7, "Награды после загрузки");
        restored.earn(1, 42);
        check(restored.ready() && !restored.awaitingPart(), "Приоритет эволюции");
        restored.evolve(restored.evolution().choices(42).get(0), 42);
        check(restored.pending() == 7 && restored.awaitingPart(), "Сохранение очереди после эволюции");
    }

    private static Player ship(Hull hull) {
        var player = new Player();
        var saved = new ShipProgress.Snapshot(List.of(1,1,1,1,1,1), 0, 100, false,
                List.of(Hull.DESTROYER, Hull.DESTROYER, hull));
        player.restoreFromCheckpoint(saved, 0, 0, 0, 3, GameMode.NORMAL, 0, 0);
        return player;
    }

    private static double step(Hull hull) {
        var player = ship(hull);
        player.flight.x = player.flight.y = 150;
        player.setRight(true);
        player.setShifting(hull == Hull.OVERDRIVE);
        player.flight.advance(player);
        return Math.hypot(player.flight.x - 150, player.flight.y - 150);
    }
}
