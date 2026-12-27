package com.mrtgames.core.entities.player.progression;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.ShipSpec;

/** Повреждения действуют в пределах одной волны. Время измеряем шагами симуляции. */
public enum ShipFault {
    DRIVE(ShipProgress.SystemType.THRUST, 8, "shipfault.thrust_30"),
    MANEUVER(ShipProgress.SystemType.HANDLING, 10, "shipfault.agility_25"),
    OVERHEAT(ShipProgress.SystemType.POWER, 6, "shipfault.overheat_rate_40"),
    GUN_JAM(ShipProgress.SystemType.VOLLEY, 8, "shipfault.gun_jam"),
    EMP(ShipProgress.SystemType.THRUST, 5, "shipfault.emp_aux_off");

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
