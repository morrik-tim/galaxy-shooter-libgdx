package com.mrtgames.core.entities.player.progression;

import static com.mrtgames.core.ui.Lang.tr;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;

/** Неизменяемая сборка. Масса и множители заданы относительно штатных деталей. */
public final class Loadout {
    public enum Slot { NOSE, COCKPIT, LEFT_WING, HULL, RIGHT_WING, LEFT_SIDE, RIGHT_SIDE, STERN }
    public enum Rarity { COMMON, UNCOMMON, RARE, EPIC, LEGENDARY }
    public enum SetName { NONE, BASTION, ARSENAL, DEADEYE, INFERNO, PLASMA, RICOCHET, REAPER, VELOCITY, CRYO, DEMOLITION }

    public enum Part {
        STOCK(null, "STANDARD", Rarity.COMMON, SetName.NONE, 0, 0, 0),
        CANNON(Slot.NOSE, "HEAVY CANNON", Rarity.UNCOMMON, SetName.DEADEYE, 20, 15, 0),
        AP(Slot.NOSE, "ARMOR PIERCING", Rarity.UNCOMMON, SetName.DEADEYE, 8, -5, 0),
        INCENDIARY(Slot.NOSE, "INCENDIARY", Rarity.UNCOMMON, SetName.INFERNO, 6, -15, 0),
        ENERGY(Slot.NOSE, "ENERGY", Rarity.UNCOMMON, SetName.ARSENAL, 5, -10, 0),
        CRYO(Slot.NOSE, "CRYO", Rarity.UNCOMMON, SetName.BASTION, 8, -10, 0),
        EXPLOSIVE(Slot.NOSE, "EXPLOSIVE", Rarity.UNCOMMON, SetName.ARSENAL, 14, -20, 0),
        INFERNO_COCKPIT(Slot.COCKPIT, "THERMAL VISION", Rarity.COMMON, SetName.INFERNO, 2, 2, 0),
        INFERNO_HULL(Slot.HULL, "THERMAL CORE", Rarity.UNCOMMON, SetName.INFERNO, 2, 3, 0),
        INFERNO_LEFT_WING(Slot.LEFT_WING, "THERMAL L FIN", Rarity.RARE, SetName.INFERNO, 2, 0, 5),
        INFERNO_RIGHT_WING(Slot.RIGHT_WING, "THERMAL R FIN", Rarity.EPIC, SetName.INFERNO, 2, 0, 6),
        INFERNO_LEFT_SIDE(Slot.LEFT_SIDE, "THERMAL L POD", Rarity.LEGENDARY, SetName.INFERNO, 2, 6, 0),
        INFERNO_RIGHT_SIDE(Slot.RIGHT_SIDE, "THERMAL R POD", Rarity.COMMON, SetName.INFERNO, 2, 2, 0),
        INFERNO_STERN(Slot.STERN, "THERMAL DRIVE", Rarity.UNCOMMON, SetName.INFERNO, 2, 0, 4),
        BASTION_COCKPIT(Slot.COCKPIT, "GUARD VISION", Rarity.UNCOMMON, SetName.BASTION, 3, 3, 0),
        BASTION_HULL(Slot.HULL, "GUARD CORE", Rarity.RARE, SetName.BASTION, 3, 4, 0),
        BASTION_LEFT_WING(Slot.LEFT_WING, "GUARD L FIN", Rarity.EPIC, SetName.BASTION, 3, 0, 6),
        BASTION_RIGHT_WING(Slot.RIGHT_WING, "GUARD R FIN", Rarity.LEGENDARY, SetName.BASTION, 3, 0, 7),
        BASTION_LEFT_SIDE(Slot.LEFT_SIDE, "GUARD L POD", Rarity.COMMON, SetName.BASTION, 3, 2, 0),
        BASTION_RIGHT_SIDE(Slot.RIGHT_SIDE, "GUARD R POD", Rarity.UNCOMMON, SetName.BASTION, 3, 3, 0),
        BASTION_STERN(Slot.STERN, "GUARD DRIVE", Rarity.RARE, SetName.BASTION, 3, 0, 5),
        DEADEYE_COCKPIT(Slot.COCKPIT, "PRECISION VISION", Rarity.RARE, SetName.DEADEYE, 4, 4, 0),
        DEADEYE_HULL(Slot.HULL, "PRECISION CORE", Rarity.EPIC, SetName.DEADEYE, 4, 5, 0),
        DEADEYE_LEFT_WING(Slot.LEFT_WING, "PRECISION L FIN", Rarity.LEGENDARY, SetName.DEADEYE, 4, 0, 7),
        DEADEYE_RIGHT_WING(Slot.RIGHT_WING, "PRECISION R FIN", Rarity.COMMON, SetName.DEADEYE, 4, 0, 3),
        DEADEYE_LEFT_SIDE(Slot.LEFT_SIDE, "PRECISION L POD", Rarity.UNCOMMON, SetName.DEADEYE, 4, 3, 0),
        DEADEYE_RIGHT_SIDE(Slot.RIGHT_SIDE, "PRECISION R POD", Rarity.RARE, SetName.DEADEYE, 4, 4, 0),
        DEADEYE_STERN(Slot.STERN, "PRECISION DRIVE", Rarity.EPIC, SetName.DEADEYE, 4, 0, 6),
        ARSENAL_COCKPIT(Slot.COCKPIT, "ORDNANCE VISION", Rarity.EPIC, SetName.ARSENAL, 5, 5, 0),
        ARSENAL_HULL(Slot.HULL, "ORDNANCE CORE", Rarity.LEGENDARY, SetName.ARSENAL, 5, 6, 0),
        ARSENAL_LEFT_WING(Slot.LEFT_WING, "ORDNANCE L FIN", Rarity.COMMON, SetName.ARSENAL, 5, 0, 3),
        ARSENAL_RIGHT_WING(Slot.RIGHT_WING, "ORDNANCE R FIN", Rarity.UNCOMMON, SetName.ARSENAL, 5, 0, 4),
        ARSENAL_LEFT_SIDE(Slot.LEFT_SIDE, "ORDNANCE L POD", Rarity.RARE, SetName.ARSENAL, 5, 4, 0),
        ARSENAL_RIGHT_SIDE(Slot.RIGHT_SIDE, "ORDNANCE R POD", Rarity.EPIC, SetName.ARSENAL, 5, 5, 0),
        ARSENAL_STERN(Slot.STERN, "ORDNANCE DRIVE", Rarity.LEGENDARY, SetName.ARSENAL, 5, 0, 7),
        PLASMA_COCKPIT(Slot.COCKPIT, "PLASMA SIGHT", Rarity.COMMON, SetName.PLASMA, 4, 3, 0),
        PLASMA_HULL(Slot.HULL, "PLASMA CORE", Rarity.UNCOMMON, SetName.PLASMA, 4, 3, 0),
        PLASMA_LEFT_WING(Slot.LEFT_WING, "PLASMA L FIN", Rarity.RARE, SetName.PLASMA, 4, 0, 4),
        PLASMA_RIGHT_WING(Slot.RIGHT_WING, "PLASMA R FIN", Rarity.EPIC, SetName.PLASMA, 4, 0, 4),
        PLASMA_LEFT_SIDE(Slot.LEFT_SIDE, "PLASMA L POD", Rarity.LEGENDARY, SetName.PLASMA, 4, 3, 0),
        PLASMA_RIGHT_SIDE(Slot.RIGHT_SIDE, "PLASMA R POD", Rarity.COMMON, SetName.PLASMA, 4, 3, 0),
        PLASMA_STERN(Slot.STERN, "PLASMA DRIVE", Rarity.UNCOMMON, SetName.PLASMA, 4, 0, 4),
        RICOCHET_COCKPIT(Slot.COCKPIT, "BANK SIGHT", Rarity.UNCOMMON, SetName.RICOCHET, 3, 2, 0),
        RICOCHET_HULL(Slot.HULL, "BANK CORE", Rarity.RARE, SetName.RICOCHET, 3, 2, 0),
        RICOCHET_LEFT_WING(Slot.LEFT_WING, "BANK L FIN", Rarity.EPIC, SetName.RICOCHET, 3, 0, 5),
        RICOCHET_RIGHT_WING(Slot.RIGHT_WING, "BANK R FIN", Rarity.LEGENDARY, SetName.RICOCHET, 3, 0, 5),
        RICOCHET_LEFT_SIDE(Slot.LEFT_SIDE, "BANK L POD", Rarity.COMMON, SetName.RICOCHET, 3, 2, 0),
        RICOCHET_RIGHT_SIDE(Slot.RIGHT_SIDE, "BANK R POD", Rarity.UNCOMMON, SetName.RICOCHET, 3, 2, 0),
        RICOCHET_STERN(Slot.STERN, "BANK DRIVE", Rarity.RARE, SetName.RICOCHET, 3, 0, 5),
        REAPER_COCKPIT(Slot.COCKPIT, "REAPER SIGHT", Rarity.RARE, SetName.REAPER, 4, 2, 0),
        REAPER_HULL(Slot.HULL, "REAPER CORE", Rarity.EPIC, SetName.REAPER, 4, 2, 0),
        REAPER_LEFT_WING(Slot.LEFT_WING, "REAPER L FIN", Rarity.LEGENDARY, SetName.REAPER, 4, 0, 4),
        REAPER_RIGHT_WING(Slot.RIGHT_WING, "REAPER R FIN", Rarity.COMMON, SetName.REAPER, 4, 0, 4),
        REAPER_LEFT_SIDE(Slot.LEFT_SIDE, "REAPER L POD", Rarity.UNCOMMON, SetName.REAPER, 4, 2, 0),
        REAPER_RIGHT_SIDE(Slot.RIGHT_SIDE, "REAPER R POD", Rarity.RARE, SetName.REAPER, 4, 2, 0),
        REAPER_STERN(Slot.STERN, "REAPER DRIVE", Rarity.EPIC, SetName.REAPER, 4, 0, 4),
        VELOCITY_COCKPIT(Slot.COCKPIT, "SWIFT SIGHT", Rarity.EPIC, SetName.VELOCITY, 2, 1, 0),
        VELOCITY_HULL(Slot.HULL, "SWIFT CORE", Rarity.LEGENDARY, SetName.VELOCITY, 2, 1, 0),
        VELOCITY_LEFT_WING(Slot.LEFT_WING, "SWIFT L FIN", Rarity.COMMON, SetName.VELOCITY, 2, 0, 6),
        VELOCITY_RIGHT_WING(Slot.RIGHT_WING, "SWIFT R FIN", Rarity.UNCOMMON, SetName.VELOCITY, 2, 0, 6),
        VELOCITY_LEFT_SIDE(Slot.LEFT_SIDE, "SWIFT L POD", Rarity.RARE, SetName.VELOCITY, 2, 1, 0),
        VELOCITY_RIGHT_SIDE(Slot.RIGHT_SIDE, "SWIFT R POD", Rarity.EPIC, SetName.VELOCITY, 2, 1, 0),
        VELOCITY_STERN(Slot.STERN, "SWIFT DRIVE", Rarity.LEGENDARY, SetName.VELOCITY, 2, 0, 6),
        CRYO_COCKPIT(Slot.COCKPIT, "FROST SIGHT", Rarity.LEGENDARY, SetName.CRYO, 3, 2, 0),
        CRYO_HULL(Slot.HULL, "FROST CORE", Rarity.COMMON, SetName.CRYO, 3, 2, 0),
        CRYO_LEFT_WING(Slot.LEFT_WING, "FROST L FIN", Rarity.UNCOMMON, SetName.CRYO, 3, 0, 5),
        CRYO_RIGHT_WING(Slot.RIGHT_WING, "FROST R FIN", Rarity.RARE, SetName.CRYO, 3, 0, 5),
        CRYO_LEFT_SIDE(Slot.LEFT_SIDE, "FROST L POD", Rarity.EPIC, SetName.CRYO, 3, 2, 0),
        CRYO_RIGHT_SIDE(Slot.RIGHT_SIDE, "FROST R POD", Rarity.LEGENDARY, SetName.CRYO, 3, 2, 0),
        CRYO_STERN(Slot.STERN, "FROST DRIVE", Rarity.COMMON, SetName.CRYO, 3, 0, 5),
        DEMOLITION_COCKPIT(Slot.COCKPIT, "BLAST SIGHT", Rarity.COMMON, SetName.DEMOLITION, 6, 4, 0),
        DEMOLITION_HULL(Slot.HULL, "BLAST CORE", Rarity.UNCOMMON, SetName.DEMOLITION, 6, 4, 0),
        DEMOLITION_LEFT_WING(Slot.LEFT_WING, "BLAST L FIN", Rarity.RARE, SetName.DEMOLITION, 6, 0, 3),
        DEMOLITION_RIGHT_WING(Slot.RIGHT_WING, "BLAST R FIN", Rarity.EPIC, SetName.DEMOLITION, 6, 0, 3),
        DEMOLITION_LEFT_SIDE(Slot.LEFT_SIDE, "BLAST L POD", Rarity.LEGENDARY, SetName.DEMOLITION, 6, 4, 0),
        DEMOLITION_RIGHT_SIDE(Slot.RIGHT_SIDE, "BLAST R POD", Rarity.COMMON, SetName.DEMOLITION, 6, 4, 0),
        DEMOLITION_STERN(Slot.STERN, "BLAST DRIVE", Rarity.UNCOMMON, SetName.DEMOLITION, 6, 0, 3),
        TURBINE(Slot.STERN, "BOOSTER", Rarity.UNCOMMON, SetName.ARSENAL, 10, 0, 15),
        IMPULSE(Slot.NOSE, "IMPULSE", Rarity.UNCOMMON, SetName.VELOCITY, 6, -10, 0),
        CORROSIVE(Slot.NOSE, "CORROSIVE", Rarity.RARE, SetName.DEADEYE, 9, -10, 0),
        RAIDER_DRIVE(Slot.STERN, "RAIDER DRIVE", Rarity.LEGENDARY, SetName.VELOCITY, 12, 0, 18),
        SIEGE_CORE(Slot.HULL, "SIEGE CORE", Rarity.LEGENDARY, SetName.BASTION, 20, 12, 0),
        COMMAND_LINK(Slot.COCKPIT, "COMMAND LINK", Rarity.LEGENDARY, SetName.ARSENAL, 8, 8, 5);

