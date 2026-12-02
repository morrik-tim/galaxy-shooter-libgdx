package com.mrtgames.core.score;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.main.GameDataDirectory;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Загружает рекорд из rec.score, кэширует его и сохраняет новый максимум. */
public class Records {
    private static final Path RECORD_PATH = GameDataDirectory.resolve("rec.score");
    private static final Path LEGACY_RECORD_PATH = GameDataDirectory.resolve("rec.txt");
    static String content;
    static File record;
    static int i;
    private static String cachedBestScore;
    private static boolean initialized;

    /** Создаёт файл рекорда при необходимости и один раз загружает его значение. */
    public void rec() {
        if (record == null) {
            record = RECORD_PATH.toFile();
        }
        try {
            prepareRecordFile();
        } catch (IOException exception) {
            System.err.println("Не удалось подготовить файл рекорда: " + exception.getMessage());
        }
        if (!initialized) {
            content = getBestScore();
            try {
                i = Integer.parseInt(content);
            }
            catch (NumberFormatException ignored) {
                i = 0;
            }
            initialized = true;
        }
    }

    /** Возвращает сохранённый рекорд; при отсутствующем или повреждённом файле возвращает 0. */
    public static String getBestScore() {
        if (cachedBestScore != null) return cachedBestScore;
        try {
            prepareRecordFile();
            String value = Files.readString(RECORD_PATH, StandardCharsets.UTF_8).trim();
            Integer.parseInt(value);
            cachedBestScore = value;
            return cachedBestScore;
        }
        catch (IOException | NumberFormatException e) {
            cachedBestScore = "0";
            return cachedBestScore;
        }
    }

    /** Переносит старый rec.txt и создаёт rec.score, если рекорда ещё нет. */
    private static void prepareRecordFile() throws IOException {
        if (Files.notExists(RECORD_PATH) && Files.isRegularFile(LEGACY_RECORD_PATH)) {
            try {
                Files.move(LEGACY_RECORD_PATH, RECORD_PATH);
            } catch (FileAlreadyExistsException ignored) {
                // Другой экземпляр игры уже создал новый файл рекорда.
            }
        }

        if (Files.notExists(RECORD_PATH)) {
            try {
                Files.writeString(RECORD_PATH, "0", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException ignored) {
                // Другой экземпляр игры уже создал новый файл рекорда.
            }
        }
    }

    /** Сравнивает текущий счёт с рекордом и записывает результат, только если он выше. */
    public void update() {
        if (!initialized) this.rec();
        int s = GamePanel.player.getScore();
        String q = Integer.toString(s);
        if (s > i) {
            try {
                Files.write(record.toPath(), q.getBytes(StandardCharsets.UTF_8));
                i = s;
                content = q;
                cachedBestScore = q;
            }
            catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}
