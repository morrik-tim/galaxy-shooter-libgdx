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
import com.mrtgames.core.update.GitHubUpdateChecker;
import com.mrtgames.core.update.ProfileLock;
import java.nio.file.Path;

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
        boolean gameStarted = false;
        if (windows) com.mrtgames.core.screens.settings.VersionMenu.configure(new GitHubUpdateChecker());
        // Игра и помощник Windows по очереди владеют одним профилем. Другие установки независимы.
        try (var channel = ProfileLock.open(); var lock = channel.tryLock(0, 1, false)) {
            if (lock == null) {
                showLaunchError("Эта копия Galaxy Shooter уже запущена или обновляется.");
                return;
            }
            if (!windows || GitHubUpdateChecker.checkAndUpdate()) {
                gameStarted = true;
                runGame();
            }
        } catch (RuntimeException | LinkageError failure) {
            if (gameStarted) com.mrtgames.core.diagnostics.CrashQueue.record(failure);
            String report = "";
            try {
                report = "\nДиагностика сохранена в\n" + Diagnostics.crash(failure);
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                failure.addSuppressed(unavailable);
            }
            failure.printStackTrace();
            showLaunchError("Извините, игра столкнулась со сбоем.\n"
                    + "Технический отчёт сохранён. Мы постараемся исправить проблему.\n"
                    + "Можно закрыть это окно и запустить игру снова." + report);
            System.exit(1);
        } catch (IOException error) {
            showLaunchError("Не удалось заблокировать профиль: " + error.getMessage());
        }
    }

    private static void showLaunchError(String message) {
        javax.swing.JOptionPane.showOptionDialog(null, message, "Galaxy Shooter",
                javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.ERROR_MESSAGE,
                null, new Object[]{"Закрыть"}, "Закрыть");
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
