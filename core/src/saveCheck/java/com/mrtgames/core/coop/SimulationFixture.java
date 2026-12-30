package com.mrtgames.core.coop;

import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.simulation.GameSimulation;

/** Доступ к внутренней инициализации арены только для стендов saveCheck. */
public final class SimulationFixture {
    private SimulationFixture() {}

    public static GameSimulation start(ProgressSave profile) {
        return new GamePanel().initializeRun(profile);
    }

    public static void resize(int width, int height) {
        GamePanel.resizeArena(width,height);
    }
}
