package com.mrtgames.core.entities.player.progression;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Счётчики с начала забега. Урон врагам хранится в сотых долях единицы. */
public final class RunStats {
    public enum Key {
        FIRED, CONNECTED, HITS, GUN, MISSILE, RAM, FIRE, BLAST, ENGINE, REACTOR, REPAIRED, SWAPS, TAKEN, BLOCKED
    }
    private final long[] values = new long[Key.values().length];
    private String cause = "-";

    public long get(Key key) { return values[key.ordinal()]; }
    public void add(Key key, long amount) {
        if (amount > 0) values[key.ordinal()] += Math.min(amount, Long.MAX_VALUE - get(key));
    }
    public double accuracy() {
        return get(Key.FIRED) == 0 ? 0 : 100.0 * Math.min(get(Key.CONNECTED), get(Key.FIRED)) / get(Key.FIRED);
    }
    public void destroyedBy(String role) { cause = role; }
    public String cause() { return cause; }
    public record Snapshot(List<Long> values, String cause) {
        public Snapshot {
            values = List.copyOf(values);
            if (values.size() != Key.values().length || values.stream().anyMatch(v -> v < 0)
                    || !cause.matches("-|[A-Z_]{1,32}")) throw new IllegalArgumentException("Статистика");
        }
        public String encode() {
            return cause + "," + values.stream().map(String::valueOf).collect(Collectors.joining(","));
        }
        public static Snapshot decode(String value) {
            String[] fields = value.split(",", -1);
            return new Snapshot(Arrays.stream(fields).skip(1).map(Long::valueOf).toList(), fields[0]);
        }
    }
    public static final Snapshot EMPTY = new RunStats().snapshot();
    public Snapshot snapshot() { return new Snapshot(Arrays.stream(values).boxed().toList(), cause); }
    public void restore(Snapshot saved) {
        for (int i = 0; i < values.length; i++) values[i] = saved.values.get(i);
        cause = saved.cause;
    }
}
