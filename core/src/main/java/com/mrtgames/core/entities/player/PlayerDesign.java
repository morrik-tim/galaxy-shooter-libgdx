package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GameMode;

import static com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.*;

/** Ключ внешнего вида. В него не входят время, координаты, очки или полный список поколений. */
public record PlayerDesign(Evolution.Hull hull, int marks, int power, int barrels, int thrust,
                           int agility, int structure, int armorLevel, int plates) {
    static PlayerDesign of(ShipProgress ship, int plates, int powerLevel) {
        return new PlayerDesign(ship.evolution().current(), Math.min(4,ship.evolution().mark()-1),
                ship.rank(POWER)-1 + powerLevel, Math.min(5,1+ship.upgrades(VOLLEY)),
                ship.rank(THRUST)-1, ship.rank(HANDLING)-1, ship.rank(HULL)-1,
                ship.rank(ARMOR)-1, segments(plates,ship.maxArmor()));
    }

    /** На поздних поколениях одна пара накладок обозначает долю запаса. Точное число есть в HUD. */
    private static int segments(int plates, int capacity) {
        if (capacity <= 8) return Math.min(plates,capacity);
        return (int)Math.ceil(8.0 * Math.min(plates,capacity) / capacity);
    }

    /** Перенос избытка опыта рассчитываем на копии, без изменения реального забега. */
    public static PlayerDesign preview(Player player, GameMode mode, Evolution.Hull hull, long seed) {
        var current = player.progress();
        if (!current.ready()) {
            // Отдельный просмотр моделей вне забега.
            int capacity = current.previewArmor(current.evolution().with(hull));
            return new PlayerDesign(hull,Math.min(4,current.evolution().mark()),player.getPowerLevel(),
                    5,0,0,0,0,segments(player.getArmor(),capacity));
        }
        var copy = new ShipProgress();
        copy.restore(mode,current.snapshot());
        copy.evolve(hull,seed);
        return of(copy,Math.min(player.getArmor(),copy.maxArmor()),player.getPowerLevel());
    }
}
