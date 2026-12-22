package com.mrtgames.core.spawning.rivals;

import java.util.*;
import java.util.stream.Collectors;

/** Досье одного забега. Живые офицеры идут перед архивом последних восьми побед. */
public record RivalFleet(List<Entry> entries) {
    public static final RivalFleet EMPTY = new RivalFleet(List.of());
    public enum Outcome { RAM, GUNFIRE, DESTROYED }
    public enum Trait { STANDARD, EVASIVE, PLATED }
    public record Meeting(int wave, Outcome outcome, boolean scar) {
        public Meeting {
            if (wave < 1) throw new IllegalArgumentException("Некорректная волна встречи");
        }
    }
    public record Entry(Rival rival, List<Meeting> history) {
        public Entry {
            history = List.copyOf(history);
            if (history.size() > Rival.MAX_LEVEL + 1) throw new IllegalArgumentException("История переполнена");
        }
        public boolean dead() {
            return !history.isEmpty() && history.get(history.size()-1).outcome() == Outcome.DESTROYED;
        }
        public Trait trait() {
            if (history.size() < 2) return Trait.STANDARD;
            long shots = history.stream().filter(m -> m.outcome() == Outcome.GUNFIRE).count();
            if (shots >= 2) return Trait.PLATED;
            return history.stream().filter(m -> m.outcome() == Outcome.RAM).count() >= 2 ? Trait.EVASIVE : Trait.STANDARD;
        }
        public String counter() {
            return switch (trait()) {
                case PLATED -> "PLATED / USE AP";
                case EVASIVE -> "EVASIVE / USE CRYO";
                default -> rival.title().label;
            };
        }
        public String grade() {
            return switch (rival.level()) {
                case 1 -> "RAIDER"; case 2 -> "CAPTAIN"; case 3 -> "COMMANDER"; default -> "WARLORD";
            };
        }
    }
    public RivalFleet {
        entries = List.copyOf(entries);
        long alive = entries.stream().filter(e -> !e.dead()).count();
        if (alive > 3 || entries.size()-alive > 8 ||
                entries.stream().map(e -> e.rival().shipSeed()).distinct().count() != entries.size())
            throw new IllegalArgumentException("Некорректный состав соперников");
    }
    public static RivalFleet legacy(Rival rival) {
        return rival == null ? EMPTY : new RivalFleet(List.of(new Entry(rival, List.of())));
    }
    public List<Entry> active() { return entries.isEmpty() ? List.of() : entries.stream().filter(e -> !e.dead()).toList(); }
    public Entry find(long seed) {
        for (var entry : entries) if (entry.rival().shipSeed() == seed) return entry;
        return null;
    }
    public Rival leader() {
        return entries.isEmpty() || entries.get(0).dead() ? null : entries.get(0).rival();
    }
    public RivalFleet record(Rival rival, Meeting event) {
        var previous = find(rival.shipSeed());
        if (previous != null && previous.dead()) return this;
        var history = previous == null ? new ArrayList<Meeting>() : new ArrayList<>(previous.history());
        history.add(event);
        var next = new ArrayList<>(entries);
        next.remove(previous);
        next.add(0, new Entry(rival, history));
        next.sort(Comparator.comparing(Entry::dead).thenComparing(e -> -e.rival().level()));
        if (next.size() - next.stream().filter(e -> !e.dead()).count() > 8) next.remove(next.size()-1);
        return new RivalFleet(next);
    }
    public String encode() {
        return entries.stream().map(e -> {
            var r = e.rival();
            String events = e.history().stream().map(m -> m.wave()+":"+m.outcome()+":"+(m.scar()?1:0))
                    .collect(Collectors.joining(","));
            return r.type()+"/"+r.rank()+"/"+r.level()+"/"+r.shipSeed()+"/"+r.title()+"/"+events;
        }).collect(Collectors.joining(";"));
    }
    public static RivalFleet decode(String data) {
        var result = new ArrayList<Entry>();
        if (data.isEmpty()) return EMPTY;
        for (String line : data.split(";", -1)) {
            var f = line.split("/", -1);
            if (f.length != 6) throw new IllegalArgumentException();
            var r = new Rival(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]),
                    Long.parseLong(f[3]), Rival.Title.valueOf(f[4]));
            var history = new ArrayList<Meeting>();
            if (!f[5].isEmpty()) for (String event : f[5].split(",", -1)) {
                var m = event.split(":", -1);
                if (m.length != 3 || !(m[2].equals("0") || m[2].equals("1"))) throw new IllegalArgumentException();
                history.add(new Meeting(Integer.parseInt(m[0]), Outcome.valueOf(m[1]), m[2].equals("1")));
            }
            result.add(new Entry(r, history));
        }
        return new RivalFleet(result);
    }
}
