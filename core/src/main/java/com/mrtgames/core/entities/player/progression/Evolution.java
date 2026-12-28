package com.mrtgames.core.entities.player.progression;

import java.awt.Color;
import java.util.*;

/** История корпусов хранится в порядке выбора. В бою используем уже подсчитанные модификаторы. */
public final class Evolution {
    public enum Hull {
        INTERCEPTOR("+25% CONTROL", "-15% HULL", 0x56eaff),
        DESTROYER("+30% DAMAGE", "-10% SPEED", 0xff7652),
        FORTRESS("+40% HULL", "-20% CONTROL", 0xffc451),
        PHANTOM("-15% HITBOX", "-20% ARMOR", 0xc09bff),
        VANGUARD("+25% FIRE RATE", "-15% HULL", 0x71ffbf),
        TITAN("+2 ARMOR", "+15% SIZE", 0xff9e4f),
        REAPER("+HP ON KILL", "-15% DAMAGE", 0xff648e),
        OVERDRIVE("+30% SPEED", "-20% ARMOR", 0x64afff),
        GUARDIAN("ARMOR REGEN", "-15% FIRE RATE", 0x75f3df),
        SINGULARITY("PICKUP MAGNET", "-10% SPEED", 0xda91ff);

        /** На MK IV работает только способность последнего выбранного корпуса. */
        public String description() {
            return switch (this) {
                case INTERCEPTOR -> "STRAFE ACCEL +25%";
                case DESTROYER -> "BOSS DAMAGE +15%";
                case FORTRESS -> "HULL HIT 25 > 20";
                case PHANTOM -> "FAULT DURATION -30%";
                case VANGUARD -> "SUPPRESSION IMMUNITY";
                case TITAN -> "HALF EXCESS MASS PENALTY";
                case REAPER -> "+2 HP/KILL BELOW 50% HP";
                case OVERDRIVE -> "BOOST ACCEL +15%";
                case GUARDIAN -> "FIRST PLATE REGEN x2";
                case SINGULARITY -> "PICKUP PULL SPEED x2";
            };
        }

        /** Специализация добавляет один эффективный уровень уже открытого бонуса. */
        public Perk affinity() {
            return switch (this) {
                case DESTROYER, VANGUARD -> Perk.PIERCE;
                case INTERCEPTOR, PHANTOM, OVERDRIVE -> Perk.BOUNCE;
                case REAPER, GUARDIAN, FORTRESS -> Perk.SALVAGE;
                case TITAN, SINGULARITY -> Perk.SHOCK;
            };
        }
        public final String bonus, penalty;
        public final Color color;
        Hull(String bonus, String penalty, int rgb) {
            this.bonus = bonus;
            this.penalty = penalty;
            color = new Color(rgb);
        }
    }

    private final Hull ability;
    public Hull ability() { return ability; }
    public boolean hasAbility(Hull hull) { return ability != null && ability == hull; }

    /** Три выбора именно текущего корпуса открывают дополнительный эффект.
     * Четвёртый и следующие дают всё меньшую прибавку к силе комплекта. */
    public boolean mastered(Hull hull) { return hasAbility(hull) && count(hull) >= 3; }

    public int bossDamage(int damage) {
        return hasAbility(Hull.DESTROYER) ? damage + (int) Math.round(damage * .15) : damage;
    }

    private final List<Hull> history;
    private final int[] counts = new int[Hull.values().length];

    private final int[] mastery = new int[Perk.ALL.size()];
    public int mastery(Perk perk) { return mastery[perk.ordinal()]; }

    /** Смешанные корпуса не заменяют повторный выбор одной специализации. */
    public int link(Perk perk, int base) {
        int repeats = mastery(perk);
        if (repeats == 0) return 0;
        if (base == 0) return repeats >= 3 ? 1 : 0;
        return repeats >= 2 ? 2 : 1;
    }

