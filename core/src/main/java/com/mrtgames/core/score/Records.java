package com.mrtgames.core.score;

import com.mrtgames.core.main.GamePanel;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** Загружает рекорд из rec.txt, кэширует его и сохраняет новый максимум. */
public class Records {
    static String content;
    static File record;
    static int i;
    private static String cachedBestScore;
    private static boolean initialized;

    /** Создаёт файл рекорда при необходимости и один раз загружает его значение. */
    public void rec() {
        if (record == null) {
            record = new File("rec.txt");
        }
        if (!record.exists()) {
            try {
                Files.write(record.toPath(), "0".getBytes(StandardCharsets.UTF_8));
            }
            catch (IOException e) {
                e.printStackTrace();
            }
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
            java.nio.file.Path path = Paths.get("rec.txt");
            if (!Files.exists(path)) {
                Files.write(path, "0".getBytes(StandardCharsets.UTF_8));
                cachedBestScore = "0";
                return cachedBestScore;
            }
            String value = new String(Files.readAllBytes(path), StandardCharsets.UTF_8).trim();
            Integer.parseInt(value);
            cachedBestScore = value;
            return cachedBestScore;
        }
        catch (IOException | NumberFormatException e) {
            cachedBestScore = "0";
            return cachedBestScore;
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
