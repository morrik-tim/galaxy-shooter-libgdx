package com.mrtgames.core.effects;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;

/** Короткий цветной импульс и разлетающиеся частицы при сборе бонуса. */
public final class PickupEffect {
    private static final long DURATION_NANOS = 520_000_000L;
    private static final int PARTICLE_COUNT = 8;

    private final double x;
    private final double y;
    private final Color color;
    private final long startedAtNanos;

    public PickupEffect(double x, double y, Color color) {
        this.x = x;
        this.y = y;
        this.color = color;
        this.startedAtNanos = System.nanoTime();
    }

    /** Удаляет эффект после завершения анимации. */
    public boolean update() {
        return System.nanoTime() - startedAtNanos >= DURATION_NANOS;
    }

    /** Рисует расширяющиеся кольца и цветные искры, не меняя состояние Graphics2D. */
    public void draw(Graphics2D g) {
        double progress = Math.min(1.0, Math.max(0.0,
                (System.nanoTime() - startedAtNanos) / (double) DURATION_NANOS));
        float fade = (float) (1.0 - progress);
        double easedProgress = 1.0 - Math.pow(1.0 - progress, 2.0);
        int centerX = (int) Math.round(x);
        int centerY = (int) Math.round(y);
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();

        int flashAlpha = Math.max(0, (int) Math.round(100.0 * (1.0 - progress / 0.22)));
        if (flashAlpha > 0) {
            g.setColor(withAlpha(Color.WHITE, flashAlpha));
            g.fillOval(centerX - 5, centerY - 5, 10, 10);
        }

        int ringRadius = 6 + (int) Math.round(24.0 * easedProgress);
        g.setStroke(new BasicStroke(2.2f - (float) progress * 1.2f,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(withAlpha(color, Math.round(210.0f * fade)));
        g.drawOval(centerX - ringRadius, centerY - ringRadius, ringRadius * 2, ringRadius * 2);

        int innerRadius = 4 + (int) Math.round(12.0 * easedProgress);
        g.setStroke(new BasicStroke(1.1f));
        g.setColor(withAlpha(color.brighter(), Math.round(105.0f * fade)));
        g.drawOval(centerX - innerRadius, centerY - innerRadius, innerRadius * 2, innerRadius * 2);

        for (int particle = 0; particle < PARTICLE_COUNT; particle++) {
            double angle = Math.PI * 2.0 * particle / PARTICLE_COUNT + Math.PI / 8.0;
            double distance = 7.0 + 29.0 * easedProgress;
            int particleX = (int) Math.round(centerX + Math.cos(angle) * distance);
            int particleY = (int) Math.round(centerY + Math.sin(angle) * distance);
            int glowAlpha = Math.round(72.0f * fade);
            int coreAlpha = Math.round(220.0f * fade);
            g.setColor(withAlpha(color.brighter(), glowAlpha));
            g.fillOval(particleX - 4, particleY - 4, 8, 8);
            g.setColor(withAlpha(color, coreAlpha));
            g.fillOval(particleX - 2, particleY - 2, 4, 4);
        }

        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    private static Color withAlpha(Color source, int alpha) {
        return new Color(source.getRed(), source.getGreen(), source.getBlue(), Math.max(0, Math.min(255, alpha)));
    }
}
