package com.mrtgames.core.effects;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Stroke;

/** Цветная всплывающая карточка с сообщением о подобранном бонусе. */
public final class Text {
    private static final int EDGE_PADDING = 8;

    private final double x;
    private final double y;
    private final long durationMillis;
    private final String message;
    private final Color color;
    private final long startedAtNanos;

    public Text(double x, double y, long durationMillis, String message) {
        this(x, y, durationMillis, message, Color.WHITE);
    }

    public Text(double x, double y, long durationMillis, String message, Color color) {
        this.x = x;
        this.y = y;
        this.durationMillis = Math.max(1L, durationMillis);
        this.message = message;
        this.color = color;
        this.startedAtNanos = System.nanoTime();
    }

    /** Проверяет, истекло ли время показа сообщения. */
    public boolean update() {
        return elapsedMillis() >= durationMillis;
    }

    /** Плавно поднимает и затухает подпись в цвете подобранного бонуса. */
    public void draw(Graphics2D g) {
        long elapsed = elapsedMillis();
        if (elapsed >= durationMillis) return;

        float progress = Math.min(1.0f, elapsed / (float) durationMillis);
        float fadeIn = Math.min(1.0f, elapsed / 110.0f);
        float fadeOut = Math.min(1.0f, (durationMillis - elapsed) / 360.0f);
        float alpha = fadeIn * fadeOut;
        float popScale = 1.0f + 0.14f * (1.0f - Math.min(1.0f, elapsed / 130.0f));
        Font font = UiTheme.BUTTON_FONT.deriveFont(UiTheme.BUTTON_FONT.getSize2D() * popScale);

        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        int textWidth = metrics.stringWidth(message);
        int boxWidth = textWidth + 26;
        int boxHeight = metrics.getHeight() + 12;
        int desiredCenterX = (int) Math.round(x);
        double rise = 34.0 * (1.0 - Math.pow(1.0 - progress, 2.0));
        int desiredCenterY = (int) Math.round(y - 28.0 - rise);
        int boxX = clamp(desiredCenterX - boxWidth / 2,
                EDGE_PADDING, GamePanel.WIDTH - EDGE_PADDING - boxWidth);
        int boxY = clamp(desiredCenterY - boxHeight / 2,
                EDGE_PADDING, GamePanel.HEIGHT - EDGE_PADDING - boxHeight);
        int textX = boxX + (boxWidth - textWidth) / 2;
        int baselineY = boxY + (boxHeight - metrics.getHeight()) / 2 + metrics.getAscent();

        g.setColor(withAlpha(new Color(0, 0, 0), Math.round(115.0f * alpha)));
        g.fillRoundRect(boxX + 2, boxY + 3, boxWidth, boxHeight, 16, 16);
        g.setColor(withAlpha(new Color(5, 15, 33), Math.round(226.0f * alpha)));
        g.fillRoundRect(boxX, boxY, boxWidth, boxHeight, 16, 16);
        g.setStroke(new BasicStroke(1.3f));
        g.setColor(withAlpha(color, Math.round(215.0f * alpha)));
        g.drawRoundRect(boxX, boxY, boxWidth - 1, boxHeight - 1, 16, 16);

        g.setColor(withAlpha(new Color(0, 0, 0), Math.round(190.0f * alpha)));
        g.drawString(message, textX + 1, baselineY + 1);
        g.setColor(withAlpha(color.brighter(), Math.round(255.0f * alpha)));
        g.drawString(message, textX, baselineY);

        g.setFont(oldFont);
        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    private long elapsedMillis() {
        return Math.max(0L, (System.nanoTime() - startedAtNanos) / 1_000_000L);
    }

    /** Ограничивает карточку игровым полем с учётом её фактического размера. */
    private static int clamp(int value, int minimum, int maximum) {
        if (maximum < minimum) return minimum;
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static Color withAlpha(Color source, int alpha) {
        return new Color(source.getRed(), source.getGreen(), source.getBlue(), Math.max(0, Math.min(255, alpha)));
    }
}
