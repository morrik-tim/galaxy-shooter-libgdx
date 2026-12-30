package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.util.ArrayList;
import java.util.List;

import static com.mrtgames.core.coop.GamePanel.*;

/** Восстанавливаем одну волну с разным качеством и разной частотой отрисовки. */
public final class ReplayCheck {
    private ReplayCheck() {}

    private record Drop(int type, double x, double y) {}
    private record Result(List<Drop> drops, List<Integer> points, int kills, int score) {}

    public static void run(GalaxyShooterGame game) {
        var prefs = Gdx.app.getPreferences("GalaxyShooterSettings");
        String original = prefs.getString("graphicsQuality", "HIGH");
        try {
            restartRun();
            var sim = activeSimulation();
            sim.resumeAtWave(21, RivalFleet.EMPTY, 897654L);
            sim.update();
            var expected = replay(game, 0);
            for (var mode : com.mrtgames.core.rendering.VisualQuality.Mode.values()) {
                prefs.putString("graphicsQuality", mode.name());
                GameSettings.load();
                if (!expected.equals(replay(game, mode.ordinal()+1)))
                    throw new AssertionError("Состояние боя изменилось при " + mode);
            }
            System.out.println("Replay checks passed: " + expected.kills + " kills, " + expected.drops.size() + " pickup observations");
        } finally {
            prefs.putString("graphicsQuality", original);
            GameSettings.load();
            restartRun();
        }
    }

    private static Result replay(GalaxyShooterGame game, int drawInterval) {
        if (!continueSavedRun()) throw new AssertionError("Нет точки повтора");
        var sim = activeSimulation();
        sim.update();
        var points = new ArrayList<Integer>();
        var drops = new ArrayList<Drop>();
        for (int tick=0; tick<24; tick++) {
            // До появления основного флота моделируем одинаковые уничтожения на каждом шаге.
            for (int i=0; i<4; i++) {
                var target = new Enemy(ShipSpec.drone(4L*tick+i),21);
                target.hit(100000);
                enemies.add(target);
            }
            powerUps.add(new PowerUp(5, player.getX(), player.getY()));
            int before = player.getScore();
            sim.update();
            points.add(player.getScore()-before);
            if (drawInterval>0 && tick%drawInterval==0) game.renderFrame(new GalaxyShooterGame.FrameStats(), -1);
            for (var p : powerUps) drops.add(new Drop(p.getType(),p.getX(),p.getY()));
        }
        if (drops.isEmpty() || player.progress().kills()!=96) throw new AssertionError("Пустой повтор");
        return new Result(drops, points, player.progress().kills(), player.getScore());
    }
}
