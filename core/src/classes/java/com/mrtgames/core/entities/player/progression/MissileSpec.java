package com.mrtgames.core.entities.player.progression;

import static com.mrtgames.core.entities.player.progression.Loadout.Slot.*;

/** Параметры фиксируются при пуске. Опыт берётся из сохранённого прямого урона за забег. */
public record MissileSpec(Head head, int level, double speed, double turn, int radius) {
    public enum Head { STANDARD, CLUSTER, THERMOBARIC, EMP, CRYO }
    public static final int SECOND = 10000, THIRD = 35000;
    private static final MissileSpec BASIC = new MissileSpec(Head.STANDARD, 0, 5, .18, 55);

    public static Head head(Loadout.Part part) {
        return switch (part.set) {
            case ARSENAL, RICOCHET, DEADEYE -> Head.CLUSTER;
            case DEMOLITION, INFERNO, REAPER -> Head.THERMOBARIC;
            case PLASMA, VELOCITY -> Head.EMP;
            case CRYO, BASTION -> Head.CRYO;
            case NONE -> Head.STANDARD;
        };
    }

    public static MissileSpec forShip(ShipProgress ship, Loadout.Slot mount) {
        if (ship.evolution().mark() < 3) return BASIC;
        long xp = ship.stats().get(RunStats.Key.MISSILE);
        int level = xp >= THIRD ? 3 : xp >= SECOND ? 2 : 1;
        var gear = ship.active();
        boolean pod = (mount == LEFT_SIDE || mount == RIGHT_SIDE) && gear.installed(mount);
        var head = pod ? head(gear.at(mount).part()) : Head.STANDARD;
        double rank = pod ? gear.at(mount).rank() * (gear.at(mount).worn() ? .5 : 1) : 0;
        return new MissileSpec(head, level, 5 + level * .4 + rank * .2,
                .18 + level * .025 + rank * .01, 55 + level * 6 + (int)(rank * 4));
    }
}
