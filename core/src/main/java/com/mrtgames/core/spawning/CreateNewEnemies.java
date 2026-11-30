package com.mrtgames.core.spawning;

import com.mrtgames.core.entities.Enemy;
import com.mrtgames.core.main.GamePanel;

/** Формирует состав волны по её номеру и помещает врагов в общее игровое состояние. */
public class CreateNewEnemies {
    /** Создаёт волны 1–21; завершение после волны 21 обрабатывает GameSimulation. */
    public static void createNewEnemies() {
        int i;
        GamePanel.enemies.clear();
        // Численность групп: волны 1–5 — по 3 врага, 6–12 — по 5, 13–21 — по 3.
        int a = 3;
        int s = 5;
        int d = 3;
        if (GamePanel.getWaveNumber() == 1) {
            for (i = 0; i < a; ++i) {
                GamePanel.enemies.add(new Enemy(1, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 2) {
            for (i = 0; i < a; ++i) {
                GamePanel.enemies.add(new Enemy(1, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 3) {
            for (i = 0; i < a; ++i) {
                GamePanel.enemies.add(new Enemy(1, 3));
            }
        }
        if (GamePanel.getWaveNumber() == 4) {
            for (i = 0; i < a; ++i) {
                GamePanel.enemies.add(new Enemy(2, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 5) {
            for (i = 0; i < a; ++i) {
                GamePanel.enemies.add(new Enemy(2, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 6) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(2, 3));
            }
        }
        if (GamePanel.getWaveNumber() == 7) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(3, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 8) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(3, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 9) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(3, 3));
            }
        }
        if (GamePanel.getWaveNumber() == 10) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(4, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 11) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(4, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 12) {
            for (i = 0; i < s; ++i) {
                GamePanel.enemies.add(new Enemy(4, 3));
            }
        }
        if (GamePanel.getWaveNumber() == 13) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(5, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 14) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(5, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 15) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(5, 3));
            }
        }
        if (GamePanel.getWaveNumber() == 16) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(6, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 17) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(6, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 18) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(6, 3));
            }
        }
        if (GamePanel.getWaveNumber() == 19) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(7, 1));
            }
        }
        if (GamePanel.getWaveNumber() == 20) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(7, 2));
            }
        }
        if (GamePanel.getWaveNumber() == 21) {
            for (i = 0; i < d; ++i) {
                GamePanel.enemies.add(new Enemy(7, 3));
            }
        }
    }
}
