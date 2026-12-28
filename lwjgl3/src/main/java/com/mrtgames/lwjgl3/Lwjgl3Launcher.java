package com.mrtgames.lwjgl3;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.mrtgames.core.main.GalaxyShooterGame;
import com.mrtgames.core.main.GameDataDirectory;
import com.mrtgames.core.main.Diagnostics;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.screens.menu.MainMenu;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

/** Создаёт окно LWJGL3 и запускает основной LibGDX-класс игры. */
public final class Lwjgl3Launcher {
    private Lwjgl3Launcher() {
    }

    /** Настраивает размер и частоту кадров окна, затем передаёт управление LibGDX. */
    public static void main(String[] args) {
        if (System.getProperty("java.net.useSystemProxies") == null)
            System.setProperty("java.net.useSystemProxies", "true");
        GameDataDirectory.loadChannel();
        com.mrtgames.core.screens.settings.VersionMenu.configure(new GitHubUpdateChecker());
        // Игра и помощник Windows по очереди владеют одним профилем. Другие установки независимы.
        try (var channel = openSession(sessionId()); var lock = channel.tryLock(0, 1, false)) {
            if (lock == null) {
                showLaunchError("Эта копия Galaxy Shooter уже запущена или обновляется.");
                return;
            }
            if (GitHubUpdateChecker.checkAndUpdate()) {
                do {
                    MainMenu.lanRequested = false;
                    runGame();
                    if (!MainMenu.lanRequested) break;
                    LanDialog.open();
                    GamePanel.states = GamePanel.STATES.MENUDEF;
                } while (true);
            }
        } catch (RuntimeException | LinkageError failure) {
            failure.printStackTrace();
            try {
                showLaunchError("Игра остановлена. Диагностика сохранена в\n" + Diagnostics.crash(failure));
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                failure.addSuppressed(unavailable);
                throw failure;
            }
            System.exit(1);
        } catch (IOException error) {
            showLaunchError("Не удалось заблокировать профиль: " + error.getMessage());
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
        configuration.setFullscreenMode(Lwjgl3ApplicationConfiguration.getDisplayMode());
        configuration.setResizable(true);
        configuration.useVsync(true);
        configuration.setForegroundFPS(60);
        new Lwjgl3Application(new GalaxyShooterGame(), configuration);
    }
}
