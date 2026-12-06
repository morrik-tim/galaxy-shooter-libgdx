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
        if (!GitHubUpdateChecker.checkAndUpdate(com.mrtgames.core.main.GameVersion.VERSION)) return;

        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Galaxy Shooter");
        String icons = "com/mrtGames/res/img/logo";
        configuration.setWindowIcon(com.badlogic.gdx.Files.FileType.Classpath,
                icons + "-16.png", icons + "-32.png", icons + "-48.png", icons + ".png");
        configuration.setFullscreenMode(Lwjgl3ApplicationConfiguration.getDisplayMode());
        configuration.setResizable(true);
        configuration.useVsync(true);
        configuration.setForegroundFPS(60);
        new Lwjgl3Application(new GalaxyShooterGame(), configuration);
    }
}
