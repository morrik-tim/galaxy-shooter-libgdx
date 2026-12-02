package com.mrtgames.core.entities;

import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;

/** Бонус, падающий с уничтоженного врага; его тип определяет эффект и внешний вид. */
public class PowerUp {
    public static final int TYPE_AMMO = 9;
    public static final int TYPE_ARMOR = 10;
    private static final BasicStroke OUTLINE_STROKE = new BasicStroke(3.0f);
    private static final BasicStroke NORMAL_STROKE = new BasicStroke(1.0f);
    private static final Color ICON_COLOR = new Color(5, 24, 49);

    private double x;
    private double y;
    private int r;
    private int type;
    private Color color;
    private Color outlineColor;
    /** Флаг влияет на скорость падения: при true бонус опускается на 3 пикселя за шаг вместо 2. */
    private boolean slow;
    private boolean collected;

    public PowerUp(int type, double x, double y) {
        if (type < 1 || type > TYPE_ARMOR) {
            throw new IllegalArgumentException("Неизвестный тип бонуса: " + type);
        }
        this.type = type;
        this.x = x;
        this.y = y;
        // Коды типов используются в GameSimulation при подборе бонуса.
        // 1 — жизнь, 2 — сила оружия, 3 — двойная сила, 4 — замедление,
        // 5 — очки, 6 — двойной урон, 7 — скорость, 8 — тройной урон,
        // 9 — боезапас и 10 — броня (только для хардкорного режима).
        if (type == 1) {
            this.color = Color.PINK;
            this.r = 3;
        }
        if (type == 2) {
            this.color = Color.CYAN;
            this.r = 4;
        }
        if (type == 3) {
            this.color = Color.MAGENTA;
            this.r = 5;
        }
        if (type == 4) {
            this.color = Color.WHITE;
            this.r = 3;
        }
        if (type == 5) {
            this.color = Color.BLUE;
            this.r = 4;
        }
        if (type == 6) {
            this.color = Color.ORANGE;
            this.r = 3;
        }
        if (type == 7) {
            this.color = Color.RED;
            this.r = 3;
        }
        if (type == 8) {
            this.color = Color.GREEN;
            this.r = 4;
        }
        if (type == TYPE_AMMO) {
            this.color = new Color(57, 207, 255);
            this.r = 5;
        }
        if (type == TYPE_ARMOR) {
            this.color = new Color(255, 204, 92);
            this.r = 5;
        }
        this.outlineColor = this.color.darker();
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    public double getR() {
        return this.r;
    }

    public int getType() {
        return this.type;
    }

    /** Возвращает цвет квадрата бонуса для подсветки эффектов при его подборе. */
    public Color getColor() {
        return this.color;
    }

    /** Помечает бонус для пакетного удаления после завершения проверки столкновений. */
    public void markCollected() {
        this.collected = true;
    }

    public boolean isCollected() {
        return this.collected;
    }

    public void setSlow(boolean b) {
        this.slow = b;
    }

    /** Опускает бонус вниз и возвращает true, когда он покидает экран. */
    public boolean update() {
        this.y += this.slow ? 3.0 : 2.0;
        return this.y > (double)(GamePanel.HEIGHT + this.r);
    }

    public void draw(Graphics2D g) {
        g.setColor(this.color);
        g.fillRect((int)(this.x - (double)this.r), (int)(this.y - (double)this.r), 2 * this.r, 2 * this.r);
        g.setStroke(OUTLINE_STROKE);
        g.setColor(this.outlineColor);
        g.drawRect((int)(this.x - (double)this.r), (int)(this.y - (double)this.r), 2 * this.r, 2 * this.r);
        g.setStroke(NORMAL_STROKE);
        if (this.type == TYPE_AMMO) drawAmmoIcon(g);
        if (this.type == TYPE_ARMOR) drawArmorIcon(g);
    }

    /** Показывает три патрона внутри синего квадрата боезапаса. */
    private void drawAmmoIcon(Graphics2D g) {
        int centerX = (int) this.x;
        int centerY = (int) this.y;
        g.setColor(ICON_COLOR);
        g.fillRoundRect(centerX - 4, centerY - 2, 2, 5, 2, 2);
        g.fillRoundRect(centerX - 1, centerY - 3, 2, 6, 2, 2);
        g.fillRoundRect(centerX + 2, centerY - 2, 2, 5, 2, 2);
    }

    /** Рисует щит внутри золотого квадрата брони. */
    private void drawArmorIcon(Graphics2D g) {
        int centerX = (int) this.x;
        int centerY = (int) this.y;
        int[] xPoints = {centerX - 3, centerX + 3, centerX + 2, centerX, centerX - 2};
        int[] yPoints = {centerY - 3, centerY - 3, centerY + 1, centerY + 4, centerY + 1};
        g.setColor(ICON_COLOR);
        g.fillPolygon(xPoints, yPoints, xPoints.length);
    }
}
