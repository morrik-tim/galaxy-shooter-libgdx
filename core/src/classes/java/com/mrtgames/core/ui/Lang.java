package com.mrtgames.core.ui;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/** Строки интерфейса хранятся отдельно от идентификаторов сохранения и назначений клавиш. */
public final class Lang {
    private static final Properties EN = read("en");
    private static final Properties RU = read("ru");
    private static Properties active = EN;
    private Lang() {}

    private static Properties read(String code) {
        var result = new Properties();
        try (var stream = Lang.class.getResourceAsStream("/i18n/" + code + ".properties")) {
            if (stream != null) result.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("Ошибка чтения языка " + code + " " + e);
        }
        return result;
    }

    public static void select(String code) { active = "ru".equals(code) ? RU : EN; }
    public static String code() { return active == RU ? "ru" : "en"; }
    public static String cause(String code) { return active.getProperty("name." + code, code); }
    public static String name(Enum<?> value) { return tr("name." + value.name()); }
    public static String tr(String key) {
        String value = active.getProperty(key);
        return value != null ? value : EN.getProperty(key, key);
    }
}
