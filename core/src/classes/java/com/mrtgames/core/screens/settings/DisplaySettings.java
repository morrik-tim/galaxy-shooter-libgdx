package com.mrtgames.core.screens.settings;

/** Доступно до создания окна и инициализации графики. */
public final class DisplaySettings {
    public static final String PROFILE = "GalaxyShooterSettings";

    private DisplaySettings() {}

    public static int windowWidth(int width) { return Math.min(960, width * 4 / 5); }
    public static int windowHeight(int height) { return Math.min(768, height * 4 / 5); }
}
