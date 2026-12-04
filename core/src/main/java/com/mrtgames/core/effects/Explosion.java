package com.mrtgames.core.effects;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;

/** Кольцевая вспышка, которая постепенно расширяется и удаляется по достижении максимального радиуса. */
public class Explosion {
    private static final Color EXPLOSION_COLOR = new Color(255, 150, 150, 128);
    private static final BasicStroke EXPLOSION_STROKE = new BasicStroke(3.0f);
    private static final BasicStroke NORMAL_STROKE = new BasicStroke(1.0f);

    private final double x;
    private final double y;
    private int r;
    private final int maxRadius;

    public Explosion(double x, double y, int r, int max) {
        this.x = x;
        this.y = y;
        this.r = r;
        this.maxRadius = max;
    }

    /** Увеличивает радиус эффекта; true означает, что анимация завершилась. */
    public boolean update() {
        this.r += 2;
        return this.r >= this.maxRadius;
    }

    public void draw(Graphics2D g) {
        g.setColor(EXPLOSION_COLOR);
        g.setStroke(EXPLOSION_STROKE);
        g.drawOval((int)(this.x - (double)this.r), (int)(this.y - (double)this.r), 2 * this.r, 2 * this.r);
        g.setStroke(NORMAL_STROKE);
    }
}
