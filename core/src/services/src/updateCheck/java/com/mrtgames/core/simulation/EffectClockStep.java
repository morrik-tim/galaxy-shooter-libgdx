package com.mrtgames.core.simulation;

/** Продвигает только время анимаций в изолированном тесте. */
public final class EffectClockStep {
    public static void tick() { CombatClock.advance(); }
}