        public boolean trophy() {
            return this == RAIDER_DRIVE || this == SIEGE_CORE || this == COMMAND_LINK;
        }

        public final Slot slot;
        public final String label;
        public final Rarity rarity;
        public final SetName set;
        private final int kg, damage, thrust;
        public boolean improvesThrust() { return thrust > 0; }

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

    public static final int MAX_RANK = 3;
    public record Module(Part part, int rank, int integrity) {
        public boolean broken() { return integrity == 0; }
        public boolean worn() { return integrity == 1; }
        public String status() { return broken() ? " " + tr("disabled") : worn() ? " 1/2" : ""; }
        // Повреждение ослабляет только положительный вклад, не снимая штрафов и массы.
        private double contribution(int value) { return worn() && value > 0 ? value * .5 : value; }
        public Module(Part part, int rank) { this(part,rank,2); }
        public String label() {
            if (part == Part.STOCK) return com.mrtgames.core.ui.Lang.tr("part." + part.name());
            return com.mrtgames.core.ui.Lang.tr("part." + part.name()) + switch (rank) { case 1 -> " I"; case 2 -> " II"; default -> " III"; };
        }
        public Module {
            Objects.requireNonNull(part);
            if (integrity < 0 || integrity > 2 || part == Part.STOCK && integrity != 2)
                throw new IllegalArgumentException("Прочность детали");
            if (rank < 1 || rank > MAX_RANK || (part == Part.STOCK && rank != 1))
                throw new IllegalArgumentException("Недопустимый ранг детали");
        }
    }

