package com.mrtgames.core.effects;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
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

    /** Восстанавливаем кольцо из снимка сразу на нужном такте, без повторного проигрывания. */
    public static Explosion fromSnapshot(double x,double y,int radius,int limit,int age) {
        var ring=new Explosion(x,y,radius-2*age,limit);
        ring.r=radius;
        return ring;
    }

    public double centerX() { return x; }
    public double centerY() { return y; }
    public int sourceId() { return 0; }
    public int age() { return (r-initialRadius)/2; }
    public int limit() { return maxRadius; }
    public int radius() { return r; }

    /** Увеличивает радиус эффекта. Возвращает true при завершении анимации. */
    public boolean update() {
        this.r += 2;
        return this.r >= this.maxRadius;
    }

    public boolean submit(ShipAtlas atlas, Graphics2D unused) {
        float life = (maxRadius-r)/(float)Math.max(1,maxRadius-initialRadius);
        atlas.flash(x,y,maxRadius,life);
        var fx = atlas.effects().at(x,y,1,0,Math.max(0,Math.min(1,life)));
        if (atlas.detail() == Detail.LOW) {
            fx.ring(r,1.5,UiTheme.GOLD,1);
            return true;
        }
        int segments = atlas.detail() == Detail.HIGH ? 4 : 2;
        double span = Math.toRadians(24.0 / segments);
        for (int i=0; i<8; i++) {
            double a = i*Math.PI/4;
            fx.line(r*Math.cos(a),r*Math.sin(a),5,1.5,i*45,UiTheme.TEXT,1);
            // Короткие сегменты образуют прерывистый фронт взрыва.
            for (int j=0; j<segments; j++) {
                double b = a-span*(j+.5);
                fx.line(r*Math.cos(b),r*Math.sin(b),r*span+.6,1.5,Math.toDegrees(b)+90,UiTheme.GOLD,1);
            }
        }
        return true;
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
