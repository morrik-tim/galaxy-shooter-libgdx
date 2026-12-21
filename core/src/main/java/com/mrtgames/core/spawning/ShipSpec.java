package com.mrtgames.core.spawning;

import java.util.Set;

/** Рецепт корабля. В нём нет изменяемого состояния боя. */
public record ShipSpec(Role role, int rank, Rarity rarity, Set<Mod> mods, Boss boss, int rivalLevel, long seed) {
    public ShipSpec {
        mods = Set.copyOf(mods);
        if (rank < 1 || rank > 3 || mods.size() != rarity.ordinal())
            throw new IllegalArgumentException("Недопустимый ранг или число модификаторов");
    }

    // Порядок первых двенадцати моделей определяет их номера в сохранениях.
    public enum Role {
        SCOUT(1, 8), FIGHTER(3, 13), HUNTER(5, 12), INTERCEPTOR(7, 10),
        SPLITTER(9, 17), TANK(12, 25), SUPPORT(15, 15), CARRIER(18, 24),
        PHANTOM(22, 12), GUARDIAN(25, 21), MIMIC(30, 14), BERSERKER(35, 18),
        ENGINEER(38, 16), SNIPER(43, 13), SUPPRESSOR(48, 19);

        public final int unlock;
        public final int radius;
        Role(int unlock, int radius) {
            this.unlock = unlock;
            this.radius = radius;
        }
    }

    public enum Rarity {
        COMMON(1), ENHANCED(1.3), RARE(1.6), ELITE(2), LEGENDARY(3);
        public final double health;
        Rarity(double health) { this.health = health; }
    }

    public enum Mod { REGEN, ARMOR, HASTE, BLINK, SHIELD, SPLIT, AURA, RESIST }
    public enum Boss { NONE, MINI, DREADNOUGHT, FLAGSHIP }

    public static ShipSpec drone(long seed) {
        return new ShipSpec(Role.SCOUT, 1, Rarity.COMMON, Set.of(), Boss.NONE, 0, seed);
    }
}
