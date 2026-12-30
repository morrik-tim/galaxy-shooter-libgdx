package com.mrtgames.core.verification.profiling;

import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.SimulationFixture;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.RunStats;
import com.mrtgames.core.rendering.VisualQuality;
import com.mrtgames.core.rendering.VisualQuality.Mode;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import java.util.ArrayList;
import java.util.List;

import static com.mrtgames.core.coop.GamePanel.*;

/** Одинаковый бой при четырёх настройках графики. Не требует окна или профиля пользователя. */
public final class CombatQualityCheck {
    private static final long SEED = 2389L;

    private record Frame(int wave, int score, int hp, int armor, int ammo, int missiles, int heat, int energy,
                         double x, double y, int targets, int targetHp, int shots, int enemyShots, int drops) {}

    private static List<Frame> fight(VisualQuality quality, Mode mode, GameMode difficulty, int wave) {
        quality.select(mode.name());
        var sim = SimulationFixture.start(new ProgressSave());
        SimulationFixture.resize(1920,1080);
        for (int i=0; i<GameMode.values().length && getSelectedMode()!=difficulty; i++) toggleSelectedMode();
        if (getSelectedMode()!=difficulty) throw new AssertionError("Не удалось выбрать режим " + difficulty);
        restartRun();
        sim.resumeAtWave(wave, RivalFleet.EMPTY, SEED + wave);
        var ship = player.progress();
        if (wave == 10) ship.equip(Loadout.STOCK.with(Loadout.Slot.NOSE, Loadout.Part.INCENDIARY));
        var frames = new ArrayList<Frame>();
        boolean lowSeen = false;
        for (int tick=0; tick<5400; tick++) {
            // Синтетически медленные кадры меняют детализацию AUTO, но не шаг симуляции.
            GameSettings.sampleFrame(1f/30, true);
            lowSeen |= GameSettings.detail() == VisualQuality.Detail.LOW;
            Enemy target = null;
            double distance = Double.MAX_VALUE;
            for (var enemy : enemies) {
                double d = Math.hypot(enemy.getX()-player.getX(),enemy.getY()-player.getY());
                if (d < distance) {
                    distance = d;
                    target = enemy;
                }
            }
            mouseX = target == null ? fieldWidth()/2 : (int)target.getX();
            mouseY = target == null ? 0 : (int)target.getY();
            player.setFiring(distance < 430);
            player.setUp(target != null && distance > 230);
            player.setRight(distance < 175);
            player.setDown(distance < 100);
            if (target != null && tick%120 == 0) player.launchMissile();
            sim.update();
            int hp = 0;
            for (var enemy : enemies) hp += enemy.remainingHealth();
            frames.add(new Frame(sim.getWaveNumber(),player.getScore(),ship.hp(),player.getArmor(),
                    player.getAmmo(),player.missiles,player.heatPercent(),player.energyPercent(),
                    player.renderX(),player.renderY(),enemies.size(),hp,bullets.size(),sim.fire().size(),powerUps.size()));
            if (player.isDead() || sim.getWaveNumber()>wave) break;
        }
        if (getGameMode()!=difficulty || ship.stats().get(RunStats.Key.HITS)==0
                || (!player.isDead() && sim.getWaveNumber()<=wave))
            throw new AssertionError("Нет завершённого боя с попаданиями " + difficulty + "/" + wave + "/" + mode);
        if (mode == Mode.AUTO ? !lowSeen : !GameSettings.detail().name().equals(mode.name()))
            throw new AssertionError("Не применилась детализация " + mode);
        return frames;
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        if (!GameDataDirectory.resolve("progress.sav").getParent().endsWith("quality-check"))
            throw new IllegalStateException("Нужна изолированная папка quality-check");
        // Используем реальную настройку, не открывая доступ к ней в рабочем API и не записывая Preferences.
        var field = GameSettings.class.getDeclaredField("quality");
        field.setAccessible(true);
        var quality = (VisualQuality)field.get(null);
        for (var difficulty : GameMode.values()) {
            for (int wave : new int[]{1,10}) {
                var reference = fight(quality,Mode.HIGH,difficulty,wave);
                for (var mode : new Mode[]{Mode.LOW,Mode.MEDIUM,Mode.AUTO}) {
                    var actual = fight(quality,mode,difficulty,wave);
                    if (!reference.equals(actual)) {
                        int tick = 0;
                        while (tick < Math.min(reference.size(),actual.size())
                                && reference.get(tick).equals(actual.get(tick))) tick++;
                        throw new AssertionError("Расхождение " + difficulty + "/" + wave + "/" + mode
                                + ", seed=" + (SEED + wave) + ", такт=" + (tick + 1));
                    }
                }
                System.out.printf("Quality parity %s wave=%d seed=%d ticks=%d%n",difficulty,wave,SEED+wave,reference.size());
            }
        }
    }
}