    private static final Module STANDARD = new Module(Part.STOCK, 1);
    public static final Loadout STOCK = new Loadout(Map.of());
    private final Map<Slot, Module> parts;
    private final int[] counts = new int[SetName.values().length];
    public int count(SetName set) { return counts[set.ordinal()]; }
    /** От двух до пяти разных мест дают четыре ступени эффекта. */
    public int tier(SetName set) { return Math.max(0, Math.min(5, count(set)) - 1); }
    private int precisionBonus() { return 3 * tier(SetName.DEADEYE); }
    public int missileFactor() { return 4 + tier(SetName.ARSENAL); }
    public int fireTier() { return tier(SetName.INFERNO); }
    public static final int BANK_RANGE = 40;
    public int ricochets() { return tier(SetName.RICOCHET); }
    public int blastPercent() { return 10 * tier(SetName.DEMOLITION); }
    public int repairPulse() { return tier(SetName.REAPER); }
    private int boost() { return 3 * tier(SetName.VELOCITY); }
    public int plasma() { return tier(SetName.PLASMA); }
    public int frost() { return tier(SetName.CRYO); }
    private static String seconds(int halves) { return halves/2 + (halves%2==0 ? "" : ".5") + tr("sec"); }

    /** Подпись текущей или следующей ступени. Неработающие детали не идут в зачёт. */
    public static String effect(SetName set, int tier) {
        if (tier <= 0) return tr("loadout.inactive");
        return switch (set) {
            case BASTION -> tr("loadout.repair") + 4 * tier;
            case ARSENAL -> tr("loadout.msl_x") + (4 + tier);
            case DEADEYE -> tr("loadout.dmg") + 3 * tier + "%";
            case INFERNO -> tr("loadout.burn") + tier * 5 + "%";
            case PLASMA -> tr("loadout.emp") + seconds(tier);
            case RICOCHET -> tr("loadout.bnc") + tier + " / " + BANK_RANGE + " " + tr("units");
            case REAPER -> "+" + tier + tr("loadout.hp_4k");
            case VELOCITY -> tr("loadout.thr") + 3 * tier + "%";
            case CRYO -> tr("loadout.ice") + seconds(tier);
            case DEMOLITION -> tr("loadout.aoe") + " " + 10 * tier + "%";
            case NONE -> "";
        };
    }

