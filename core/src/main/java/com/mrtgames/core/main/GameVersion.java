package com.mrtgames.core.main;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Читает единую версию игры из ресурсов, используемую окном и экранами. */
public final class GameVersion {
    private static final String RESOURCE_PATH = "/com/mrtGames/res/version.txt";
    public static final String VERSION = readVersion();

    private GameVersion() {
    }

    /** Загружает и проверяет номер версии из включённого в сборку текстового ресурса. */
    private static String readVersion() {
        try (InputStream input = GameVersion.class.getResourceAsStream(RESOURCE_PATH)) {
            if (input == null) {
                throw new IllegalStateException("Не найден файл версии игры: " + RESOURCE_PATH);
            }
            String version = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!version.matches("\\d+\\.\\d+\\.\\d+")) {
                throw new IllegalStateException("Неверный формат версии игры: " + version);
            }
            return version;
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось прочитать версию игры", exception);
        }
    }
}
