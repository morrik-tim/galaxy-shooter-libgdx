package com.mrtgames.core.update;

import com.mrtgames.core.coop.GameDataDirectory;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

/** Игра и установщик используют один идентификатор профиля. */
public final class ProfileLock {
    private ProfileLock() {}

    public static FileChannel open() throws IOException {
        return openSession(sessionId());
    }

    static String sessionId() {
        String path = GameDataDirectory.resolve("progress.sav").toAbsolutePath().normalize().toString();
        return UUID.nameUUIDFromBytes(path.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)).toString();
    }

    static FileChannel openSession(String id) throws IOException {
        var folder = Files.createDirectories(Path.of(System.getProperty("java.io.tmpdir"), "GalaxyShooter-updater"));
        return FileChannel.open(folder.resolve(id + ".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    }
}
