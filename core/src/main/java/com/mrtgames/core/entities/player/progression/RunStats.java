package com.mrtgames.core.entities.player.progression;

import com.mrtgames.core.entities.player.progression.Loadout.Module;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import java.util.ArrayList;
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
    /** Одна установка может изменить несколько мест. Счётчик SWAPS учитывает её один раз. */
    public record Refit(int wave, int level, Slot slot, Module before, Module after) {
        public Refit {
            if (wave < 1 || level < 1 || before.equals(after)
                    || before.part() != Part.STOCK && before.part().slot != slot
                    || after.part() != Part.STOCK && after.part().slot != slot)
                throw new IllegalArgumentException("История оборудования");
        }

        private static String pack(Module m) {
            return m.part().name() + ":" + (m.worn() ? "W" : "") + (m.broken() ? -m.rank() : m.rank());
        }

        private static Module unpack(String name, String rank) {
            boolean worn = rank.startsWith("W");
            int value = Integer.parseInt(worn ? rank.substring(1) : rank);
            if (worn && value <= 0) throw new IllegalArgumentException("Ранг повреждённой детали");
            var part = Part.valueOf(name);
            if (value < 0 && part == Part.STOCK) throw new IllegalArgumentException("Штатная деталь");
            return new Module(part, Math.abs(value), worn ? 1 : value < 0 ? 0 : 2);
        }

        String encode() {
            return wave + ":" + level + ":" + slot + ":" + pack(before) + ":" + pack(after);
        }

        static Refit decode(String text) {
            String[] f = text.split(":", -1);
            if (f.length != 7) throw new IllegalArgumentException("Запись о замене");
            return new Refit(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Slot.valueOf(f[2]),
                    unpack(f[3], f[4]), unpack(f[5], f[6]));
        }
    }

    private final List<Refit> history = new ArrayList<>();
    public int refits() { return history.size(); }
    public Refit refit(int index) { return history.get(history.size() - 1 - index); }

    void refit(int wave, int level, Loadout before, Loadout after) {
        if (before.equals(after)) return;
        add(Key.SWAPS, 1);
        for (var slot : Slot.values()) {
            if (!before.at(slot).equals(after.at(slot)))
                history.add(new Refit(wave, level, slot, before.at(slot), after.at(slot)));
        }
    }

    public record Snapshot(List<Long> values, String cause, List<Refit> history) {
        public Snapshot {
            values = List.copyOf(values);
            history = List.copyOf(history);
            if (values.size() != Key.values().length || values.stream().anyMatch(v -> v < 0)
                    || !cause.matches("-|[A-Z_]{1,32}")) throw new IllegalArgumentException("Статистика");
        }
        public String encode() {
            return cause + "," + values.stream().map(String::valueOf).collect(Collectors.joining(","));
        }
        public String encodeHistory() {
            return history.stream().map(Refit::encode).collect(Collectors.joining(","));
        }
        public static Snapshot decode(String value, String journal) {
            String[] fields = value.split(",", -1);
            return new Snapshot(Arrays.stream(fields).skip(1).map(Long::valueOf).toList(), fields[0],
                    journal == null ? List.of() : Arrays.stream(journal.split(",", -1)).map(Refit::decode).toList());
        }
    }
    public static final Snapshot EMPTY = new RunStats().snapshot();
    public Snapshot snapshot() { return new Snapshot(Arrays.stream(values).boxed().toList(), cause, history); }
    public void restore(Snapshot saved) {
        for (int i = 0; i < values.length; i++) values[i] = saved.values.get(i);
        cause = saved.cause;
        history.clear();
        history.addAll(saved.history);
    }
}