    public String bonuses() {
        var summary = new StringJoiner("   ");
        for (var set : SetName.values()) if (tier(set) > 0) summary.add(effect(set, tier(set)));
        return summary.length() == 0 ? tr("setStart") : summary.toString();
    }

    private final int mass;
    private final Loadout active;
    public Loadout active() { return active; }
    public boolean needsRepair() { return worn || active != this; }
    private final double damage, thrust;
    private final boolean worn;
    public boolean hasWear() { return worn; }

    private Loadout(Map<Slot, Module> parts) {
        this.parts = Map.copyOf(parts);
        worn = parts.values().stream().anyMatch(Module::worn);
        int kg = 0;
        double power = 0, drive = 0;
        for (Module module : parts.values()) {
            kg += module.part.kg;
            if (module.broken()) continue;
            counts[module.part.set.ordinal()]++;
            // У оружия с отрицательным базовым модификатором уменьшается штраф.
            int bonus = 3 * (module.rank - 1);
            power += module.contribution(module.part.damage + (module.part.improvesThrust() ? 0 : bonus));
            drive += module.contribution(module.part.thrust + (module.part.improvesThrust() ? bonus : 0));
        }
        if (parts.values().stream().anyMatch(Module::broken)) {
            var working = new EnumMap<Slot, Module>(Slot.class);
            parts.forEach((slot,module) -> { if (!module.broken()) working.put(slot,module); });
            active = working.isEmpty() ? STOCK : new Loadout(working);
        } else active = this;
        mass = kg;
        damage = 1 + (power + precisionBonus()) / 100.0;
        thrust = 1 + (drive + boost()) / 100.0;
    }

