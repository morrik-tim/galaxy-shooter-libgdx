package com.mrtgames.core.entities.player.progression;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.ShipSpec;

/** Повреждения действуют в пределах одной волны. Время измеряем шагами симуляции. */
public enum ShipFault {
    DRIVE(ShipProgress.SystemType.THRUST, 8, "THRUST -30%"),
    MANEUVER(ShipProgress.SystemType.HANDLING, 10, "AGILITY -25%"),
    OVERHEAT(ShipProgress.SystemType.POWER, 6, "OVERHEAT / RATE -40%"),
    GUN_JAM(ShipProgress.SystemType.VOLLEY, 8, "GUN JAM"),
    EMP(ShipProgress.SystemType.THRUST, 5, "EMP / BOOST OFF");

    public final ShipProgress.SystemType system;
    public final int duration;
    public final String label;

    ShipFault(ShipProgress.SystemType system, int seconds, String label) {
        this.system = system;
        this.duration = Math.round(seconds * GamePanel.UPDATE_RATE);
        this.label = label;
    }

    public static ShipFault from(ShipSpec.Role role) {
        return switch (role) {
            case TANK, GUARDIAN, BERSERKER -> DRIVE;
            case HUNTER, INTERCEPTOR -> MANEUVER;
            case PHANTOM -> EMP;
            case MIMIC, SUPPORT -> OVERHEAT;
            case SPLITTER, CARRIER -> GUN_JAM;
            default -> null;
        };
    }
}
