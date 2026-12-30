package com.mrtgames.core.coop;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/** Определяет папку игры для файлов рекорда и сохранения прохождения. */
public final class GameDataDirectory {
    private static final Path DIRECTORY = locateDirectory();

    private static final boolean LAB_PACKAGE = Boolean.getBoolean("galaxy.experimental");

    public static boolean labPackage() { return LAB_PACKAGE; }
    public static String profileName() {
        if (Boolean.getBoolean("galaxy.experimental") == LAB_PACKAGE) return "progress.sav";
        return LAB_PACKAGE ? "stable.sav" : "experimental.sav";
    }

    public static void loadChannel() {
        // Установленный пакет задаёт канал независимо от старой настройки переносной Lab.
        String channel = System.getProperty("galaxy.releaseChannel");
        if (channel != null) {
            System.setProperty("galaxy.experimental", Boolean.toString("experimental".equals(channel)));
            return;
        }
        try {
            String name = Files.readString(resolve("channel.txt")).trim();
            if (name.equals("experimental") || name.equals("stable"))
                System.setProperty("galaxy.experimental", Boolean.toString(name.equals("experimental")));
        } catch (java.io.IOException ignored) { /* Первый запуск использует канал сборки. */ }
    }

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
        String profile = System.getProperty("galaxy.dataDirectory");
        if (profile != null && !profile.isBlank()) return Path.of(profile).toAbsolutePath().normalize();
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
