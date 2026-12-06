package com.mrtgames.core.spawning;

import com.mrtgames.core.entities.Enemy;
import java.util.List;
import java.util.Random;

/** Состав воспроизводится по номеру волны. Направления входа меняются при каждом запуске. */
public final class CreateNewEnemies {
    private CreateNewEnemies() {}

    public enum Group { PATROL, SWARM, HEAVY }

    public static Group group(int wave) {
        return switch (wave % 5) {
            case 4 -> Group.SWARM;
            case 0 -> Group.HEAVY;
            default -> Group.PATROL;
        };
    }

    public static void spawn(List<Enemy> enemies, int wave, Rival rival) {
        Random random = new Random(0x47414C415859L + 7919L * wave);
        int types = Math.min(7, 1 + wave / 3);
        boolean swarm = group(wave) == Group.SWARM;
        boolean heavy = group(wave) == Group.HEAVY;
        int offset = random.nextInt(types);
        int count = 3 + Math.min(6, wave / 4) + (swarm ? 3 : heavy ? -1 : 0);
        // Крупные враги распадаются дважды. Ограничиваем их число даже на поздних волнах.
        int splitBudget = Math.min(4, wave / 3);
        for (int i = 0; i < count; i++) {
            if (i == 0 && rival != null) {
                enemies.add(new Enemy(rival.type(), rival.rank(), wave, rival.level(), Enemy.Style.HUNTER));
                continue;
            }
            int type = 1 + (offset + i) % types;
            int rank = 1;
            if (heavy && i == count - 1) {
                type = 3 + random.nextInt(Math.max(1, types - 2));
                rank = 3;
            } else if (!swarm && splitBudget > 0 && (i == 0 || random.nextBoolean())) {
                rank = 2;
                splitBudget--;
            }
            Enemy.Style style = Enemy.Style.DRIFTER;
            if (wave >= 5 && i == 1) style = Enemy.Style.DASHER;
            else if (wave >= 3 && i == count - 1) style = Enemy.Style.HUNTER;
            else if (wave >= 7 && i % 3 == 2) style = Enemy.Style.WEAVER;
            else if (wave >= 12 && i > 1 && random.nextInt(4) == 0) {
                style = random.nextBoolean() ? Enemy.Style.DASHER : Enemy.Style.HUNTER;
            }
            enemies.add(new Enemy(type, rank, wave, 0, style));
        }
    }
}
