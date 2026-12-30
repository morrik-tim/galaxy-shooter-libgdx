package com.mrtgames.core.effects;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.simulation.CombatClock;

import com.mrtgames.core.util.ColorPalette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;

/** Короткий цветной импульс и разлетающиеся частицы при сборе бонуса. */
public final class PickupEffect {
    private static final long DURATION_NANOS = 520_000_000L;
    private static final int PARTICLE_COUNT = 8;
    private static final BasicStroke INNER_RING_STROKE = new BasicStroke(1.1f);
    private static final BasicStroke[] OUTER_RING_STROKES = createOuterRingStrokes();
    private static final double[] PARTICLE_DIRECTIONS_X = createParticleDirectionsX();
    private static final double[] PARTICLE_DIRECTIONS_Y = createParticleDirectionsY();

    private double x;
    private final double y;
    private final Color color;
    private final Color brightColor;
    private final long startedAtNanos;

    public PickupEffect(double x, double y, Color color) {
        this.x = x;
        this.y = y;
        this.color = color;
        this.brightColor = color.brighter();
        this.startedAtNanos = CombatClock.nanos();
    }

    /** Удаляет эффект после завершения анимации. */
    public boolean update() {
        return CombatClock.nanos() - startedAtNanos >= DURATION_NANOS;
    }

    /** Рисует расширяющиеся кольца и цветные искры, не меняя состояние Graphics2D. */
    public boolean submit(ShipAtlas atlas, Graphics2D unused) {
        return submitAt(atlas,x,y,color,brightColor,progress());
    }

    public double centerX() { return x; }
    public double centerY() { return y; }
    public int rgb() { return color.getRGB(); }
    public double progress() {
        return Math.min(1, Math.max(0, (CombatClock.nanos()-startedAtNanos)/(double)DURATION_NANOS));
    }

    public static void drawRemote(ShipAtlas atlas,double x,double y,int rgb,double progress) {
        Color color=new Color(rgb);
        submitAt(atlas,x,y,color,color.brighter(),progress);
    }

    private static boolean submitAt(ShipAtlas atlas,double x,double y,Color color,Color brightColor,double t) {
        double ease = t*(2-t);
        var fx = atlas.effects().at(x,y,1,0,1);
        if (t < .22) fx.dot(0,0,10,Color.WHITE,100*(1-t/.22)/255);
        fx.ring(6+24*ease,2.2-1.2*t,color,210*(1-t)/255);
        if (fx.detail()!=Detail.LOW) fx.ring(4+12*ease,1.1,brightColor,105*(1-t)/255);
        int count=fx.detail().particles;
        for (int n=0; n<count; n++) {
            int i=n*PARTICLE_COUNT/count;
            double dx=PARTICLE_DIRECTIONS_X[i]*(7+29*ease), dy=PARTICLE_DIRECTIONS_Y[i]*(7+29*ease);
            if (fx.detail()==Detail.HIGH) fx.dot(dx,dy,8,brightColor,72*(1-t)/255);
            fx.dot(dx,dy,4,color,220*(1-t)/255);
        }
        return true;
    }

    public void draw(Graphics2D g) {
        double progress = Math.min(1.0, Math.max(0.0,
                (CombatClock.nanos() - startedAtNanos) / (double) DURATION_NANOS));
        float fade = (float) (1.0 - progress);
        double remaining = 1.0 - progress;
        double easedProgress = 1.0 - remaining * remaining;
        int centerX = (int) Math.round(x);
        int centerY = (int) Math.round(y);
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();

        int flashAlpha = Math.max(0, (int) Math.round(100.0 * (1.0 - progress / 0.22)));
        if (flashAlpha > 0) {
            g.setColor(ColorPalette.withAlpha(Color.WHITE, flashAlpha));
            g.fillOval(centerX - 5, centerY - 5, 10, 10);
        }

        int ringRadius = 6 + (int) Math.round(24.0 * easedProgress);
        int strokeIndex = Math.min(OUTER_RING_STROKES.length - 1,
                (int) (progress * OUTER_RING_STROKES.length));
        g.setStroke(OUTER_RING_STROKES[strokeIndex]);
        g.setColor(ColorPalette.withAlpha(color, Math.round(210.0f * fade)));
        g.drawOval(centerX - ringRadius, centerY - ringRadius, ringRadius * 2, ringRadius * 2);

        int innerRadius = 4 + (int) Math.round(12.0 * easedProgress);
        g.setStroke(INNER_RING_STROKE);
        g.setColor(ColorPalette.withAlpha(brightColor, Math.round(105.0f * fade)));
        g.drawOval(centerX - innerRadius, centerY - innerRadius, innerRadius * 2, innerRadius * 2);

        for (int particle = 0; particle < PARTICLE_COUNT; particle++) {
            double distance = 7.0 + 29.0 * easedProgress;
            int particleX = (int) Math.round(centerX + PARTICLE_DIRECTIONS_X[particle] * distance);
            int particleY = (int) Math.round(centerY + PARTICLE_DIRECTIONS_Y[particle] * distance);
            int glowAlpha = Math.round(72.0f * fade);
            int coreAlpha = Math.round(220.0f * fade);
            g.setColor(ColorPalette.withAlpha(brightColor, glowAlpha));
            g.fillOval(particleX - 4, particleY - 4, 8, 8);
            g.setColor(ColorPalette.withAlpha(color, coreAlpha));
            g.fillOval(particleX - 2, particleY - 2, 4, 4);
        }

        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    private static BasicStroke[] createOuterRingStrokes() {
        BasicStroke[] strokes = new BasicStroke[16];
        for (int index = 0; index < strokes.length; index++) {
            float progress = index / (float) (strokes.length - 1);
            strokes[index] = new BasicStroke(2.2f - progress * 1.2f,
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        }
        return strokes;
    }

    private static double[] createParticleDirectionsX() {
        double[] directions = new double[PARTICLE_COUNT];
        for (int particle = 0; particle < PARTICLE_COUNT; particle++) {
            double angle = Math.PI * 2.0 * particle / PARTICLE_COUNT + Math.PI / 8.0;
            directions[particle] = Math.cos(angle);
        }
        return directions;
    }

    private static double[] createParticleDirectionsY() {
        double[] directions = new double[PARTICLE_COUNT];
        for (int particle = 0; particle < PARTICLE_COUNT; particle++) {
            double angle = Math.PI * 2.0 * particle / PARTICLE_COUNT + Math.PI / 8.0;
            directions[particle] = Math.sin(angle);
        }
        return directions;
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        x *= ratio;
    }
}
