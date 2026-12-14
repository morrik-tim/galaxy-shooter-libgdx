package com.mrtgames.core.effects;

import com.mrtgames.core.simulation.CombatClock;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.util.ColorPalette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Stroke;

/** Цветная всплывающая карточка с сообщением о подобранном бонусе. */
public final class Text {
    private static final int EDGE_PADDING = 8;
    private static final int POP_FONT_STEPS = 16;
    private static final Font[] POP_FONTS = createPopFonts();
    private static final BasicStroke OUTLINE_STROKE = new BasicStroke(1.3f);
    private static final Color SHADOW_COLOR = Color.BLACK;
    private static final Color CARD_COLOR = new Color(5, 15, 33);

    private double x;
    private final double y;
    private final long durationMillis;
    private final String message;
    private final Color color;
    private final Color brightColor;
    private final long startedAtNanos;

    public Text(double x, double y, long durationMillis, String message, Color color) {
        this.x = x;
        this.y = y;
        this.durationMillis = Math.max(1L, durationMillis);
        this.message = message;
        this.color = color;
        this.brightColor = color.brighter();
        this.startedAtNanos = CombatClock.nanos();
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
        float popProgress = 1.0f - Math.min(1.0f, elapsed / 130.0f);
        int fontIndex = Math.round(popProgress * POP_FONT_STEPS);
        Font font = POP_FONTS[fontIndex];

        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        int textWidth = metrics.stringWidth(message);
        int boxWidth = textWidth + 26;
        int boxHeight = metrics.getHeight() + 12;
        int desiredCenterX = (int) Math.round(x);
        double remaining = 1.0 - progress;
        double rise = 34.0 * (1.0 - remaining * remaining);
        int desiredCenterY = (int) Math.round(y - 28.0 - rise);
        int boxX = clamp(desiredCenterX - boxWidth / 2,
		        GamePanel.fieldWidth() - EDGE_PADDING - boxWidth);
        int boxY = clamp(desiredCenterY - boxHeight / 2,
		        GamePanel.HEIGHT - EDGE_PADDING - boxHeight);
        int textX = boxX + (boxWidth - textWidth) / 2;
        int baselineY = boxY + (boxHeight - metrics.getHeight()) / 2 + metrics.getAscent();

        g.setColor(withAlpha(SHADOW_COLOR, Math.round(115.0f * alpha)));
        g.fillRoundRect(boxX + 2, boxY + 3, boxWidth, boxHeight, 16, 16);
        g.setColor(withAlpha(CARD_COLOR, Math.round(226.0f * alpha)));
        g.fillRoundRect(boxX, boxY, boxWidth, boxHeight, 16, 16);
        g.setStroke(OUTLINE_STROKE);
        g.setColor(withAlpha(color, Math.round(215.0f * alpha)));
        g.drawRoundRect(boxX, boxY, boxWidth - 1, boxHeight - 1, 16, 16);

        g.setColor(withAlpha(SHADOW_COLOR, Math.round(190.0f * alpha)));
        g.drawString(message, textX + 1, baselineY + 1);
        g.setColor(withAlpha(brightColor, Math.round(255.0f * alpha)));
        g.drawString(message, textX, baselineY);

        g.setFont(oldFont);
        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    private long elapsedMillis() {
        return Math.max(0L, (CombatClock.nanos() - startedAtNanos) / 1_000_000L);
    }

    /** Ограничивает карточку игровым полем с учётом её фактического размера. */
    private static int clamp(int value, int maximum) {
        if (maximum < Text.EDGE_PADDING) return Text.EDGE_PADDING;
        return Math.max(Text.EDGE_PADDING, Math.min(maximum, value));
    }

    private static Color withAlpha(Color source, int alpha) {
        return ColorPalette.withAlpha(source, alpha);
    }

    private static Font[] createPopFonts() {
        Font[] fonts = new Font[POP_FONT_STEPS + 1];
        for (int step = 0; step < fonts.length; step++) {
            float scale = 1.0f + 0.14f * step / POP_FONT_STEPS;
            fonts[step] = UiTheme.BUTTON_FONT.deriveFont(UiTheme.BUTTON_FONT.getSize2D() * scale);
        }
        return fonts;
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        x *= ratio;
    }
}
