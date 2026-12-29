package com.mrtgames.core.util;

import java.awt.Color;
import java.util.concurrent.ConcurrentHashMap;

/** Повторно использует цвета с разной прозрачностью вместо их создания при каждом кадре. */
public final class ColorPalette {
    private static final ConcurrentHashMap<Integer, Color[]> PALETTES = new ConcurrentHashMap<>();

    private ColorPalette() {
    }

    /** Возвращает цвет RGB с заданной прозрачностью из кэша палитры. */
    public static Color withAlpha(Color source, int alpha) {
        int clampedAlpha = Math.max(0, Math.min(255, alpha));
        int rgb = source.getRGB() & 0x00FFFFFF;
        Color[] palette = PALETTES.computeIfAbsent(rgb, ColorPalette::createPalette);
        return palette[clampedAlpha];
    }

    private static Color[] createPalette(int rgb) {
        Color[] palette = new Color[256];
        int red = (rgb >>> 16) & 0xFF;
        int green = (rgb >>> 8) & 0xFF;
        int blue = rgb & 0xFF;
        for (int alpha = 0; alpha < palette.length; alpha++) {
            palette[alpha] = new Color(red, green, blue, alpha);
        }
        return palette;
    }
}