    public Module at(Slot slot) { return parts.getOrDefault(Objects.requireNonNull(slot), STANDARD); }
    public boolean installed(Slot slot) { return parts.containsKey(slot); }
    public Part ammo(Slot slot) {
        if (slot == Slot.NOSE) return at(slot).part;
        return switch (at(slot).part.set) {
            case PLASMA -> Part.ENERGY;
            case RICOCHET, VELOCITY -> Part.STOCK;
            case INFERNO -> Part.INCENDIARY;
            case DEADEYE, REAPER -> Part.AP;
            case ARSENAL, DEMOLITION -> Part.EXPLOSIVE;
            case BASTION, CRYO -> Part.CRYO;
            case NONE -> Part.STOCK;
        };
    }

    public int massKg() { return mass; }
    public double damageFactor() { return damage; }
    public double thrustFactor() { return thrust; }

    /** Первый удар ослабляет деталь, второй отключает её. Сломанная деталь сохраняет массу и место. */
    public Loadout damage(Slot slot) {
        if (!active.installed(slot)) return this;
        var copy = new EnumMap<Slot, Module>(Slot.class);
        copy.putAll(parts);
        copy.put(slot,new Module(at(slot).part,at(slot).rank,at(slot).integrity - 1));
        return new Loadout(copy);
    }
    public Loadout repaired() {
        if (!needsRepair()) return this;
        var copy = new EnumMap<Slot, Module>(Slot.class);
        parts.forEach((slot,m) -> copy.put(slot,new Module(m.part,m.rank)));
        return new Loadout(copy);
    }

