package com.mrtgames.core.entities;

import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;

/** Бонус, падающий с уничтоженного врага; его тип определяет эффект и внешний вид. */
public class PowerUp {
    public static final int TYPE_AMMO = 9;
    public static final int TYPE_ARMOR = 10;
    private static final int TOKEN_RADIUS = 9;
    private static final int GLOW_RADIUS = 13;
    private static final int[] TOKEN_OFFSET_X = {0, 6, 9, 6, 0, -6, -9, -6};
    private static final int[] TOKEN_OFFSET_Y = {-9, -6, 0, 6, 9, 6, 0, -6};
    private static final int[] HEART_OFFSET_X = {0, -5, -5, -3, 0, 3, 5, 5};
    private static final int[] HEART_OFFSET_Y = {4, 1, -2, -4, -2, -4, -2, 1};
    private static final int[] ARROW_OFFSET_X = {-4, 0, 4, 2, 2, -2, -2};
    private static final int[] ARROW_OFFSET_Y = {-1, -5, -1, -1, 4, 4, -1};
    private static final int[] BOLT_OFFSET_X = {1, -3, 0, -4, 2, 1, 4};
    private static final int[] BOLT_OFFSET_Y = {-5, 0, 0, 2, 1, 5, -1};
    private static final int[] SHIELD_OFFSET_X = {-4, 4, 3, 0, -3};
    private static final int[] SHIELD_OFFSET_Y = {-4, -4, 1, 5, 1};
    private static final BasicStroke TOKEN_STROKE = new BasicStroke(1.2f,
            BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke ICON_STROKE = new BasicStroke(1.5f,
            BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Color TOKEN_FILL = new Color(4, 17, 38, 238);
    private static final Color ICON_COLOR = new Color(236, 248, 255);
    private static final Color ICON_GLOW = new Color(176, 230, 255, 115);

    private double x;
    private double y;
    private int r;
    private int type;
    private Color color;
    private Color outerGlowColor;
    private Color innerGlowColor;
    private Color tokenBorderColor;
    private final int[] tokenX = new int[TOKEN_OFFSET_X.length];
    private final int[] tokenY = new int[TOKEN_OFFSET_Y.length];
    private final int[] iconX = new int[8];
    private final int[] iconY = new int[8];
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
        switch (type) {
            case 1 -> {
                this.color = new Color(255, 103, 167);
                this.r = 3;
            }
            case 2 -> {
                this.color = new Color(72, 231, 211);
                this.r = 4;
            }
            case 3 -> {
                this.color = new Color(199, 123, 255);
                this.r = 5;
            }
            case 4 -> {
                this.color = new Color(157, 229, 255);
                this.r = 3;
            }
            case 5 -> {
                this.color = new Color(111, 163, 255);
                this.r = 4;
            }
            case 6 -> {
                this.color = new Color(255, 171, 75);
                this.r = 3;
            }
            case 7 -> {
                this.color = new Color(255, 103, 124);
                this.r = 3;
            }
            case 8 -> {
                this.color = new Color(101, 238, 170);
                this.r = 4;
            }
            case TYPE_AMMO -> {
                this.color = new Color(81, 177, 255);
                this.r = 5;
            }
            case TYPE_ARMOR -> {
                this.color = new Color(255, 205, 103);
                this.r = 5;
            }
            default -> throw new IllegalArgumentException("Неизвестный тип бонуса: " + type);
        }
        this.outerGlowColor = withAlpha(this.color, 24);
        this.innerGlowColor = withAlpha(this.color, 64);
        this.tokenBorderColor = withAlpha(this.color.brighter(), 245);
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

    /** Рисует бонус как светящийся модуль с отдельным символом его эффекта. */
    public void draw(Graphics2D g) {
        int centerX = (int) Math.round(this.x);
        int centerY = (int) Math.round(this.y);
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();

        g.setColor(this.outerGlowColor);
        g.fillOval(centerX - GLOW_RADIUS, centerY - GLOW_RADIUS, GLOW_RADIUS * 2, GLOW_RADIUS * 2);
        g.setColor(this.innerGlowColor);
        g.fillOval(centerX - TOKEN_RADIUS - 2, centerY - TOKEN_RADIUS - 2,
                (TOKEN_RADIUS + 2) * 2, (TOKEN_RADIUS + 2) * 2);

        for (int point = 0; point < TOKEN_OFFSET_X.length; point++) {
            this.tokenX[point] = centerX + TOKEN_OFFSET_X[point];
            this.tokenY[point] = centerY + TOKEN_OFFSET_Y[point];
        }
        g.setColor(TOKEN_FILL);
        g.fillPolygon(this.tokenX, this.tokenY, this.tokenX.length);
        g.setStroke(TOKEN_STROKE);
        g.setColor(this.tokenBorderColor);
        g.drawPolygon(this.tokenX, this.tokenY, this.tokenX.length);
        g.setColor(ICON_GLOW);
        g.drawLine(centerX - 3, centerY - 5, centerX + 2, centerY - 5);

        g.setStroke(ICON_STROKE);
        drawIcon(g, centerX, centerY);
        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    /** Рисует легко различимый символ: сердце, оружие, скорость, броню и другие эффекты. */
    private void drawIcon(Graphics2D g, int centerX, int centerY) {
        g.setColor(ICON_COLOR);
        switch (this.type) {
            case 1 -> {
                setIconPoints(centerX, centerY, HEART_OFFSET_X, HEART_OFFSET_Y);
                g.fillPolygon(this.iconX, this.iconY, 8);
            }
            case 2 -> {
                setIconPoints(centerX, centerY, ARROW_OFFSET_X, ARROW_OFFSET_Y);
                g.fillPolygon(this.iconX, this.iconY, 7);
            }
            case 3 -> {
                g.drawLine(centerX - 3, centerY + 3, centerX - 3, centerY - 3);
                g.drawLine(centerX + 3, centerY + 3, centerX + 3, centerY - 3);
                g.drawLine(centerX - 5, centerY - 1, centerX - 3, centerY - 3);
                g.drawLine(centerX - 1, centerY - 3, centerX + 1, centerY - 5);
                g.drawLine(centerX + 5, centerY - 1, centerX + 3, centerY - 3);
            }
            case 4 -> {
                g.drawLine(centerX - 4, centerY - 4, centerX + 4, centerY - 4);
                g.drawLine(centerX - 4, centerY + 4, centerX + 4, centerY + 4);
                g.drawLine(centerX - 3, centerY - 3, centerX + 3, centerY + 3);
                g.drawLine(centerX + 3, centerY - 3, centerX - 3, centerY + 3);
                g.fillOval(centerX - 1, centerY - 1, 3, 3);
            }
            case 5 -> {
                g.drawLine(centerX, centerY - 5, centerX, centerY + 5);
                g.drawLine(centerX - 5, centerY, centerX + 5, centerY);
                g.drawLine(centerX - 3, centerY - 3, centerX + 3, centerY + 3);
                g.drawLine(centerX + 3, centerY - 3, centerX - 3, centerY + 3);
                g.fillOval(centerX - 1, centerY - 1, 3, 3);
            }
            case 6 -> {
                g.drawLine(centerX - 4, centerY + 4, centerX + 4, centerY - 4);
                g.drawLine(centerX - 4, centerY - 4, centerX + 4, centerY + 4);
                g.fillOval(centerX - 2, centerY - 2, 4, 4);
            }
            case 7 -> {
                setIconPoints(centerX, centerY, BOLT_OFFSET_X, BOLT_OFFSET_Y);
                g.fillPolygon(this.iconX, this.iconY, 7);
            }
            case 8 -> {
                for (int offset = -3; offset <= 3; offset += 3) {
                    g.drawLine(centerX + offset - 1, centerY + 3,
                            centerX + offset + 1, centerY - 3);
                }
            }
            case TYPE_AMMO -> {
                g.fillRoundRect(centerX - 4, centerY - 2, 2, 6, 2, 2);
                g.fillRoundRect(centerX - 1, centerY - 4, 2, 8, 2, 2);
                g.fillRoundRect(centerX + 2, centerY - 2, 2, 6, 2, 2);
            }
            case TYPE_ARMOR -> {
                setIconPoints(centerX, centerY, SHIELD_OFFSET_X, SHIELD_OFFSET_Y);
                g.fillPolygon(this.iconX, this.iconY, 5);
                g.setColor(this.color);
                g.drawLine(centerX, centerY - 2, centerX, centerY + 2);
            }
            default -> throw new IllegalStateException("Неизвестный тип бонуса: " + this.type);
        }
    }

    /** Заполняет общий буфер точек, чтобы не создавать новые массивы в каждом кадре. */
    private void setIconPoints(int centerX, int centerY, int[] offsetX, int[] offsetY) {
        for (int point = 0; point < offsetX.length; point++) {
            this.iconX[point] = centerX + offsetX[point];
            this.iconY[point] = centerY + offsetY[point];
        }
    }

    /** Создаёт альфа-цвет для ореола, сохраняя исходный цвет бонуса для текста и эффектов. */
    private static Color withAlpha(Color source, int alpha) {
        return new Color(source.getRed(), source.getGreen(), source.getBlue(), alpha);
    }
}
