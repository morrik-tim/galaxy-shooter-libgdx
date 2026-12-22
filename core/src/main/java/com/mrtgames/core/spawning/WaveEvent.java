package com.mrtgames.core.spawning;

/** Начало цикла зависит от забега. Контрольная точка однозначно задаёт событие. */
public enum WaveEvent {
    NONE(""), DEBRIS("WRECKS / LOOT"), ELITE("ELITE WING"), SOLAR("STORM / SLOW FIRE");

    public final String label;
    WaveEvent(String label) { this.label = label; }

    public static WaveEvent at(int wave, long seed) {
        if (wave <= 0 || wave % 6 != 0) return NONE;
        return switch (Math.floorMod(wave / 6L + Long.hashCode(seed), 3)) {
            case 0 -> DEBRIS;
            case 1 -> ELITE;
            default -> SOLAR;
        };
    }
}
