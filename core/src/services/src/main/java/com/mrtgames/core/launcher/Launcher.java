package com.mrtgames.core.launcher;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.mrtgames.core.coop.CoopApplication;
import com.mrtgames.core.screens.settings.DisplaySettings;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Preferences;
import com.badlogic.gdx.files.FileHandle;
import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.Diagnostics;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

/** Создаёт окно LWJGL3 и запускает основной LibGDX-класс игры. */
public final class Launcher {
    private Launcher() {
    }

    /** Настраивает размер и частоту кадров окна, затем передаёт управление LibGDX. */
    public static void main(String[] args) {
        if (System.getProperty("java.net.useSystemProxies") == null)
            System.setProperty("java.net.useSystemProxies", "true");
        GameDataDirectory.loadChannel();
        boolean windows = System.getProperty("os.name", "").startsWith("Windows");
        boolean recovering = java.util.Arrays.asList(args).contains("--recover-once");
        boolean gameStarted = false;
        if (windows) com.mrtgames.core.screens.settings.VersionMenu.configure(new GitHubUpdateChecker());
        // Игра и помощник Windows по очереди владеют одним профилем. Другие установки независимы.
        try (var channel = openSession(sessionId()); var lock = channel.tryLock(0, 1, false)) {
            if (lock == null) {
                showLaunchError("Эта копия Galaxy Shooter уже запущена или обновляется.");
                return;
            }
            if (recovering || !windows || GitHubUpdateChecker.checkAndUpdate()) {
                gameStarted = true;
                runGame();
            }
        } catch (RuntimeException | LinkageError failure) {
            if (gameStarted) com.mrtgames.core.coop.CrashQueue.record(failure);
            String report = "";
            try {
                report = "\nДиагностика сохранена в\n" + Diagnostics.crash(failure);
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                failure.addSuppressed(unavailable);
            }
            // Блокировка профиля уже снята. Новый процесс начинает с меню без повтора матча.
            if (gameStarted && !recovering && restartPackage()) {
                System.exit(0);
                return;
            }
            failure.printStackTrace();
            showLaunchError((recovering ? "Игра повторно остановилась. Автоперезапуск отключён до следующего запуска."
                    : "Игра остановлена.") + report);
            System.exit(1);
        } catch (IOException error) {
            showLaunchError("Не удалось заблокировать профиль: " + error.getMessage());
        }
    }

    private static boolean restartPackage() {
        String launcher = System.getProperty("jpackage.app-path");
        if (launcher == null) launcher = System.getProperty("galaxy.linuxLauncher");
        if (launcher == null || launcher.isBlank()) return false;
        try {
            Path executable = Path.of(launcher);
            if (!executable.isAbsolute() || !Files.isRegularFile(executable)) return false;
            new ProcessBuilder(executable.toString(), "--recover-once").start();
            return true;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    private static void showLaunchError(String message) {
        javax.swing.JOptionPane.showMessageDialog(null, message, "Galaxy Shooter",
                javax.swing.JOptionPane.WARNING_MESSAGE);
    }

    static String sessionId() {
        String path = GameDataDirectory.resolve("progress.sav").toAbsolutePath().normalize().toString();
        return UUID.nameUUIDFromBytes(path.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)).toString();
    }

    static FileChannel openSession(String id) throws IOException {
        var folder = Files.createDirectories(Path.of(System.getProperty("java.io.tmpdir"), "GalaxyShooter-updater"));
        return FileChannel.open(folder.resolve(id + ".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    }

    private static void runGame() {
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Galaxy Shooter");
        String icons = "com/mrtGames/res/img/logo";
        configuration.setWindowIcon(com.badlogic.gdx.Files.FileType.Classpath,
                icons + "-16.png", icons + "-32.png", icons + "-48.png", icons + ".png");
        int pilot = Integer.getInteger("galaxy.testPilot", 0);
        var display = Lwjgl3ApplicationConfiguration.getDisplayMode();
        if (Boolean.getBoolean("galaxy.experimental") && (pilot == 1 || pilot == 2)) {
            int width = display.width / 2 - 32;
            int height = Math.min(display.height - 120, Math.max(600, width * 9 / 16));
            configuration.setWindowedMode(width, height);
            configuration.setWindowPosition((pilot - 1) * display.width / 2 + 16, (display.height - height) / 2);
            configuration.setTitle("Galaxy Shooter Lab / P" + pilot);
            configuration.setPreferencesConfig(GameDataDirectory.resolve("preferences").toString(),
                    com.badlogic.gdx.Files.FileType.Absolute);
        } else {
            // LWJGL3 по умолчанию хранит профиль в ~/.prefs. Выбираем режим до первого кадра.
            var file = Path.of(System.getProperty("user.home"), ".prefs", DisplaySettings.PROFILE);
            var prefs = new Lwjgl3Preferences(new FileHandle(file.toFile()));
            if (prefs.getBoolean("fullscreen", true)) configuration.setFullscreenMode(display);
            else configuration.setWindowedMode(DisplaySettings.windowWidth(display.width),
                    DisplaySettings.windowHeight(display.height));
            configuration.useVsync(prefs.getBoolean("vsync", true));
        }
        configuration.setResizable(true);
        configuration.setForegroundFPS(60);
        new Lwjgl3Application(new CoopApplication(), configuration);
    }
}
