package com.mrtgames.core.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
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
    private static final String FONT_PATH = "/com/mrtGames/res/fonts/";
    private static final Font DISPLAY_FACE = loadBundledFont("Rajdhani-Bold.ttf", Font.BOLD);
    private static final Font UI_FACE = loadBundledFont("Rajdhani-SemiBold.ttf", Font.BOLD);
    private static final Font BODY_FACE = loadBundledFont("Rajdhani-Medium.ttf", Font.PLAIN);
    public static final Font TITLE_FONT = DISPLAY_FACE.deriveFont(36f);
    public static final Font BUTTON_FONT = UI_FACE.deriveFont(20f);
    public static final Font LABEL_FONT = UI_FACE.deriveFont(14f);
    public static final Font VALUE_FONT = DISPLAY_FACE.deriveFont(26f);
    public static final Font BODY_FONT = BODY_FACE.deriveFont(16f);
    public static final Font SMALL_FONT = BODY_FACE.deriveFont(14f);

    private UiTheme() {
    }

    /** Загружает шрифт из ресурсов игры и оставляет системный шрифт как запасной вариант. */
    private static Font loadBundledFont(String fileName, int fallbackStyle) {
        try (InputStream input = UiTheme.class.getResourceAsStream(FONT_PATH + fileName)) {
            if (input == null) {
                throw new IOException("Файл шрифта не найден: " + FONT_PATH + fileName);
            }
            return Font.createFont(Font.TRUETYPE_FONT, input);
        } catch (FontFormatException | IOException exception) {
            System.err.println("Не удалось загрузить игровой шрифт " + fileName + ": " + exception.getMessage());
            return new Font(Font.SANS_SERIF, fallbackStyle, 1);
        }
    }

    /** Проверяет наведение на прямоугольную кнопку по её центру и размеру. */
    public static boolean contains(int pointerX, int pointerY, int centerX, int centerY, int width, int height) {
        return pointerX >= centerX - width / 2 && pointerX <= centerX + width / 2
                && pointerY >= centerY - height / 2 && pointerY <= centerY + height / 2;
    }

    /** Рисует полупрозрачную карточку с мягким градиентом и тонкой рамкой. */
    public static void drawPanel(Graphics2D g, int centerX, int centerY, int width, int height) {
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        Paint oldPaint = g.getPaint();
        Stroke oldStroke = g.getStroke();
        g.setColor(new Color(0, 5, 18, 110));
        g.fillRoundRect(x, y + 5, width, height, 26, 26);
        g.setPaint(new GradientPaint(x, y, new Color(7, 22, 48, 232), x, y + height,
                new Color(4, 12, 31, 218)));
        g.fillRoundRect(x, y, width, height, 26, 26);
        g.setStroke(new BasicStroke(1.3f));
        g.setColor(new Color(100, 191, 255, 105));
        g.drawRoundRect(x, y, width - 1, height - 1, 26, 26);
        g.setPaint(oldPaint);
        g.setStroke(oldStroke);
    }

    /** Рисует заголовок с небольшим цветным свечением. */
    public static void drawTitle(Graphics2D g, String title, int centerX, int baselineY, Color accent) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        g.setFont(TITLE_FONT);
        drawCenteredText(g, title, centerX, baselineY + 2, TITLE_FONT,
                new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 90));
        drawCenteredText(g, title, centerX, baselineY, TITLE_FONT, TEXT);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует строку с выравниванием по горизонтальному центру. */
    public static void drawCenteredText(Graphics2D g, String text, int centerX, int baselineY, Font font, Color color) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        g.setFont(font);
        g.setColor(color);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, centerX - metrics.stringWidth(text) / 2, baselineY);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует небольшую капсулу для версии или подсказки. */
    public static void drawBadge(Graphics2D g, String text, int centerX, int centerY) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        int width = g.getFontMetrics(SMALL_FONT).stringWidth(text) + 24;
        int height = 24;
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        g.setColor(new Color(30, 96, 142, 175));
        g.fillRoundRect(x, y, width, height, height, height);
        g.setColor(new Color(87, 218, 255, 145));
        g.drawRoundRect(x, y, width - 1, height - 1, height, height);
        g.setFont(SMALL_FONT);
        g.setColor(CYAN);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, centerX - metrics.stringWidth(text) / 2, centerY + metrics.getAscent() / 2 - 1);
        g.setFont(oldFont);
        g.setColor(oldColor);
    }

    /** Рисует карточку со счётчиком или другим коротким значением. */
    public static void drawStatCard(Graphics2D g, String label, String value, int centerX, int centerY,
            int width, int height, Color accent) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        g.setColor(new Color(8, 24, 49, 205));
        g.fillRoundRect(x, y, width, height, 18, 18);
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 100));
        g.drawRoundRect(x, y, width - 1, height - 1, 18, 18);
        g.setFont(LABEL_FONT);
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
    public static void drawButton(Graphics2D g, String label, int centerX, int centerY, int width, int height,
            boolean hovered, boolean primary) {
        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Paint oldPaint = g.getPaint();
        Stroke oldStroke = g.getStroke();
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        Color top = primary
                ? (hovered ? new Color(109, 245, 255, 255) : new Color(55, 202, 235, 250))
                : (hovered ? new Color(30, 76, 117, 245) : new Color(11, 30, 56, 230));
        Color bottom = primary
                ? (hovered ? new Color(65, 155, 248, 255) : new Color(38, 121, 218, 250))
                : (hovered ? new Color(18, 50, 84, 245) : new Color(7, 19, 39, 230));
        g.setColor(new Color(0, 4, 16, 105));
        g.fillRoundRect(x, y + 4, width, height, 18, 18);
        g.setPaint(new GradientPaint(x, y, top, x, y + height, bottom));
        g.fillRoundRect(x, y, width, height, 18, 18);
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(primary ? new Color(136, 239, 255, 230) : new Color(101, 193, 255, 150));
        g.drawRoundRect(x, y, width - 1, height - 1, 18, 18);
        g.setFont(BUTTON_FONT);
        g.setColor(primary ? new Color(3, 24, 45) : TEXT);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(label, centerX - metrics.stringWidth(label) / 2,
                centerY + (metrics.getAscent() - metrics.getDescent()) / 2);
        g.setFont(oldFont);
        g.setColor(oldColor);
        g.setPaint(oldPaint);
        g.setStroke(oldStroke);
    }

    /** Рисует заполнение индикатора с округлыми концами. */
    public static void drawProgressBar(Graphics2D g, int x, int y, int width, int height,
            double progress, Color accent) {
        double clampedProgress = Math.max(0.0, Math.min(1.0, progress));
        g.setColor(new Color(8, 17, 35, 220));
        g.fillRoundRect(x, y, width, height, height, height);
        int fillWidth = (int) Math.round((width - 4) * clampedProgress);
        if (fillWidth > 0) {
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 235));
            g.fillRoundRect(x + 2, y + 2, fillWidth, height - 4, height, height);
        }
    }
}
