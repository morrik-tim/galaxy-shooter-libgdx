package com.mrtgames.core.entities.player.progression;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;

/** Неизменяемая сборка. Масса и множители заданы относительно штатных деталей. */
public final class Loadout {
    public enum Slot { NOSE, COCKPIT, LEFT_WING, HULL, RIGHT_WING, LEFT_SIDE, RIGHT_SIDE, STERN }
    public enum Rarity { COMMON, UNCOMMON }
    public enum SetName { NONE, DEADEYE, VELOCITY, INFERNO, PLASMA, CRYO, DEMOLITION }

    public enum Part {
        STOCK(null, "STANDARD", Rarity.COMMON, SetName.NONE, 0, 0, 0),
        CANNON(Slot.NOSE, "HEAVY CANNON", Rarity.UNCOMMON, SetName.DEADEYE, 20, 15, 0),
        AP(Slot.NOSE, "ARMOR PIERCING", Rarity.UNCOMMON, SetName.DEADEYE, 8, -5, 0),
        INCENDIARY(Slot.NOSE, "INCENDIARY", Rarity.UNCOMMON, SetName.INFERNO, 6, -15, 0),
        ENERGY(Slot.NOSE, "ENERGY", Rarity.UNCOMMON, SetName.PLASMA, 5, -10, 0),
        CRYO(Slot.NOSE, "CRYO", Rarity.UNCOMMON, SetName.CRYO, 8, -10, 0),
        EXPLOSIVE(Slot.NOSE, "EXPLOSIVE", Rarity.UNCOMMON, SetName.DEMOLITION, 14, -20, 0),
        TURBINE(Slot.STERN, "BOOSTER", Rarity.UNCOMMON, SetName.VELOCITY, 10, 0, 15);

        public final Slot slot;
        public final String label;
        public final Rarity rarity;
        public final SetName set;
        private final int kg, damage, thrust;

        Part(Slot slot, String label, Rarity rarity, SetName set, int kg, int damage, int thrust) {
            this.slot = slot;
            this.label = label;
            this.rarity = rarity;
            this.set = set;
            this.kg = kg;
            this.damage = damage;
            this.thrust = thrust;
        }
    }

    public record Module(Part part, int rank) {
        public Module {
            Objects.requireNonNull(part);
            if (rank != 1) throw new IllegalArgumentException("Для прототипа доступен только первый ранг");
        }
    }

    private static final Module STANDARD = new Module(Part.STOCK, 1);
    public static final Loadout STOCK = new Loadout(Map.of());
    private final Map<Slot, Module> parts;
    private final int mass;
    private final double damage, thrust;

    private Loadout(Map<Slot, Module> parts) {
        this.parts = Map.copyOf(parts);
        int kg = 0, power = 0, drive = 0;
        for (Module module : parts.values()) {
            kg += module.part.kg;
            power += module.part.damage;
            drive += module.part.thrust;
        }
        mass = kg;
        damage = 1 + power / 100.0;
        thrust = 1 + drive / 100.0;
    }

    public Module at(Slot slot) { return parts.getOrDefault(Objects.requireNonNull(slot), STANDARD); }
    public int massKg() { return mass; }
    public double damageFactor() { return damage; }
    public double thrustFactor() { return thrust; }

    public Loadout with(Slot slot, Part part) {
        if (at(slot).part == part) return this;
        var copy = new EnumMap<Slot, Module>(Slot.class);
        copy.putAll(parts);
        if (part == Part.STOCK) copy.remove(slot);
        else {
            if (part.slot != slot) throw new IllegalArgumentException("Несовместимая деталь");
            copy.put(slot, new Module(part, 1));
        }
        return copy.isEmpty() ? STOCK : new Loadout(copy);
    }

    /** Пишем только заменённые детали со стабильными именами, независимо от порядка enum. */
    public String encode() {
        var result = new StringJoiner(",");
        for (Slot slot : Slot.values()) {
            Module module = parts.get(slot);
            if (module != null) result.add(slot.name() + ":" + module.part.name() + ":" + module.rank);
        }
        return result.toString();
    }

    public static Loadout decode(String value) {
        Loadout result = STOCK;
        for (String token : value.split(",", -1)) {
            String[] fields = token.split(":", -1);
            if (fields.length != 3 || !fields[2].equals("1")) throw new IllegalArgumentException("Формат модуля");
            Slot slot = Slot.valueOf(fields[0]);
            Part part = Part.valueOf(fields[1]);
            if (part == Part.STOCK || result.parts.containsKey(slot)) throw new IllegalArgumentException("Слот");
            result = result.with(slot, part);
        }
        return result;
    }

    @Override public boolean equals(Object obj) { return obj instanceof Loadout other && parts.equals(other.parts); }
    @Override public int hashCode() { return parts.hashCode(); }
}
