package com.mrtgames.core.ui;

import com.mrtgames.core.util.ColorPalette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Paint;
import java.awt.Stroke;
import java.io.IOException;
import java.io.InputStream;

/** Общие цвета, шрифты и примитивы интерфейса игры. */
public final class UiTheme {
    public static final Color TEXT = new Color(236, 245, 255);
    public static final Color MUTED = new Color(178, 199, 222);
    public static final Color CYAN = new Color(79, 225, 255);
    public static final Color BLUE = new Color(73, 139, 255);
    public static final Color GOLD = new Color(255, 205, 103);
    public static final Color DANGER = new Color(255, 113, 142);
    private static final Color PANEL_SHADOW = ColorPalette.withAlpha(new Color(0, 5, 18), 110);
    private static final Color PANEL_GRADIENT_TOP = ColorPalette.withAlpha(new Color(7, 22, 48), 232);
    private static final Color PANEL_GRADIENT_BOTTOM = ColorPalette.withAlpha(new Color(4, 12, 31), 218);
    private static final Color PANEL_BORDER = ColorPalette.withAlpha(new Color(100, 191, 255), 105);
    private static final Color BADGE_BACKGROUND = ColorPalette.withAlpha(new Color(30, 96, 142), 175);
    private static final Color BADGE_BORDER = ColorPalette.withAlpha(new Color(87, 218, 255), 145);
    private static final Color STAT_BACKGROUND = ColorPalette.withAlpha(new Color(8, 24, 49), 205);
    private static final Color BUTTON_SHADOW = ColorPalette.withAlpha(new Color(0, 4, 16), 105);
    private static final Color BUTTON_PRIMARY_TOP = ColorPalette.withAlpha(new Color(55, 202, 235), 250);
    private static final Color BUTTON_PRIMARY_TOP_HOVER = new Color(109, 245, 255);
    private static final Color BUTTON_PRIMARY_BOTTOM = ColorPalette.withAlpha(new Color(38, 121, 218), 250);
    private static final Color BUTTON_PRIMARY_BOTTOM_HOVER = new Color(65, 155, 248);
    private static final Color BUTTON_SECONDARY_TOP = ColorPalette.withAlpha(new Color(11, 30, 56), 230);
    private static final Color BUTTON_SECONDARY_TOP_HOVER = ColorPalette.withAlpha(new Color(30, 76, 117), 245);
    private static final Color BUTTON_SECONDARY_BOTTOM = ColorPalette.withAlpha(new Color(7, 19, 39), 230);
    private static final Color BUTTON_SECONDARY_BOTTOM_HOVER = ColorPalette.withAlpha(new Color(18, 50, 84), 245);
    private static final Color BUTTON_PRIMARY_BORDER = ColorPalette.withAlpha(new Color(136, 239, 255), 230);
    private static final Color BUTTON_SECONDARY_BORDER = ColorPalette.withAlpha(new Color(101, 193, 255), 150);
    private static final Color BUTTON_PRIMARY_TEXT = new Color(3, 24, 45);
    private static final Color PROGRESS_BACKGROUND = ColorPalette.withAlpha(new Color(8, 17, 35), 220);
    private static final BasicStroke PANEL_STROKE = new BasicStroke(1.3f);
    private static final BasicStroke BUTTON_STROKE = new BasicStroke(1.4f);
    private static final String FONT_PATH = "/com/mrtGames/res/fonts/";
    private static final Font DISPLAY_FACE = loadBundledFont("Rajdhani-Bold.ttf", true);
    private static final Font UI_FACE = loadBundledFont("Rajdhani-SemiBold.ttf", true);
    private static final Font BODY_FACE = loadBundledFont("Rajdhani-Medium.ttf", false);
    public static final Font TITLE_FONT = DISPLAY_FACE.deriveFont(36f);
    public static final Font BUTTON_FONT = UI_FACE.deriveFont(20f);
    public static final Font LABEL_FONT = UI_FACE.deriveFont(14f);
    public static final Font VALUE_FONT = DISPLAY_FACE.deriveFont(26f);
    public static final Font BODY_FONT = BODY_FACE.deriveFont(16f);
    public static final Font SMALL_FONT = BODY_FACE.deriveFont(14f);

