package com.mrtgames.lwjgl3;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.mrtgames.core.main.GalaxyShooterGame;

/** Создаёт окно LWJGL3 и запускает основной LibGDX-класс игры. */
public final class Lwjgl3Launcher {
    private Lwjgl3Launcher() {
    }

    /** Настраивает размер и частоту кадров окна, затем передаёт управление LibGDX. */
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Galaxy Shooter");
        configuration.setWindowedMode(400, 600);
        configuration.setResizable(false);
        configuration.useVsync(true);
        configuration.setForegroundFPS(60);
        new Lwjgl3Application(new GalaxyShooterGame(), configuration);
    }
}
