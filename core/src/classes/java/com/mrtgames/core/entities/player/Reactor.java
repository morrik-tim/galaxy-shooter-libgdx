package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.simulation.CombatClock;

/** Общий накопитель форсажа и крыльевых пушек. Все величины целые, шаг равен такту симуляции. */
final class Reactor {
    private static final int BOOST_COST = 10;
    private static final int CAPACITY = 8 * CombatClock.TICKS_PER_SECOND * BOOST_COST;
    private static final int WING_COST = CAPACITY / 100;
    private int charge = CAPACITY;
    private boolean reserve;

    void fill() {
        charge = CAPACITY;
        reserve = false;
    }

    int percent() { return charge * 100 / CAPACITY; }
    boolean reserve() { return reserve; }
    boolean canBoost() { return charge >= CAPACITY / 10; }

    /** Штатная шина продолжает заряжать накопитель даже при разрушенном модуле корпуса. */
    private int supply(Loadout gear) {
        var core = gear.at(Loadout.Slot.HULL);
        if (!gear.installed(Loadout.Slot.HULL)) return 10;
        if (core.broken()) return 5;
        int bonus = 2 * core.rank();
        return 10 + (core.worn() ? bonus / 2 : bonus);
    }

    double recoverySeconds(Loadout gear) {
        return CAPACITY / (double) supply(gear) / CombatClock.TICKS_PER_SECOND;
    }

    private void drain(int cost) {
        charge = Math.max(0, charge - cost);
        if (charge <= CAPACITY / 5) reserve = true;
    }

    // После аварийного сброса оставляем минимум 40% для форсажа и крыльев.
    boolean canSupplyEmergency() { return charge >= CAPACITY * 3 / 5; }
    void supplyEmergency() {
        if (!canSupplyEmergency()) throw new IllegalStateException("Недостаточно энергии для аварийного контура");
        drain(CAPACITY / 5);
    }

    void emp() { drain(CAPACITY / 4); }
    void fire(int wings) { if (wings > 0) drain(wings * WING_COST); }

    /** Интервал между отключением и повторным пуском исключает дребезг при непрерывной стрельбе. */
    boolean tick(Loadout gear, boolean boosting, boolean emp) {
        if (emp) return false;
        if (boosting) {
            drain(BOOST_COST);
            return charge > 0;
        }
        charge = Math.min(CAPACITY, charge + supply(gear));
        if (charge >= CAPACITY * 35 / 100) reserve = false;
        return false;
    }
}
