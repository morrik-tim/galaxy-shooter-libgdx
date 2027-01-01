package com.mrtgames.core.coop;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/** Единый неизменяемый набор метаданных фактически запущенной сборки. */
public final class BuildInfo {
    private static final String RESOURCE = "/com/mrtGames/res/build-info.properties";
    public static final String VERSION;
    public static final String CHANNEL;
    public static final int COMPATIBILITY_VERSION;
    public static final String DISPLAY_VERSION;

    static {
        Properties properties = new Properties();
        try (InputStream input = BuildInfo.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IllegalStateException("Не найдены метаданные сборки");
            properties.load(new java.io.InputStreamReader(input, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Не удалось прочитать метаданные сборки", error);
        }
        VERSION = require(properties, "version", "\\d+\\.\\d+\\.\\d+");
        CHANNEL = require(properties, "channel", "stable|experimental");
        try { COMPATIBILITY_VERSION = Integer.parseInt(require(properties, "compatibilityVersion", "\\d+")); }
        catch (NumberFormatException error) { throw new IllegalStateException("Неверная версия совместимости", error); }
        DISPLAY_VERSION = VERSION + ("experimental".equals(CHANNEL) ? " Pre-release" : " Release");
    }

    private static String require(Properties properties, String key, String pattern) {
        String value = properties.getProperty(key, "").trim();
        if (!value.matches(pattern)) throw new IllegalStateException("Неверное поле сборки: " + key);
        return value;
    }

    private BuildInfo() {}
}
