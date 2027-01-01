package com.mrtgames.core.save;

import com.mrtgames.core.coop.GameDataDirectory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.UUID;

/** Идентичность профиля не входит в сохранение забега и не сбрасывается с ним. */
public final class PilotIdentity {
    private PilotIdentity() {}
    public static String load(String previous) {
        return load(GameDataDirectory.resolve("pilot-identity.txt"), previous);
    }
    public static synchronized String load(Path file, String previous) {
        try {
            if (Files.exists(file)) return valid(Files.readString(file).trim());
            String id=previous==null || previous.isBlank() ? UUID.randomUUID().toString() : valid(previous);
            Files.createDirectories(file.toAbsolutePath().getParent());
            try { Files.writeString(file,id+System.lineSeparator(),StandardOpenOption.CREATE_NEW); }
            catch (FileAlreadyExistsException race) { return valid(Files.readString(file).trim()); }
            return id;
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось прочитать или сохранить UUID пилота",e);
        }
    }
    private static String valid(String value) {
        if (!UUID.fromString(value).toString().equals(value))
            throw new IllegalArgumentException("Повреждён файл UUID пилота; восстановите резервную копию");
        return value;
    }
}
