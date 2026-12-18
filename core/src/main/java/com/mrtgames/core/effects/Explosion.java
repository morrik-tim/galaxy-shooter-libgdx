package com.mrtgames.core.effects;

import com.mrtgames.core.ui.UiTheme;
import java.awt.BasicStroke;
import java.awt.Graphics2D;

/** Кольцевая вспышка, которая постепенно расширяется и удаляется по достижении максимального радиуса. */
public class Explosion {
    private static final BasicStroke RIM = new BasicStroke(1.5f);
    private final int initialRadius;
    protected double x;
    protected final double y;
    private int r;
    private final int maxRadius;

    public Explosion(double x, double y, int r, int max) {
        this.x = x;
        this.y = y;
        this.r = r;
        this.initialRadius = r;
        this.maxRadius = max;
    }

    /** Увеличивает радиус эффекта; true означает, что анимация завершилась. */
    public boolean update() {
        this.r += 2;
        return this.r >= this.maxRadius;
    }

    public void draw(Graphics2D g) {
        float life = (maxRadius - r) / (float) Math.max(1, maxRadius - initialRadius);
        Graphics2D fx = (Graphics2D) g.create();
        fx.translate(x, y);
        fx.setComposite(java.awt.AlphaComposite.SrcOver.derive(Math.max(0f, Math.min(1f, life))));
        fx.setStroke(RIM);
        fx.setColor(UiTheme.GOLD);
        for (int i = 0; i < 8; i++) {
            fx.drawArc(-r, -r, 2 * r, 2 * r, 45 * i, 24);
            fx.setColor(UiTheme.TEXT);
            fx.drawLine(r - 2, 0, r + 2, 0);
            fx.rotate(Math.PI / 4);
            fx.setColor(UiTheme.GOLD);
        }
        fx.dispose();
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        x *= ratio;
    }
}
