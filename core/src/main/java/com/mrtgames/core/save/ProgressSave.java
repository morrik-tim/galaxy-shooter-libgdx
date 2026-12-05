package com.mrtgames.core.save;

import com.mrtgames.core.main.GameDataDirectory;
import com.mrtgames.core.main.GameMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Хранит один контрольный пункт забега в корневой папке игры. */
public final class ProgressSave {
    private static final int FORMAT_VERSION = 3;
    private static final int LAST_WAVE = 21;
    private static final Path SAVE_FILE = GameDataDirectory.resolve("progress.sav");
    private static final Path TEMP_FILE = GameDataDirectory.resolve("progress.sav.tmp");

    private ProgressSave() {
    }

    /** Снимок состояния игрока на старте сохранённой волны. */
    public record Checkpoint(int waveNumber, int score, int lives, int powerLevel, int power, int speed,
            GameMode gameMode, int ammo, int armor, boolean mouseAim) {
    }

    /** Загружает и проверяет единственный сохранённый контрольный пункт. */
    public static Checkpoint load() {
        if (!Files.isRegularFile(SAVE_FILE)) return null;

        try {
            String[] values = Files.readString(SAVE_FILE, StandardCharsets.UTF_8).trim().split("\\|");
            int formatVersion = Integer.parseInt(values[0]);
            Checkpoint checkpoint;
            if (formatVersion == 1 && values.length == 7) {
                checkpoint = new Checkpoint(
                        Integer.parseInt(values[1]),
                        Integer.parseInt(values[2]),
                        Integer.parseInt(values[3]),
                        Integer.parseInt(values[4]),
                        Integer.parseInt(values[5]),
                        Integer.parseInt(values[6]),
                        GameMode.NORMAL,
                        GameMode.NORMAL.getStartingAmmo(),
                        0, false);
            } else if ((formatVersion == 2 && values.length == 10)
                    || (formatVersion == FORMAT_VERSION && values.length == 11)) {
                boolean legacyMouse = formatVersion == 2 && "MOUSE_TEST".equals(values[7]);
                checkpoint = new Checkpoint(
                        Integer.parseInt(values[1]),
                        Integer.parseInt(values[2]),
                        Integer.parseInt(values[3]),
                        Integer.parseInt(values[4]),
                        Integer.parseInt(values[5]),
                        Integer.parseInt(values[6]),
                        legacyMouse ? GameMode.NORMAL : GameMode.valueOf(values[7]),
                        Integer.parseInt(values[8]),
                        Integer.parseInt(values[9]),
                        legacyMouse || (formatVersion == FORMAT_VERSION && "MOUSE".equals(values[10])));
            } else {
                removeInvalidSave();
                return null;
            }
            if (!isValid(checkpoint)) {
                removeInvalidSave();
                return null;
            }
            return checkpoint;
        } catch (IOException exception) {
            System.err.println("Не удалось прочитать сохранение: " + exception.getMessage());
            return null;
        } catch (IllegalArgumentException exception) {
            removeInvalidSave();
            return null;
        }
    }

    /** Атомарно записывает контрольный пункт, чтобы сбой не оставил частичный файл. */
    public static boolean save(Checkpoint checkpoint) {
        if (checkpoint == null || !isValid(checkpoint)) return false;
        String contents = FORMAT_VERSION + "|" + checkpoint.waveNumber() + "|" + checkpoint.score()
                + "|" + checkpoint.lives() + "|" + checkpoint.powerLevel() + "|" + checkpoint.power()
                + "|" + checkpoint.speed() + "|" + checkpoint.gameMode().name() + "|" + checkpoint.ammo()
                + "|" + checkpoint.armor() + "|" + (checkpoint.mouseAim() ? "MOUSE" : "KEYBOARD");

        try {
            Files.writeString(TEMP_FILE, contents, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(TEMP_FILE, SAVE_FILE,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(TEMP_FILE, SAVE_FILE, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            System.err.println("Не удалось сохранить прохождение: " + exception.getMessage());
            return false;
        }
    }

    /** Удаляет сохранение и временный файл после поражения, победы или нового старта. */
    public static void clear() {
        try {
            Files.deleteIfExists(SAVE_FILE);
            Files.deleteIfExists(TEMP_FILE);
        } catch (IOException exception) {
            System.err.println("Не удалось удалить сохранение: " + exception.getMessage());
        }
    }

    private static boolean isValid(Checkpoint checkpoint) {
        return checkpoint.waveNumber() >= 1 && checkpoint.waveNumber() <= LAST_WAVE
                && checkpoint.score() >= 0
                && checkpoint.lives() >= 1 && checkpoint.lives() <= 10
                && checkpoint.powerLevel() >= 0 && checkpoint.powerLevel() <= 5
                && checkpoint.power() >= 0 && checkpoint.power() <= 5
                && checkpoint.speed() >= 3 && checkpoint.speed() <= 6
                && checkpoint.gameMode() != null
                && (!checkpoint.gameMode().hasLimitedAmmo()
                        ? checkpoint.ammo() == checkpoint.gameMode().getStartingAmmo()
                                && checkpoint.armor() == checkpoint.gameMode().getStartingArmor()
                        : checkpoint.ammo() >= 0 && checkpoint.ammo() <= checkpoint.gameMode().getMaxAmmo()
                                && checkpoint.armor() >= 0
                                && checkpoint.armor() <= checkpoint.gameMode().getMaxArmor());
    }

    private static void removeInvalidSave() {
        try {
            Files.deleteIfExists(SAVE_FILE);
        } catch (IOException exception) {
            System.err.println("Не удалось удалить повреждённое сохранение: " + exception.getMessage());
        }
    }
}
