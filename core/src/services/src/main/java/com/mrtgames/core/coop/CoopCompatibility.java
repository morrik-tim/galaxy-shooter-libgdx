package com.mrtgames.core.coop;

/** Единая точка проверки входящего протокола кооператива. */
final class CoopCompatibility {
    static final int VERSION = BuildInfo.COMPATIBILITY_VERSION;

    private CoopCompatibility() { }

    static boolean acceptsSnapshot(int protocol, GameMode mode) {
        return mode != null && VERSION > 0 && protocol == CoopBattle.VERSION + mode.ordinal();
    }
}