    private UiTheme() {
    }

    /** Загружает шрифт из ресурсов игры и оставляет системный шрифт как запасной вариант. */
    private static Font loadBundledFont(String fileName, boolean boldFallback) {
        try (InputStream input = UiTheme.class.getResourceAsStream(FONT_PATH + fileName)) {
            if (input == null) {
                throw new IOException("Файл шрифта не найден: " + FONT_PATH + fileName);
            }
            return Font.createFont(Font.TRUETYPE_FONT, input);
        } catch (FontFormatException | IOException exception) {
            System.err.println("Не удалось загрузить игровой шрифт " + fileName + ": " + exception.getMessage());
            return new Font(Font.SANS_SERIF, boldFallback ? Font.BOLD : Font.PLAIN, 1);
        }
    }

    /** Проверяет наведение на прямоугольную кнопку по её центру и размеру. */
    public static boolean contains(int pointerX, int pointerY, int centerX, int centerY, int width, int height) {
        return pointerX >= centerX - width / 2 && pointerX <= centerX + width / 2
                && pointerY >= centerY - height / 2 && pointerY <= centerY + height / 2;
    }

    /** Рисует полупрозрачную карточку с мягким градиентом и тонкой рамкой. */
    public static void drawPanel(UiCanvas g, int centerX, int centerY, int width, int height) {
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        Paint oldPaint = g.getPaint();
        Stroke oldStroke = g.getStroke();
        g.setColor(PANEL_SHADOW);
        g.fillRoundRect(x, y + 5, width, height, 26, 26);
        g.setPaint(new GradientPaint(x, y, PANEL_GRADIENT_TOP, x, y + height, PANEL_GRADIENT_BOTTOM));
        g.fillRoundRect(x, y, width, height, 26, 26);
        g.setStroke(PANEL_STROKE);
        g.setColor(PANEL_BORDER);
        g.drawRoundRect(x, y, width - 1, height - 1, 26, 26);
        g.setPaint(oldPaint);
        g.setStroke(oldStroke);
    }

    /** Рисует заголовок с небольшим цветным свечением. */
    public static void drawTitle(UiCanvas g, String title, int centerX, int baselineY, Color accent) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        g.setFont(TITLE_FONT);
        drawCenteredText(g, title, centerX, baselineY + 2, TITLE_FONT, ColorPalette.withAlpha(accent, 90));
        drawCenteredText(g, title, centerX, baselineY, TITLE_FONT, TEXT);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует строку с выравниванием по горизонтальному центру. */
    // Rajdhani не содержит кириллицы. Для измерения и отрисовки выбираем один шрифт.
    private static final java.util.Map<Font, Font> CYRILLIC = new java.util.HashMap<>();
    public static Font face(Font font, String text) {
        if (font.canDisplayUpTo(text) < 0) return font;
        return CYRILLIC.computeIfAbsent(font, f -> new Font(Font.SANS_SERIF,
                f == TITLE_FONT || f == BUTTON_FONT || f == VALUE_FONT ? Font.BOLD : Font.PLAIN, 1)
                .deriveFont(f.getSize2D() * .82f));
    }

    public static void drawCenteredText(UiCanvas g, String text, int centerX, int baselineY, Font font, Color color) {
        drawFitted(g,text,centerX,baselineY,font,color,centerX == 200 ? 320 : 360);
    }

