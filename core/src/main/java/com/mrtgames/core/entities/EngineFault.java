package com.mrtgames.core.entities;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.ShipSpec;

/** Повреждения действуют в пределах одной волны. Время измеряем шагами симуляции. */
public enum EngineFault {
    DRIVE(ShipProgress.SystemType.THRUST, 8, "THRUST -30%"),
    MANEUVER(ShipProgress.SystemType.HANDLING, 10, "AGILITY -25%");

    public final ShipProgress.SystemType system;
    public final int duration;
    public final String label;

    EngineFault(ShipProgress.SystemType system, int seconds, String label) {
        this.system = system;
        this.duration = Math.round(seconds * GamePanel.UPDATE_RATE);
        this.label = label;
    }

    public static EngineFault from(ShipSpec.Role role) {
        return switch (role) {
            case TANK, GUARDIAN, BERSERKER -> DRIVE;
            case HUNTER, INTERCEPTOR, PHANTOM -> MANEUVER;
            default -> null;
        };
    }
}
