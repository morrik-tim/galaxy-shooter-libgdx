package com.mrtgames.core.main;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/** Определяет папку игры для файлов рекорда и сохранения прохождения. */
public final class GameDataDirectory {
    private static final Path DIRECTORY = locateDirectory();

    private GameDataDirectory() {
    }

    /** Возвращает полный путь к файлу в корневой папке установленной игры. */
    public static Path resolve(String fileName) {
        return DIRECTORY.resolve(fileName);
    }

    /**
     * У установщика JPackage библиотеки лежат в папке app, а у Gradle-дистрибутива — в lib.
     * Для запуска из IDE оставляем рабочую папку проекта.
     */
    private static Path locateDirectory() {
        try {
            var protectionDomain = GameDataDirectory.class.getProtectionDomain();
            var codeSource = protectionDomain == null ? null : protectionDomain.getCodeSource();
            if (codeSource != null && codeSource.getLocation() != null) {
                URI location = codeSource.getLocation().toURI();
                Path codePath = Path.of(location).toAbsolutePath().normalize();
                Path containingDirectory = Files.isDirectory(codePath) ? codePath : codePath.getParent();

                if (containingDirectory != null) {
                    Path folderName = containingDirectory.getFileName();
                    if (folderName != null && (folderName.toString().equalsIgnoreCase("app")
                            || folderName.toString().equalsIgnoreCase("lib"))) {
                        Path gameDirectory = containingDirectory.getParent();
                        if (gameDirectory != null) return gameDirectory;
                    }

                    if (Files.isRegularFile(codePath)) return containingDirectory;
                }
            }
        } catch (Exception exception) {
            System.err.println("Не удалось определить папку игры: " + exception.getMessage());
        }

        return Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
    }
}