    /** Для длинного перевода уменьшаем только конкретную строку в пределах её колонки. */
    public static void drawFitted(UiCanvas g, String text, int centerX, int baselineY, Font font, Color color, int width) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Font actual = face(font,text);
        int pixels = g.getFontMetrics(actual).stringWidth(text);
        if (pixels > width) actual = actual.deriveFont(actual.getSize2D() * width / pixels);
        g.setFont(actual);
        g.setColor(color);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, centerX - metrics.stringWidth(text) / 2, baselineY);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует небольшую капсулу для версии или подсказки. */
    public static void drawBadge(UiCanvas g, String text, int centerX, int centerY) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        int width = g.getFontMetrics(face(SMALL_FONT,text)).stringWidth(text) + 24;
        int height = 24;
        int arcDiameter = Math.min(width, height);
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        g.setColor(BADGE_BACKGROUND);
        g.fillRoundRect(x, y, width, height, arcDiameter, arcDiameter);
        g.setColor(BADGE_BORDER);
        g.drawRoundRect(x, y, width - 1, height - 1, arcDiameter, arcDiameter);
        g.setFont(face(SMALL_FONT,text));
        g.setColor(CYAN);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, centerX - metrics.stringWidth(text) / 2, centerY + metrics.getAscent() / 2 - 1);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует карточку со счётчиком или другим коротким значением. */
    public static void drawStatCard(UiCanvas g, String label, String value, int centerX, int centerY,
            int width, int height, Color accent) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        g.setColor(STAT_BACKGROUND);
        g.fillRoundRect(x, y, width, height, 18, 18);
        g.setColor(ColorPalette.withAlpha(accent, 100));
        g.drawRoundRect(x, y, width - 1, height - 1, 18, 18);
        g.setFont(face(LABEL_FONT,label));
        g.setColor(MUTED);
        FontMetrics labelMetrics = g.getFontMetrics();
        g.drawString(label, centerX - labelMetrics.stringWidth(label) / 2, y + 18);
        g.setFont(VALUE_FONT);
        g.setColor(TEXT);
        FontMetrics valueMetrics = g.getFontMetrics();
        g.drawString(value, centerX - valueMetrics.stringWidth(value) / 2, y + height - 10);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует основную или второстепенную кнопку с плавными углами и состоянием наведения. */
    public static void drawButton(UiCanvas g, String label, int centerX, int centerY, int width, int height,
            boolean hovered, boolean primary) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Paint oldPaint = g.getPaint();
        Stroke oldStroke = g.getStroke();
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        Color top = primary
                ? (hovered ? BUTTON_PRIMARY_TOP_HOVER : BUTTON_PRIMARY_TOP)
                : (hovered ? BUTTON_SECONDARY_TOP_HOVER : BUTTON_SECONDARY_TOP);
        Color bottom = primary
                ? (hovered ? BUTTON_PRIMARY_BOTTOM_HOVER : BUTTON_PRIMARY_BOTTOM)
                : (hovered ? BUTTON_SECONDARY_BOTTOM_HOVER : BUTTON_SECONDARY_BOTTOM);
        g.setColor(BUTTON_SHADOW);
        g.fillRoundRect(x, y + 4, width, height, 18, 18);
        g.setPaint(new GradientPaint(x, y, top, x, y + height, bottom));
        g.fillRoundRect(x, y, width, height, 18, 18);
        g.setStroke(BUTTON_STROKE);
        g.setColor(primary ? BUTTON_PRIMARY_BORDER : BUTTON_SECONDARY_BORDER);
        g.drawRoundRect(x, y, width - 1, height - 1, 18, 18);
        Font button = face(BUTTON_FONT,label);
        int pixels = g.getFontMetrics(button).stringWidth(label);
        if (pixels > width-12 && width > 12) button = button.deriveFont(button.getSize2D() * (width-12) / pixels);
        g.setFont(button);
        g.setColor(primary ? BUTTON_PRIMARY_TEXT : TEXT);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(label, centerX - metrics.stringWidth(label) / 2,
                centerY + (metrics.getAscent() - metrics.getDescent()) / 2);
        g.setFont(oldFont);
        g.setColor(oldColor);
        g.setPaint(oldPaint);
        g.setStroke(oldStroke);
    }

    /** Рисует заполнение индикатора с округлыми концами. */
    public static void drawProgressBar(UiCanvas g, int x, int y, int width, int height,
            double progress, Color accent) {
        double clampedProgress = Math.max(0.0, Math.min(1.0, progress));
        int arcDiameter = Math.min(width, height);
        g.setColor(PROGRESS_BACKGROUND);
        g.fillRoundRect(x, y, width, height, arcDiameter, arcDiameter);
        int inset = height <= 5 ? 1 : 2;
        int fillWidth = (int) Math.round((width - 2*inset) * clampedProgress);
        if (fillWidth > 0) {
            g.setColor(ColorPalette.withAlpha(accent, 235));
            g.fillRoundRect(x + inset, y + inset, fillWidth, height - 2*inset, arcDiameter, arcDiameter);
        }
    }
}
