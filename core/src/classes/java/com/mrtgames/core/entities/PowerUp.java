package com.mrtgames.core.entities;

import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.rendering.sprites.CombatFx;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.util.SplittableRandom;

/** Плавающий бонус; его тип определяет эффект и внешний вид, а три попадания уничтожают его. */
public class PowerUp {
    public static final int TYPE_AMMO = 9;
    public static final int TYPE_ARMOR = 10;
    public static final int TYPE_MISSILE = 16;
    public static final int TYPE_SCRAP = 15;
    private static final int TOKEN_RADIUS = 9;
    private static final int GLOW_RADIUS = 13;
    private static final double FLOAT_MARGIN = GLOW_RADIUS + 3.0;
    private static final double FLOAT_AMPLITUDE_X = 2.2;
    private static final double FLOAT_AMPLITUDE_Y = 3.0;
    private static final double FLOAT_PHASE_STEP = 0.045;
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
    private static final BasicStroke HIT_FLASH_STROKE = new BasicStroke(1.7f);
    private static final Color TOKEN_FILL = new Color(4, 17, 38, 238);
    private static final Color ICON_COLOR = UiTheme.TEXT;
    private static final Color ICON_GLOW = new Color(176, 230, 255, 115);
    private static final Color HIT_FLASH_COLOR = new Color(255, 255, 255, 220);
    private static final Color ACTIVE_HIT_PIP = new Color(232, 247, 255, 245);
    private static final Color SPENT_HIT_PIP = new Color(61, 79, 101, 225);

    private double x;
    private double y;
    private boolean placementPending;

    /** Добыча размещается в свободной точке. Уже размещённые жетоны сохраняют координаты. */
    public static PowerUp drop(int type,double x,double y) {
        var item=new PowerUp(type,x,y);
        item.placementPending=true;
        return item;
    }

    public boolean needsPlacement() { return placementPending; }

    public void place(double px,double py) {
        placementPending=false;
        double nextX=clamp(anchorX+px-x,GamePanel.fieldWidth());
        double nextY=clamp(anchorY+py-y,GamePanel.HEIGHT);
        x+=nextX-anchorX;
        y+=nextY-anchorY;
        anchorX=nextX;
        anchorY=nextY;
    }

    private double anchorX;
    private double anchorY;
    private double floatPhase;
    private final int r;
    private final int type;
    private int hitsTaken;
    private int hitFlashSteps;
    private final Color color;
    private final Color outerGlowColor;
    private final Color innerGlowColor;
    private final Color tokenBorderColor;
    private final int[] tokenX = new int[TOKEN_OFFSET_X.length];
    private final int[] tokenY = new int[TOKEN_OFFSET_Y.length];
    private final int[] iconX = new int[8];
    private final int[] iconY = new int[8];
    private boolean collected;
    private boolean destroyed;

