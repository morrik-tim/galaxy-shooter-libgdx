package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.mrtgames.core.screens.settings.GameSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Локальная диагностика без сохранений, переменных окружения и сообщений с путями. */
public final class Diagnostics {
    public static volatile boolean automatic;
    private Diagnostics() {}

    static String snapshot() {
        return snapshot(true);
    }

    private static String snapshot(boolean liveGraphics) {
        var text = new StringBuilder("Galaxy Shooter ").append(GameVersion.VERSION)
                .append("\n").append(System.getProperty("os.name")).append(" ")
                .append(System.getProperty("os.arch")).append(" / Java ").append(System.getProperty("java.version"));
        try {
            text.append("\n").append(GamePanel.states).append(" / ").append(GamePanel.getGameMode())
                    .append(" / wave ").append(GamePanel.getWaveNumber());
            if (GamePanel.enemies != null) text.append("\nEnemies ").append(GamePanel.enemies.size());
            if (GamePanel.bullets != null) text.append(" / bullets ").append(GamePanel.bullets.size());
            var graphics = Gdx.graphics;
            if (liveGraphics && graphics != null) {
                text.append("\n").append(graphics.getWidth()).append("x").append(graphics.getHeight())
                        .append(" / ").append(GameSettings.detail())
                        .append("\n").append(graphics.getGLVersion().getRendererString());
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // При сбое запуска графика ещё может быть недоступна.
            text.append("\nIncomplete startup");
        }
        return text.toString();
    }

    private static Path file(String prefix, String extension) throws IOException {
        Path directory = Files.createDirectories(GameDataDirectory.resolve("reports"));
        return Files.createTempFile(directory, prefix, extension);
    }

    public static Path crash(Throwable error) throws IOException {
        // После выхода из цикла LWJGL окно и контекст OpenGL уже могут быть уничтожены.
        var text = new StringBuilder(snapshot(false));
        for (int i = 0; i < 8 && error != null; i++, error = error.getCause()) {
            text.append("\n").append(error.getClass().getName());
            var frames = error.getStackTrace();
            for (int n = 0; n < Math.min(48, frames.length); n++) {
                var frame = frames[n];
                text.append("\n  ").append(frame.getClassName()).append(".")
                        .append(frame.getMethodName()).append(":").append(frame.getLineNumber());
            }
        }
        Path path;
        try {
            path = file("crash-", ".txt");
        } catch (IOException denied) {
            path = Files.createTempFile("GalaxyShooter-crash-", ".txt");
        }
        return Files.writeString(path, text);
    }

    static Path archive(String snapshot, Pixmap image) throws IOException {
        Path path = file("GalaxyShooter-", ".zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry("diagnostics.txt"));
            zip.write(snapshot.getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("game.png"));
            var png = new PixmapIO.PNG();
            try {
                png.setFlipY(true);
                png.write(zip, image);
            } finally {
                png.dispose();
            }
        } catch (IOException | RuntimeException error) {
            Files.deleteIfExists(path);
            throw error;
        }
        return path;
    }
}
