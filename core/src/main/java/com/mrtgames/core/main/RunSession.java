package com.mrtgames.core.main;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.simulation.GameSimulation;

/** Связывает профиль и симуляцию. Выбор в меню не меняет режим сохранённого забега. */
final class RunSession {
    final ProgressSave profile;
    final GameSimulation simulation;
    private GameMode selected = GameMode.NORMAL;
    private GameMode current = GameMode.NORMAL;

    RunSession(ProgressSave profile, GameSimulation simulation) {
        this.profile = profile;
        this.simulation = simulation;
    }

    GameMode selectedMode() { return selected; }
    GameMode mode() { return current; }
    void nextMode() { selected = selected.next(); }

    void restart(Player player) {
        profile.clear(player.getScore());
        current = selected;
        player.resetForNewRun(current);
        simulation.reset();
    }

    /** Возвращаем и корабль, и флот с тем же ключом генерации волны. */
    void resume(Player player) {
        var checkpoint = profile.checkpoint();
        current = checkpoint.gameMode();
        selected = current;
        player.restoreFromCheckpoint(checkpoint.ship(), checkpoint.score(), checkpoint.powerLevel(),
                checkpoint.power(), checkpoint.speed(), current, checkpoint.ammo(), checkpoint.armor());
        player.missiles = checkpoint.missiles();
        player.progress().beginWave(checkpoint.waveNumber());
        simulation.resumeAtWave(checkpoint.waveNumber(), checkpoint.fleet(), checkpoint.runSeed());
    }

    /** Сохраняем состояние в начале волны. Незавершённый бой не записывается. */
    void save(Player player) {
        int wave = simulation.getWaveNumber();
        if (wave < 1 || player.isDead()) {
            profile.clear(player.getScore());
            return;
        }
        profile.save(new ProgressSave.Checkpoint(wave, player.getScore(), player.getLives(),
                player.getPowerLevel(), player.getPower(), player.getSpeed(), current,
                player.getAmmo(), player.getArmor(), true, simulation.runSeed(),
                player.progress().snapshot(), simulation.fleet(), player.missiles));
    }
}
