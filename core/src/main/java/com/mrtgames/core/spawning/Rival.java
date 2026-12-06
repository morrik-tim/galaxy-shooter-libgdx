package com.mrtgames.core.spawning;

/** Один соперник на забег одновременно. После третьего возвращения он сражается до конца. */
public record Rival(int type, int rank, int level) {
    public static final int MAX_LEVEL = 3;
    private static final String[] NAMES = {"ASH", "FANG", "NOVA", "VEX", "ONYX", "ECHO", "VOID"};

    public Rival {
        if (type < 1 || type > NAMES.length || rank < 1 || rank > 3 || level < 1 || level > MAX_LEVEL)
            throw new IllegalArgumentException("Некорректные параметры соперника");
    }

    public String name() {
        return NAMES[type - 1] + "-" + rank;
    }
}
