package com.mrtgames.core.entities.player;

import static com.mrtgames.core.simulation.CombatClock.TICKS_PER_SECOND;

/** Усиления действуют только в текущей волне. Повторное срабатывание не складывает множители. */
public final class CombatBuffs {
    private int focus, airflow, retaliation, emergency;
    private int hits, moving;
    private boolean emergencyUsed;

    void reset() {
        focus = airflow = retaliation = emergency = hits = moving = 0;
        emergencyUsed = false;
    }

    void tick(boolean fast) {
        if (focus > 0) focus--;
        if (retaliation > 0) retaliation--;
        if (emergency > 0) emergency--;
        if (airflow > 0) airflow--;
        if (!fast) moving = 0;
        else if (moving < 2 * TICKS_PER_SECOND) moving++;
        if (moving == 2 * TICKS_PER_SECOND) airflow = 2 * TICKS_PER_SECOND;
    }

    /** Считаем исходы пуль в порядке попадания или вылета с поля. */
    public void bulletResult(boolean hit) {
        if (!hit || focus > 0) hits = 0;
        else if (++hits == 5) {
            hits = 0;
            focus = 3 * TICKS_PER_SECOND;
        }
    }

    void plateLost() { retaliation = 3 * TICKS_PER_SECOND; }

    void hullHit(int hp, int maximum) {
        if (!emergencyUsed && hp > 0 && hp * 4 <= maximum) {
            emergencyUsed = true;
            emergency = 5 * TICKS_PER_SECOND;
        }
    }

    double damageFactor() { return 1 + (focus > 0 ? .10 : 0) + (emergency > 0 ? .20 : 0); }
    double rateFactor() { return retaliation > 0 ? 1.15 : 1; }
    int coolingBonus() { return airflow > 0 ? 3 : 0; }

    private static int seconds(int ticks) { return (ticks + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND; }
    public int focusSeconds() { return seconds(focus); }
    public int airflowSeconds() { return seconds(airflow); }
    public int retaliationSeconds() { return seconds(retaliation); }
    public int emergencySeconds() { return seconds(emergency); }
}