    /** На MK V усиливаем соответствующий комплект. Прирост от повторов ограничен. */
    public double setPower(Loadout gear) {
        if (mark() < 5 || gear == Loadout.STOCK) return 1;
        double bonus = 0;
        for (var perk : Perk.ALL) {
            int tiers = switch (perk) {
                case PIERCE -> gear.tier(Loadout.SetName.DEADEYE) + gear.plasma();
                case BOUNCE -> gear.tier(Loadout.SetName.ARSENAL) + gear.ricochets() + gear.tier(Loadout.SetName.VELOCITY);
                case SHOCK -> gear.fireTier() + gear.tier(Loadout.SetName.DEMOLITION) + gear.frost();
                case SALVAGE -> gear.tier(Loadout.SetName.BASTION) + gear.repairPulse();
            };
            int n = mastery(perk);
            if (n > 0) bonus += .02 * tiers * (2 - 1.0/n);
        }
        return 1 + bonus;
    }

    private final EnumSet<Perk> affinities = EnumSet.noneOf(Perk.class);
    public boolean supports(Perk perk) { return affinities.contains(perk); }

    public Evolution(List<Hull> hulls) {
        history = List.copyOf(hulls);
        ability = mark() >= 4 ? current() : null;
        for (Hull hull : history) {
            counts[hull.ordinal()]++;
            affinities.add(hull.affinity());
            int index = hull.affinity().ordinal();
            mastery[index] = Math.max(mastery[index], count(hull));
        }
    }

    public List<Hull> history() { return history; }
    public int count(Hull hull) { return counts[hull.ordinal()]; }
    public int mark() { return history.size() + 1; }
    public Hull current() { return history.isEmpty() ? null : history.get(history.size() - 1); }
    public Evolution with(Hull hull) {
        var next = new ArrayList<>(history);
        next.add(hull);
        return new Evolution(next);
    }

    public List<Hull> choices(long seed) {
        var pool = new ArrayList<>(List.of(Hull.values()));
        pool.remove(current());
        Collections.shuffle(pool, new Random(seed ^ (0xD1B54A32D192ED03L * mark())));
        return List.copyOf(pool.subList(0, 3));
    }

    public String label() { return label(mark()); }

    public static String label(int generation) {
        return "MK " + switch (generation) {
            case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V";
            case 6 -> "VI"; case 7 -> "VII"; case 8 -> "VIII"; case 9 -> "IX"; case 10 -> "X";
            default -> Integer.toString(generation);
        };
    }

    // Штрафы суммируются в процентных пунктах, но не могут отнять больше 40% базы.
    public static final double MAX_SIZE = 1.25;
    public double size() { return Math.min(MAX_SIZE, 1 + .05 * history.size() + .15 * count(Hull.TITAN)); }
    public double hitbox() { return size() * Math.max(.6, 1 - .15 * count(Hull.PHANTOM)); }
    public double damage() { return 1 + .30 * count(Hull.DESTROYER) - Math.min(.4, .15 * count(Hull.REAPER)); }
    public double speed() {
        return 1 + .30 * count(Hull.OVERDRIVE)
                - Math.min(.4, .10 * (count(Hull.DESTROYER) + count(Hull.SINGULARITY)));
    }
    public double handling() { return 1 + .25 * count(Hull.INTERCEPTOR) - Math.min(.4, .20 * count(Hull.FORTRESS)); }
    public double rate() { return 1 + .25 * count(Hull.VANGUARD) - Math.min(.4, .15 * count(Hull.GUARDIAN)); }
    public int hp(int base) {
        double factor = 1 + .40 * count(Hull.FORTRESS)
                - Math.min(.4, .15 * (count(Hull.INTERCEPTOR) + count(Hull.VANGUARD)));
        return (int) Math.round((base + 180.0 * history.size()) * factor);
    }
    public int armor(int base) {
        double factor = 1 - Math.min(.4, .20 * (count(Hull.PHANTOM) + count(Hull.OVERDRIVE)));
        return (int) Math.round((base + 4 * history.size()) * factor) + 2 * count(Hull.TITAN);
    }
}
