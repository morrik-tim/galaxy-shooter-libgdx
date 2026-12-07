package com.mrtgames.core.save;

import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.entities.Player;
import java.awt.image.BufferedImage;
import com.mrtgames.core.entities.Enemy;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.Rival;
import com.mrtgames.core.spawning.ShipSpec.*;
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

    private static void checkEndlessWaves(Path file) throws IOException {
        var enemies = new ArrayList<Enemy>();
        var styles = EnumSet.noneOf(Enemy.Style.class);
        var roles = EnumSet.noneOf(Role.class);
        var rarities = EnumSet.noneOf(Rarity.class);
        var traits = EnumSet.noneOf(Mod.class);
        long seed = -92736110934985L;
        check(!CreateNewEnemies.plan(100, null, seed).equals(CreateNewEnemies.plan(100, null, seed+1)), "Новый забег");
        for (int wave = 1; wave <= 10000; wave++) {
            enemies.clear();
            var plan = CreateNewEnemies.plan(wave, null, seed);
            CreateNewEnemies.spawn(enemies, wave, null, seed);
            check(plan.equals(enemies.stream().map(Enemy::spec).toList()), "Повторяемость состава");
            Boss expected = wave % 100 == 0 ? Boss.FLAGSHIP : wave % 25 == 0 ? Boss.DREADNOUGHT
                    : wave % 10 == 0 ? Boss.MINI : Boss.NONE;
            check(plan.get(0).boss() == expected, "Расписание боссов");
            for (var ship : plan) {
                roles.add(ship.role());
                rarities.add(ship.rarity());
                traits.addAll(ship.mods());
                check(ship.role().unlock <= wave, "Раннее появление");
                check(!ship.mods().contains(Mod.BLINK) || !ship.mods().contains(Mod.HASTE), "Несовместимые усиления");
            }
            check(!enemies.isEmpty() && enemies.size() <= 12, "Размер волны " + wave);
            for (Enemy enemy : enemies) styles.add(enemy.style());
        }
        check(styles.size() == Enemy.Style.values().length, "Разновидности врагов");
        check(roles.size() == 12 && rarities.size() == 5 && traits.size() == 8, "Полнота генерации");
        Files.writeString(file, "4|120\n4|22|80|2|3|1|5|HARDCORE|70|2|MOUSE|3|2|1");
        check(new ProgressSave(file).checkpoint().rival().level() == 1, "Старый профиль соперника");
        Rival rival = new Rival(3, 2, 1, 81542L);
        var late = new Checkpoint(10000, 4000, 2, 3, 1, 5, GameMode.HARDCORE, 70, 2, true, rival, seed);
        new ProgressSave(file).save(late);
        check(late.equals(new ProgressSave(file).checkpoint()), "Возвращение соперника после загрузки");
        for (int level = 1; level <= Rival.MAX_LEVEL; level++) {
            enemies.clear();
            CreateNewEnemies.spawn(enemies, 21 + level, rival, seed);
            Enemy captain = enemies.get(0);
            check(captain.spec().seed() == 81542L, "Постоянный облик соперника");
            check(captain.rivalLevel() == level && captain.getType() == 3, "Уровень соперника");
            check(enemies.get(1).retreatAfterHit(rival) == null, "Только один соперник");
            captain.hit();
            rival = captain.retreatAfterHit(rival);
        }
        check(rival == null, "Предел отступлений");
        checkCombat(seed);
    }

    /** Прогоняем поведение и отрисовку без окна и аудиоустройства. */
    private static void checkCombat(long seed) {
        GamePanel.player = new Player();
        GamePanel.enemies = new ArrayList<>();
        var frame = new BufferedImage(GamePanel.WIDTH, GamePanel.HEIGHT, BufferedImage.TYPE_INT_RGB);
        var g = frame.createGraphics();
        try {
            for (int wave : new int[]{1, 5, 10, 25, 35, 50, 100, 101, 10000}) {
                var fleet = GamePanel.enemies;
                fleet.clear();
                CreateNewEnemies.spawn(fleet, wave, null, seed);
                int start = fleet.size();
                for (int tick = 0; tick < 1100; tick++) {
                    for (int i = 0, size = fleet.size(); i < size; i++) {
                        Enemy enemy = fleet.get(i);
                        enemy.update();
                        if (tick % 60 == 0) enemy.draw(g);
                        check(Double.isFinite(enemy.getX()) && Double.isFinite(enemy.getY()), "Координаты");
                        if (tick > 500) check(enemy.getX() >= 0 && enemy.getX() <= GamePanel.WIDTH
                                && enemy.getY() <= GamePanel.HEIGHT, "Границы поля");
                    }
                    check(fleet.size() <= 24, "Лимит дронов");
                }
                if (wave % 100 == 0) check(fleet.size() > start, "Дроны флагмана");
                for (Enemy enemy : fleet) {
                    for (int hit = 0; hit < 500 && !enemy.isDead(); hit++) enemy.hit();
                    check(enemy.isDead(), "Врага можно уничтожить");
                }
            }
        } finally {
            g.dispose();
        }
    }

    private static void check(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }
}
