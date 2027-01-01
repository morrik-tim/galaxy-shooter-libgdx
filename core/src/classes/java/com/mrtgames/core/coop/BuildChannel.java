package com.mrtgames.core.coop;

/** Канал запущенного пакета; выбор обновлений и JVM-флаги его не меняют. */
public final class BuildChannel {
    private static final boolean PRE_RELEASE = "experimental".equals(BuildInfo.CHANNEL);

    private BuildChannel() {}

    public static boolean isPreRelease() { return PRE_RELEASE; }

    public static String label() { return PRE_RELEASE ? "Pre-release" : "Release"; }

}
