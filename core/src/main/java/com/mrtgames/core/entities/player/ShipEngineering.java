package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.simulation.CombatClock;

import static com.mrtgames.core.entities.player.progression.Loadout.Slot.*;

/** Тепло орудий и аварийные контуры. Все таймеры идут только в тактах боя. */
final class ShipEngineering {
    private static final int SECOND = CombatClock.TICKS_PER_SECOND;
    private static final int MAX = SECOND * 100;
    private int heat, ventCooldown, sealing;
    private boolean hot, sealingActive;

    void reset() {
        repair();
        ventCooldown = 0;
    }

    void repair() {
        heat = sealing = 0;
        hot = sealingActive = false;
    }

    int percent() { return heat / SECOND; }
    boolean hot() { return hot; }
    boolean venting() { return ventCooldown > 11 * SECOND; }
    int cooldownSeconds() { return (ventCooldown + SECOND - 1) / SECOND; }
    boolean sealing() { return sealingActive; }

    /** Исправный модуль даёт две единицы эффективности за ранг, повреждённый — одну. */
    private static int efficiency(Loadout gear, Loadout.Slot slot) {
        if (!gear.installed(slot)) return 0;
        var module = gear.at(slot);
        return module.integrity() * module.rank();
    }

    static int cooling(Loadout gear) {
        return gear.at(STERN).broken() ? 5 : 7 + efficiency(gear, STERN);
    }

    static int stabilizedDuration(Loadout gear, int ticks) {
        return ticks * (100 - 5 * efficiency(gear, COCKPIT)) / 100;
    }

    void tick(ShipProgress ship, Reactor reactor, ShipFault fault) {
        tick(ship, reactor, fault, 0);
    }

    void tick(ShipProgress ship, Reactor reactor, ShipFault fault, int extraCooling) {
        if (ventCooldown > 0) ventCooldown--;
        // Отвод тепла при перегреве сильнее нагрева даже при непрерывной стрельбе.
        heat = Math.max(0, heat - cooling(ship.loadout()) - extraCooling - (hot ? 32 : 0));
        if (heat <= MAX * 35 / 100) hot = false;

        // Герметизация имеет приоритет перед продувкой. Без питания прогресс приостанавливается.
        sealingActive = false;
        if (ship.breachThroughWave() == 0) sealing = 0;
        else if (ship.hp() > 0 && fault != ShipFault.EMP && reactor.canSupplyEmergency()) {
            int strength = efficiency(ship.loadout(), HULL);
            sealingActive = strength > 0;
            if (sealingActive && ++sealing >= (7 - strength / 2) * SECOND) {
                reactor.supplyEmergency();
                ship.sealBreach();
                sealingActive = false;
                sealing = 0;
            }
        }
    }

    void volley(int shots, ShipProgress ship, Reactor reactor, ShipFault fault) {
        if (shots <= 0) return;
        heat = Math.min(MAX, heat + 90 + 12 * (shots - 1));
        if (!hot && heat >= MAX * 9 / 10 && ventCooldown == 0 && fault != ShipFault.EMP
                && ship.breachThroughWave() == 0 && reactor.canSupplyEmergency()) {
            reactor.supplyEmergency();
            heat -= MAX * 35 / 100;
            ventCooldown = 12 * SECOND;
        }
        if (heat == MAX) hot = true;
    }
}
