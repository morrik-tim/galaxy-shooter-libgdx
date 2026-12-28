package com.mrtgames.core.save;

import com.mrtgames.core.main.GameMode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Журнал всех завершённых забегов. В памяти держим только первую десятку. */
public final class ArcadeScores {
    public record Entry(String name, int score, int wave) {}
    private static final Comparator<Entry> ORDER = Comparator.comparingInt(Entry::score)
            .thenComparingInt(Entry::wave).reversed();
    private final Path profile;

    ArcadeScores(Path profile) { this.profile = profile; }

    private Path file(GameMode mode) {
        return profile.resolveSibling(profile.getFileName() + "." + mode.name() + ".scores");
    }

    public static boolean allowed(char c) {
        return c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= 'А' && c <= 'я'
                || c == 'ё' || c == 'Ё' || c >= '0' && c <= '9' || " -_.".indexOf(c) >= 0;
    }

    public int append(GameMode mode, Entry entry) throws IOException {
        // При полном равенстве выше остаётся более ранняя запись.
        int rank = 1;
        for (Entry other : top(mode)) if (ORDER.compare(other, entry) <= 0) rank++;
        Path path = file(mode);
        Files.createDirectories(path.toAbsolutePath().getParent());
        Files.writeString(path, entry.score() + "\t" + entry.wave() + "\t" + entry.name() + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        return rank;
    }

    public List<Entry> top(GameMode mode) throws IOException {
        Path path = file(mode);
        if (Files.notExists(path)) return List.of();
        var rows = new ArrayList<Entry>();
        try (var reader = Files.newBufferedReader(path)) {
            for (String line; (line = reader.readLine()) != null;) {
                String[] fields = line.split("\t", 3);
                if (fields.length != 3 || fields[2].isBlank() || fields[2].length() > 12
                        || !fields[2].chars().allMatch(c -> allowed((char)c))) continue;
                try {
                    var entry = new Entry(fields[2], Integer.parseInt(fields[0]), Integer.parseInt(fields[1]));
                    if (entry.score() < 0 || entry.wave() < 1) continue;
                    rows.add(entry);
                    rows.sort(ORDER);
                    if (rows.size() > 10) rows.remove(10);
                } catch (NumberFormatException ignored) {
                    // Повреждённая строка не мешает загрузить остальные результаты.
                }
            }
        }
        return rows;
    }
}
