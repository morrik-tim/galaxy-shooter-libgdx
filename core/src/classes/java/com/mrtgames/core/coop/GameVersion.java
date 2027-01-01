package com.mrtgames.core.coop;

/** Совместимый фасад для единого BuildInfo. */
public final class GameVersion {
    public static final String VERSION = BuildInfo.VERSION;
    public static final String COMPATIBILITY_VERSION = Integer.toString(BuildInfo.COMPATIBILITY_VERSION);

    private GameVersion() {
    }

    /** Подпись текущей сборки, независимая от выбранного канала обновлений. */
    public static String displayVersion() {
        return BuildInfo.DISPLAY_VERSION;
    }
}
