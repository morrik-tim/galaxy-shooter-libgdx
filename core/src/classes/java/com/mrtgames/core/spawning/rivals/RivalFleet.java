package com.mrtgames.core.spawning.rivals;

import static com.mrtgames.core.ui.Lang.tr;

import java.util.*;
import java.util.stream.Collectors;

/** Досье одного забега. Живые офицеры идут перед архивом последних восьми побед. */
public record RivalFleet(List<Entry> entries) {
    public static final RivalFleet EMPTY = new RivalFleet(List.of());
    public enum Outcome {
        RAM, GUNFIRE, DESTROYED, FIRE, CRYO, ENERGY, MISSILE;

        public boolean specialized() {
            return this != RAM && this != GUNFIRE && this != DESTROYED;
        }
    }
    public enum Trait {
        STANDARD, EVASIVE, PLATED, INSULATED, HEATED, GROUNDED, INTERCEPT;

        public int directDamage(Outcome attack, int damage) {
            boolean resist = switch (this) {
                case INSULATED -> attack == Outcome.FIRE;
                case HEATED -> attack == Outcome.CRYO;
                case GROUNDED -> attack == Outcome.ENERGY;
                case INTERCEPT -> attack == Outcome.MISSILE;
                default -> false;
            };
            return resist ? damage - damage / 4 : damage;
        }
    }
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
            // Два одинаковых способа атаки за три последних побега. Гибель не меняет досье.
            int end = history.size() - (dead() ? 1 : 0);
            for (int i = end - 1; i >= Math.max(0, end - 3); i--) {
                Outcome attack = history.get(i).outcome();
                for (int j = i - 1; j >= Math.max(0, end - 3); j--) {
                    if (history.get(j).outcome() == attack) return switch (attack) {
                        case RAM -> Trait.EVASIVE;
                        case GUNFIRE -> Trait.PLATED;
                        case FIRE -> Trait.INSULATED;
                        case CRYO -> Trait.HEATED;
                        case ENERGY -> Trait.GROUNDED;
                        case MISSILE -> Trait.INTERCEPT;
                        case DESTROYED -> Trait.STANDARD;
                    };
                }
            }
            return Trait.STANDARD;
        }
        public String counter() {
            return switch (trait()) {
                case PLATED -> tr("rivalfleet.3_plates_use_ap");
                case EVASIVE -> tr("rivalfleet.dodge_use_cryo");
                case INSULATED -> tr("rivalfleet.fire_25_use_cryo");
                case HEATED -> tr("rivalfleet.cryo_25_use_fire");
                case GROUNDED -> tr("rivalfleet.energy_25_use_ap");
                case INTERCEPT -> tr("rivalfleet.msl_25_use_gun");
                default -> tr("rivalfleet.no_adaptation");
            };
        }
        public String weapon() {
            return switch (rival.level()) {
                case 1 -> tr("rivalfleet.ram");
                case 2 -> tr("rivalfleet.dash_lock");
                case 3 -> tr("rivalfleet.heavy_lock");
                default -> tr("rivalfleet.boss_siege_lock");
            };
        }
        public String grade() {
            return switch (rival.level()) {
                case 1 -> tr("rivalfleet.raider"); case 2 -> tr("rivalfleet.captain"); case 3 -> tr("rivalfleet.commander"); default -> tr("rivalfleet.warlord");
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
        next.sort(Comparator.comparing(Entry::dead).thenComparing(e -> e.dead() ? 0 : -e.rival().level()));
        if (next.size() - next.stream().filter(e -> !e.dead()).count() > 8) next.remove(next.size()-1);
        return new RivalFleet(next);
    }
    public boolean specialized() {
        for (Entry entry : entries) for (Meeting m : entry.history())
            if (m.outcome().specialized()) return true;
        return false;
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