    public PowerUp(int type, double x, double y) {
        if (type < 1 || type > TYPE_MISSILE) {
            throw new IllegalArgumentException("Неизвестный тип бонуса: " + type);
        }
        this.type = type;
        // Даже если враг был уничтожен у края, бонус остаётся видимым и доступным на поле.
        this.anchorX = clamp(x, GamePanel.fieldWidth());
        this.anchorY = clamp(y, GamePanel.HEIGHT);
        this.x = this.anchorX;
        this.y = this.anchorY;
        // Координаты участвуют в столкновениях. Фаза не зависит от порядка подготовки иконок.
        long key = Double.doubleToLongBits(x) ^ Long.rotateLeft(Double.doubleToLongBits(y), 23) ^ type;
        this.floatPhase = new SplittableRandom(key).nextDouble(Math.PI * 2.0);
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
                this.color = UiTheme.GOLD;
                this.r = 5;
            }
            case TYPE_MISSILE -> { this.color = UiTheme.DANGER; this.r = 5; }
            case TYPE_SCRAP -> {
                this.color = Perk.SALVAGE.color;
                this.r = 4;
            }
            case 11, 12, 13, 14 -> {
                this.color = Perk.fromToken(type).color;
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

    /** Радиус видимого жетона, по которому должна попадать пуля. */
    public double getBulletHitRadius() {
        return TOKEN_RADIUS;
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

    /** Учитывает попадание одной пули и возвращает true, если это был третий удар. */
    public boolean hitByBullet() {
        if (this.collected || this.destroyed) return false;
        this.hitsTaken++;
        this.hitFlashSteps = 7;
        if (this.hitsTaken >= 3) {
            this.destroyed = true;
            return true;
        }
        return false;
    }

    public boolean isDestroyed() {
        return this.destroyed;
    }

    /** Сообщает симуляции, что бонус собран или уничтожен и его можно удалить. */
    public boolean shouldRemove() {
        return this.collected || this.destroyed;
    }

    /** Магнит смещает центр покачивания только у ближайших бонусов. */
    public void attract(int px, int py, int strength) {
        attract(px, py, strength, false);
    }

    public void attract(int px, int py, int strength, boolean doublePull) {
        attract(px, py, strength, doublePull, false);
    }

    public void attract(int px, int py, int strength, boolean doublePull, boolean mastered) {
        if (strength == 0) return;
        double distance = Math.hypot(px - anchorX, py - anchorY);
        if (distance > (mastered ? 220 : Math.min(160, 60 + 20 * strength))) return;
        double step = Math.min(1, (doublePull ? 5 : 2.5) / Math.max(1, distance));
        anchorX += (px - anchorX) * step;
        anchorY += (py - anchorY) * step;
    }

    public void update() {
        if (this.collected || this.destroyed) return;
        this.floatPhase += FLOAT_PHASE_STEP;
        this.x = this.anchorX + Math.cos(this.floatPhase * 0.72) * FLOAT_AMPLITUDE_X;
        this.y = this.anchorY + Math.sin(this.floatPhase) * FLOAT_AMPLITUDE_Y;
        if (this.hitFlashSteps > 0) this.hitFlashSteps--;
    }

    /** Рисует бонус как светящийся модуль с отдельным символом его эффекта. */
    // Для каждого типа достаточно целого жетона и двух состояний после попаданий.
    private static final java.awt.image.BufferedImage[][] TOKENS = new java.awt.image.BufferedImage[TYPE_MISSILE][3];

    public boolean submit(ShipAtlas atlas, Graphics2D unused) {
        int damage = Math.min(2, hitsTaken);
        var row = TOKENS[type - 1];
        if (row[damage] == null) {
            var token = new PowerUp(type, 16, 16);
            token.hitsTaken = damage;
            row[damage] = CombatFx.bake(128, brush -> {
                brush.scale(4,4);
                token.drawAt(brush, 0, 0);
            });
        }
        if (!atlas.submit(row[damage], x, y, 16, 0, 1)) return false;
        if (hitFlashSteps > 0) atlas.effects().at(x,y,1,0,1).ring(14,1.7,Color.WHITE,.86);
        return true;
    }

    public void draw(Graphics2D g) {
        drawAt(g, (int) Math.round(x), (int) Math.round(y));
    }

    /** Центр спрайта в атласе не зависит от отступов и размеров игровой арены. */
    private void drawAt(Graphics2D g, int centerX, int centerY) {
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();

        g.setColor(this.outerGlowColor);
        g.fillOval(centerX - GLOW_RADIUS, centerY - GLOW_RADIUS, GLOW_RADIUS * 2, GLOW_RADIUS * 2);
        g.setColor(this.innerGlowColor);
        g.fillOval(centerX - TOKEN_RADIUS - 2, centerY - TOKEN_RADIUS - 2,
                (TOKEN_RADIUS + 2) * 2, (TOKEN_RADIUS + 2) * 2);
        if (this.hitFlashSteps > 0) {
            g.setStroke(HIT_FLASH_STROKE);
            g.setColor(HIT_FLASH_COLOR);
            g.drawOval(centerX - GLOW_RADIUS - 1, centerY - GLOW_RADIUS - 1,
                    (GLOW_RADIUS + 1) * 2, (GLOW_RADIUS + 1) * 2);
        }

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
        if (this.hitsTaken > 0) drawHitPips(g, centerX, centerY);
        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    /** После первого попадания показывает три метки прочности, гаснущие от каждого выстрела. */
    private void drawHitPips(Graphics2D g, int centerX, int centerY) {
        for (int pip = 0; pip < 3; pip++) {
            g.setColor(pip < 3 - this.hitsTaken ? ACTIVE_HIT_PIP : SPENT_HIT_PIP);
            g.fillRoundRect(centerX - 4 + pip * 4, centerY + 10, 3, 2, 1, 1);
        }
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
            case 11 -> {
                g.drawLine(centerX, centerY - 5, centerX, centerY + 5);
                for (int dy = -2; dy <= 2; dy += 4)
                    g.drawLine(centerX - 4, centerY + dy, centerX + 4, centerY + dy);
            }
            case 12 -> {
                g.drawLine(centerX - 4, centerY + 4, centerX, centerY - 3);
                g.drawLine(centerX, centerY - 3, centerX + 4, centerY + 4);
                g.drawLine(centerX - 4, centerY - 5, centerX + 4, centerY - 5);
            }
            case TYPE_MISSILE -> g.fillPolygon(new int[]{centerX,centerX-4,centerX+4},new int[]{centerY-6,centerY+4,centerY+4},3);
            case 13, TYPE_SCRAP -> {
                g.fillRect(centerX - 4, centerY - 1, 9, 3);
                g.fillRect(centerX - 1, centerY - 4, 3, 9);
                if (type != TYPE_SCRAP) g.drawOval(centerX - 5, centerY - 5, 10, 10);
            }
            case 14 -> {
                g.drawOval(centerX - 5, centerY - 5, 10, 10);
                g.drawOval(centerX - 2, centerY - 2, 4, 4);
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

    private static double clamp(double value, double extent) {
        double margin = Math.max(FLOAT_MARGIN, Player.pickupMargin());
        return Math.max(margin, Math.min(extent - margin, value));
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        double next = clamp(anchorX * ratio, GamePanel.fieldWidth());
        x += next - anchorX;
        anchorX = next;
        // Масштаб корабля меняется по обеим осям даже при постоянной высоте поля.
        double nextY = clamp(anchorY, GamePanel.HEIGHT);
        y += nextY - anchorY;
        anchorY = nextY;
    }
}
