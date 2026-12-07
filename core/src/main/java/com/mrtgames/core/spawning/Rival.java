package com.mrtgames.core.spawning;

/** Один соперник на забег одновременно. После четвёртого возвращения он сражается до конца. */
public record Rival(int type, int rank, int level, long shipSeed) {
    public static final int MAX_LEVEL = 4;
    private static final String[] NAMES = {"ASH", "FANG", "NOVA", "VEX", "ONYX", "ECHO", "VOID", "ARK", "WISP", "AEGIS", "MIRROR", "RAGE"};

    public Rival {
        if (type < 1 || type > NAMES.length || rank < 1 || rank > 3 || level < 1 || level > MAX_LEVEL)
            throw new IllegalArgumentException("Некорректные параметры соперника");
    }

    public String name() {
        return NAMES[type - 1] + "-" + rank;
    }
}