    public boolean usesNewSets() {
        for (Module m : parts.values()) {
            switch (m.part.set) {
                case PLASMA, RICOCHET, REAPER, VELOCITY, CRYO, DEMOLITION -> { return true; }
                default -> { }
            }
        }
        return false;
    }

    public boolean ranked() {
        for (Module module : parts.values()) if (module.rank > 1) return true;
        return false;
    }

    /** Модернизация восстанавливает сломанную деталь и оставляет её в том же слоте. */
    public Loadout upgrade(Slot slot) {
        Module old = at(slot);
        if (!installed(slot) || old.rank == MAX_RANK) throw new IllegalArgumentException("Улучшение недоступно");
        var copy = new EnumMap<Slot, Module>(Slot.class);
        copy.putAll(parts);
        copy.put(slot, new Module(old.part, old.rank + 1));
        return new Loadout(copy);
    }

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
            if (module != null) result.add(slot.name() + ":" + module.part.name() + ":" + module.rank + (module.broken() ? ":OFF" : module.worn() ? ":WORN" : ""));
        }
        return result.toString();
    }

    public static Loadout decode(String value) {
        Loadout result = STOCK;
        for (String token : value.split(",", -1)) {
            String[] fields = token.split(":", -1);
            if ((fields.length != 3 && !(fields.length == 4 && (fields[3].equals("OFF") || fields[3].equals("WORN")))) || fields[2].length()!=1 || !Character.isDigit(fields[2].charAt(0))) throw new IllegalArgumentException("Формат модуля");
            Slot slot = Slot.valueOf(fields[0]);
            Part part = Part.valueOf(fields[1]);
            if (part == Part.STOCK || result.parts.containsKey(slot)) throw new IllegalArgumentException("Слот");
            int rank = Integer.parseInt(fields[2]);
            if (rank<1 || rank>MAX_RANK) throw new IllegalArgumentException("Ранг детали");
            result = result.with(slot, part);
            for (int i=1;i<rank;i++) result = result.upgrade(slot);
            if (fields.length == 4) {
                result = result.damage(slot);
                // В профилях 2.3 OFF уже означал полное отключение.
                if (fields[3].equals("OFF")) result = result.damage(slot);
            }
        }
        return result;
    }

    @Override public boolean equals(Object obj) { return obj instanceof Loadout other && parts.equals(other.parts); }
    @Override public int hashCode() { return parts.hashCode(); }
}
