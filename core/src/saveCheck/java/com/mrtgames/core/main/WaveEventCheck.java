package com.mrtgames.core.main;

import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.WaveEvent;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import static com.mrtgames.core.main.GamePanel.*;

/** Событие на сотой волне вместе с флагманом, персональным боссом и его охраной. */
final class WaveEventCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void run(GameSimulation sim, ProgressSave profile) {
        var stock = new ShipProgress();
        stock.damage();
        check(stock.repairFromScrap() == 3, "Обломки должны чинить и стартовый корабль");
        for (var event : new WaveEvent[]{WaveEvent.DEBRIS, WaveEvent.SOLAR, WaveEvent.ELITE}) {
            long seed = 0;
            while (seed < 1000 && WaveEvent.at(100, seed) != event) seed++;
            check(seed < 1000, "Событие недоступно на волне с флагманом");
            restartRun();
            var fleet = RivalFleet.legacy(new Rival(2, 1, 4, 42));
            sim.resumeAtWave(100, fleet, seed);
            sim.update();
            check(sim.event() == event && enemies.isEmpty(), "Нет предупреждения о событии");
            check(continueSavedRun(), "Не удалось восстановить волну");
            sim.update();
            check(sim.event() == event && sim.fleet().equals(fleet), "Событие или соперник потеряны");
            for (int i = 0; i < 180; i++) sim.update();
            check(enemies.stream().anyMatch(e -> e.spec().boss() == ShipSpec.Boss.FLAGSHIP)
                    && enemies.stream().anyMatch(e -> e.rivalLevel() == 4), "Потерян босс");
            switch (event) {
                case DEBRIS -> check(powerUps.size() == 5 && powerUps.stream()
                        .filter(p -> p.getType() == PowerUp.TYPE_SCRAP).count() == 2, "Состав поля обломков");
                case ELITE -> check(enemies.stream().filter(e -> e.spec().boss() == ShipSpec.Boss.NONE &&
                        e.spec().rarity() == ShipSpec.Rarity.ELITE).count() >= 2, "Элитное звено");
                case SOLAR -> {
                    // Один корабль вдали от игрока исключает помехи от подавителей.
                    enemies.clear();
                    enemies.add(new Enemy(ShipSpec.drone(2), 100));
                    for (int tick = 1; tick <= 240; tick++) {
                        check(sim.stormWarning() == (tick >= 120 && tick < 180), "Предупреждение бури");
                        check(player.suppressed() == (tick >= 180 && tick < 240), "Импульс бури");
                        if (tick < 240) sim.update();
                    }
                }
                default -> throw new AssertionError(event);
            }
            int score = player.getScore(), ammo = player.getAmmo();
            enemies.clear();
            sim.update();
            check(player.getScore() == score + event.score && profile.checkpoint().waveNumber() == 101,
                    "Награда и новая контрольная точка");
            check(player.getAmmo() == ammo + (isHardcoreRun() ? WaveEvent.AMMO_REWARD : 0), "Патроны за событие");
            check(continueSavedRun(), "Возврат после победы");
            sim.update();
            check(player.getScore() == score + event.score, "Повторная выдача награды");
        }
    }
}
