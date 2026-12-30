package com.mrtgames.core.simulation;

/** Время общей арены. Идёт только во время шагов боя, без поправок при выходе из меню. */
public final class CombatClock {
    public static final int TICKS_PER_SECOND = 60;
    // Ноль зарезервирован для выключенных таймеров. Не сбрасываем часы между забегами.
    private static long ticks = 1;

    private CombatClock() {}

    static void advance() {
        ticks++;
    }

    public static long nanos() {
        // Делим целые секунды и остаток отдельно, чтобы не копить ошибку округления.
        return ticks / TICKS_PER_SECOND * 1_000_000_000L
                + ticks % TICKS_PER_SECOND * 1_000_000_000L / TICKS_PER_SECOND;
    }
}
