package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.main.GamePanel;

import java.util.ArrayList;
import java.util.Arrays;

/** Индекс на один шаг между движением врагов и выдачей наград. Массивы переиспользуются. */
final class EnemyGrid {
    private static final int CELL = 48;
    private static final int ROWS = (GamePanel.HEIGHT + CELL - 1) / CELL;
    private int columns;
    private int[] heads = new int[0];
    private int[] targets = new int[128];
    private int[] next = new int[128];
    private int used;

    private int column(double x) {
        return Math.max(0, Math.min(columns - 1, (int)(x / CELL)));
    }

    private int row(double y) {
        return Math.max(0, Math.min(ROWS - 1, (int)(y / CELL)));
    }

    void build(ArrayList<Enemy> enemies, int width) {
        columns = (width - 1) / CELL + 1;
        int cells = columns * ROWS;
        if (heads.length < cells) heads = new int[cells];
        Arrays.fill(heads, 0, cells, -1);
        used = 0;
        // Вставляем с конца в начало списка, чтобы при перекрытии первым оставался прежний враг.
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            if (e.isDead()) continue;
            // Расширяем границы на радиус пули. Центр снаряда проверяет ровно одну ячейку.
            double reach = e.getR() + Bullet.radius();
            int left = column(e.getX() - reach), right = column(e.getX() + reach);
            int top = row(e.getY() - reach), bottom = row(e.getY() + reach);
            for (int y = top; y <= bottom; y++) {
                for (int x = left; x <= right; x++) add(y * columns + x, i);
            }
        }
    }

    private void add(int cell, int index) {
        if (used == targets.length) {
            targets = Arrays.copyOf(targets, used * 2);
            next = Arrays.copyOf(next, used * 2);
        }
        targets[used] = index;
        next[used] = heads[cell];
        heads[cell] = used++;
    }

    int first(double x, double y) { return heads[row(y) * columns + column(x)]; }
    int next(int link) { return next[link]; }
    int target(int link) { return targets[link]; }
}
