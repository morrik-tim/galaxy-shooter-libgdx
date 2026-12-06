package com.mrtgames.core.save;

import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.entities.Enemy;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.Rival;
import java.util.ArrayList;
import java.util.EnumSet;
import com.mrtgames.core.save.ProgressSave.Checkpoint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Проверяет данные после повторной загрузки, не обращаясь к файлам игрока. */
public final class ProgressSaveCheck {
    public static void main(String[] args) throws IOException {
        Path dir = Files.createTempDirectory("galaxy-save-check-");
        Path file = dir.resolve("progress.sav");
        Path score = dir.resolve("rec.score");
        Path legacy = dir.resolve("rec.txt");
        try {
            Files.writeString(legacy, "150");
            Files.writeString(score, "123");
            Files.writeString(file, "1|7|60|3|1|0|4");
            ProgressSave profile = new ProgressSave(file);
            check(profile.bestScore() == 150 && profile.checkpoint().waveNumber() == 7, "Перенос старого рекорда");
            check(Files.notExists(legacy) && Files.notExists(score), "Объединение файлов");

            Files.writeString(file, "2|4|20|3|1|0|4|MOUSE_TEST|-1|0");
            check(new ProgressSave(file).checkpoint().mouseAim(), "Старый режим мыши");

            Files.writeString(file, "3|21|80|2|3|1|5|HARDCORE|70|2|MOUSE");
            Files.writeString(score, "100");
            profile = new ProgressSave(file);
            Checkpoint wave = new Checkpoint(21, 80, 2, 3, 1, 5, GameMode.HARDCORE, 70, 2, true);
            check(profile.bestScore() == 100 && wave.equals(profile.checkpoint()), "Перенос Hardcore");
            profile.updateBestScore(200);
            profile = new ProgressSave(file);
            check(profile.bestScore() == 200 && wave.equals(profile.checkpoint()), "Рекорд в середине волны");
            profile.clear(210);
            profile = new ProgressSave(file);
            check(profile.bestScore() == 210 && profile.checkpoint() == null, "Последние очки при поражении");
            profile.save(wave);
            profile = new ProgressSave(file);
            check(profile.bestScore() == 210 && wave.equals(profile.checkpoint()), "Забег с меньшим счётом");
            profile.clear(0);
            check(new ProgressSave(file).bestScore() == 210, "Новый старт");
            Files.writeString(file, "4|210\n3|broken");
            profile = new ProgressSave(file);
            check(profile.bestScore() == 210 && profile.checkpoint() == null, "Повреждённая волна");
            checkEndlessWaves(file);
            System.out.println("ProgressSave checks passed");
        } finally {
            Files.deleteIfExists(legacy);
            Files.deleteIfExists(score);
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
    }

    private static void checkEndlessWaves(Path file) {
        var enemies = new ArrayList<Enemy>();
        var styles = EnumSet.noneOf(Enemy.Style.class);
        for (int wave = 1; wave <= 10000; wave++) {
            enemies.clear();
            CreateNewEnemies.spawn(enemies, wave, null);
            check(!enemies.isEmpty() && enemies.size() <= 12, "Размер волны " + wave);
            for (Enemy enemy : enemies) styles.add(enemy.style());
        }
        check(styles.size() == Enemy.Style.values().length, "Разновидности врагов");
        Rival rival = new Rival(3, 2, 1);
        var late = new Checkpoint(10000, 4000, 2, 3, 1, 5, GameMode.HARDCORE, 70, 2, true, rival);
        new ProgressSave(file).save(late);
        check(late.equals(new ProgressSave(file).checkpoint()), "Возвращение соперника после загрузки");
        for (int level = 1; level <= Rival.MAX_LEVEL; level++) {
            enemies.clear();
            CreateNewEnemies.spawn(enemies, 21 + level, rival);
            Enemy captain = enemies.get(0);
            check(captain.rivalLevel() == level && captain.getType() == 3, "Уровень соперника");
            check(enemies.get(1).retreatAfterHit(rival) == null, "Только один соперник");
            captain.hit();
            rival = captain.retreatAfterHit(rival);
        }
        check(rival == null, "Предел отступлений");
    }

    private static void check(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }
}
