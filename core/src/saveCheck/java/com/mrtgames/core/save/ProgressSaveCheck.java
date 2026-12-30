package com.mrtgames.core.save;

import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.coop.ArenaCheck;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.coop.PauseCheck;
import com.mrtgames.core.save.ProgressSave.Checkpoint;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.WaveEvent;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.*;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;

/** Проверяет данные после повторной загрузки, не обращаясь к файлам игрока. */
public final class ProgressSaveCheck {
    private static void checkJournal(Path file, int legacy) throws IOException {
        var original = Files.readString(file);
        var lines = Files.readAllLines(file);
        String[] parts = lines.get(1).split("\\|", -1);
        check(parts.length == 42 && !parts[41].isEmpty(), "История сохранена");
        parts[0] = Integer.toString(legacy);
        Files.writeString(file, lines.get(0) + "\n" + String.join("|", Arrays.copyOf(parts, legacy == 16 ? 39 : 41)));
        var prior = new ProgressSave(file).checkpoint();
        check(prior != null && prior.ship().stats().history().isEmpty()
                && prior.ship().stats().encode().equals(parts[38]), "Статистика старого формата " + legacy);
        Files.writeString(file, original);
    }

    private static void checkArcadeScores(Path file) throws IOException {
        var board = new com.mrtgames.core.screens.menu.ScoreBoard(new ProgressSave(file).scores());
        board.finish(GameMode.HARDCORE, 250, 12);
        check(board.open(), "После поражения сразу видна таблица");
        board.release(com.badlogic.gdx.Input.Keys.ENTER);
        board.release(com.badlogic.gdx.Input.Keys.ENTER);
        var scores = new ProgressSave(file).scores();
        check(board.bestScore(GameMode.HARDCORE).equals("250") && board.bestScore(GameMode.NORMAL).equals("—"),
                "Рекорд завершённой игры не попадает в пустую таблицу другой сложности");
        var first = new ArcadeScores.Entry(com.mrtgames.core.screens.settings.GameSettings.pilotName(), 250, 12);
        check(!board.open() && scores.top(GameMode.HARDCORE).equals(java.util.List.of(first)),
                "Ник профиля и однократное сохранение");
        board.finish(GameMode.EASY, 0, 1);
        board.release(com.badlogic.gdx.Input.Keys.ENTER);
        check(scores.top(GameMode.EASY).size() == 1 && scores.top(GameMode.NORMAL).isEmpty(),
                "Гость и разделение сложностей");
        var reopened = new com.mrtgames.core.screens.menu.ScoreBoard(scores);
        for (var table : java.util.List.of(board, reopened)) {
            check(table.bestScore(GameMode.EASY).equals("0") && table.bestScore(GameMode.NORMAL).equals("—")
                    && table.bestScore(GameMode.HARDCORE).equals("250"), "Рекорды при смене сложности и перезапуске");
        }
        check(scores.append(GameMode.HARDCORE, first) == 2, "Равные результаты");
        check(scores.append(GameMode.HARDCORE, new ArcadeScores.Entry("Pilot", 250, 13)) == 1,
                "При равных очках важнее волна");
        for (int i = 0; i < 15; i++) scores.append(GameMode.HARDCORE, new ArcadeScores.Entry("Test", i, 20));
        var top = new ProgressSave(file).scores().top(GameMode.HARDCORE);
        check(top.size() == 10 && top.get(0).wave() == 13 && top.get(9).score() == 8,
                "Первая десятка после перезапуска");
    }

    public static void main(String[] args) throws IOException {
        checkHullDamage();
        ArenaCheck.run();
        Path dir = Files.createTempDirectory("galaxy-save-check-");
        Path file = dir.resolve("progress.sav");
        Path score = dir.resolve("rec.score");
        Path legacy = dir.resolve("rec.txt");
        try {
            checkArcadeScores(file);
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
            profile.flushPendingWrite();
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
            checkReplacement(file, wave);
            checkScoreBatching(file, wave);
            checkProfileProtection(file, wave);
            checkDamageMultipliers();
            checkEndlessWaves(file);
            checkFleet(file);
            checkShip(file);
            checkEvolution(file);
            checkLateGenerationBalance();
            var stocked = new Checkpoint(21, 80, 2, 3, 1, 5, GameMode.HARDCORE, 1250, 2, true);
            new ProgressSave(file).save(stocked);
            var loaded = new ProgressSave(file).checkpoint();
            check(stocked.equals(loaded), "Сохранение запаса выше 750");
            check(Files.readAllLines(file).get(1).startsWith("14|") && loaded.ship().loadout().equals(Loadout.STOCK),
                    "Загрузка штатного профиля версии 2.2.1");
            var parts = Loadout.STOCK.with(Slot.NOSE, Part.CANNON).with(Slot.STERN, Part.TURBINE);
            var upgraded = new ShipProgress();
            upgraded.restore(loaded.gameMode(), loaded.ship());
            upgraded.beginWave(21);
            upgraded.equip(parts);
            upgraded.equip(parts);
            check(upgraded.stats().refits() == 2 && upgraded.stats().refit(0).wave() == 21,
                    "Две детали, повторная установка без изменений");
            var custom = new Checkpoint(21, 80, 2, 3, 1, 5, GameMode.HARDCORE, 1250, 2, true,
                    loaded.runSeed(), upgraded.snapshot(), loaded.fleet(), 3);
            new ProgressSave(file).save(custom);
            checkJournal(file, 16);
            check(Files.readAllLines(file).get(1).startsWith("20|") && custom.equals(new ProgressSave(file).checkpoint()),
                    "Сохранение модулей и ракет");
            String flag = System.getProperty("galaxy.experimental");
            try {
                System.setProperty("galaxy.experimental","true");
                var mixed = Loadout.STOCK.with(Slot.NOSE, Part.INCENDIARY)
                        .with(Slot.LEFT_WING,Part.INFERNO_LEFT_WING).with(Slot.HULL,Part.INFERNO_HULL)
                        .with(Slot.RIGHT_WING,Part.INFERNO_RIGHT_WING).with(Slot.STERN,Part.INFERNO_STERN)
                        .with(Slot.LEFT_SIDE,Part.ARSENAL_LEFT_SIDE).with(Slot.RIGHT_SIDE,Part.ARSENAL_RIGHT_SIDE);
                mixed = mixed.upgrade(Slot.LEFT_WING).upgrade(Slot.LEFT_WING);
                upgraded.equip(mixed);
                upgraded.damageModule(Slot.LEFT_WING);
                upgraded.onKill(true);
                var queued = new Checkpoint(21, 80, 2, 3, 1, 5, GameMode.HARDCORE, 1250, 2, true,
                        loaded.runSeed(), upgraded.snapshot(), loaded.fleet(), 3);
                new ProgressSave(file).save(queued);
                check(upgraded.eliteChoice() && queued.equals(new ProgressSave(file).checkpoint()), "Награда босса");
                upgraded.restore(GameMode.HARDCORE, new ProgressSave(file).checkpoint().ship());
                check(upgraded.loadout().at(Slot.LEFT_WING).worn() && upgraded.active().fireTier()==4
                        && Files.readAllLines(file).get(1).startsWith("22|"), "Сохранение частичного повреждения");
                upgraded.damageModule(Slot.LEFT_WING);
                var disabled = new Checkpoint(21, 80, 2, 3, 1, 5, GameMode.HARDCORE, 1250, 2, true,
                        loaded.runSeed(), upgraded.snapshot(), loaded.fleet(), 3);
                new ProgressSave(file).save(disabled);
                var resumed = new ProgressSave(file).checkpoint();
                check(disabled.equals(resumed), "Контрольная точка с отключённым крылом");
                upgraded.restore(GameMode.HARDCORE, resumed.ship());
                check(upgraded.loadout().at(Slot.LEFT_WING).broken()
                        && !upgraded.active().installed(Slot.LEFT_WING)
                        && upgraded.loadout().massKg()==mixed.massKg(), "Масса и отказ крыла после загрузки");
                check(upgraded.active().fireTier()==3 && upgraded.active().missileFactor()==5, "Отключение крыла");
                upgraded.repair();
                upgraded.repair();
                check(upgraded.active().equals(mixed) && upgraded.active().fireTier()==4, "Ремонт комплекта");
                var menu = new com.mrtgames.core.screens.menu.PartsMenu(loaded.runSeed(), upgraded);
                var reward = menu.choice();
                check(java.util.Arrays.stream(Slot.values()).anyMatch(slot -> reward.at(slot).rank()==2),
                        "Улучшение редкой детали");
                for (int i=0; i<3; i++) {
                    menu.select(i);
                    check(!menu.choice().equals(mixed),"Награда должна менять сборку");
                    for (Slot slot : Slot.values()) if (!mixed.at(slot).equals(menu.choice().at(slot)))
                        check(menu.choice().at(slot).part().rarity.ordinal() >= Loadout.Rarity.RARE.ordinal(), "Редкость босса");
                }
            } finally {
                if (flag == null) System.clearProperty("galaxy.experimental");
                else System.setProperty("galaxy.experimental",flag);
            }
            upgraded.choosePart(new com.mrtgames.core.screens.menu.PartsMenu(loaded.runSeed(),upgraded).choice());
            int lives = (upgraded.hp()+ShipProgress.HIT-1)/ShipProgress.HIT;
            var ranked = new Checkpoint(21,80,lives,3,1,5,GameMode.HARDCORE,1250,2,true,
                    loaded.runSeed(),upgraded.snapshot(),loaded.fleet(),3);
            new ProgressSave(file).save(ranked);
            checkJournal(file, 18);
            check(Files.readAllLines(file).get(1).startsWith("20|") && ranked.equals(new ProgressSave(file).checkpoint()),
                    "Ранги после выдачи награды");
            upgraded.equip(Loadout.STOCK.with(Slot.HULL,Part.PLASMA_HULL).with(Slot.LEFT_SIDE,Part.PLASMA_LEFT_SIDE));
            var modern = new Checkpoint(21,80,lives,3,1,5,GameMode.HARDCORE,1250,2,true,
                    loaded.runSeed(),upgraded.snapshot(),loaded.fleet(),3);
            new ProgressSave(file).save(modern);
            checkJournal(file, 19);
            check(Files.readAllLines(file).get(1).startsWith("20|") && modern.equals(new ProgressSave(file).checkpoint()),
                    "Новые комплекты без улучшений");
            upgraded.reset(GameMode.NORMAL);
            check(upgraded.stats().refits() == 0, "История нового забега");
            check(upgraded.loadout().equals(Loadout.STOCK), "Новый забег без старых модулей");
            new ProgressSave(file).save(stocked);
            var restored = new Player();
            restored.restoreFromCheckpoint(loaded.ship(), 80, 3, 1, 5, loaded.gameMode(), loaded.ammo(), 2);
            check(restored.collectAmmo() == 40 && restored.getAmmo() == 1290, "Пополнение после загрузки");
            restored.gainAmmo(Integer.MAX_VALUE);
            check(restored.getAmmo() == Integer.MAX_VALUE, "Защита от переполнения боезапаса");
            checkPerks(file);
            checkFaults();
            checkGunJam();
            checkRelativeThrust();
            checkPayload();
            for (var mode : GameMode.values()) {
                var pilot = new Player();
                pilot.resetForNewRun(mode);
                GamePanel.bullets = new ArrayList<>();
                GamePanel.enemies = new ArrayList<>();
                int startingAmmo = mode == GameMode.HARDCORE ? 500 : -1;
                check(pilot.getAmmo() == startingAmmo && pilot.missiles == 1, "Стартовый боезапас");
                pilot.launchMissile();
                pilot.launchMissile();
                check(GamePanel.bullets.size() == 1 && GamePanel.bullets.get(0).missile &&
                        pilot.getAmmo() == startingAmmo && pilot.missiles == 0, "Отдельный расход ракет");
                GamePanel.bullets.get(0).update();
                if (mode != GameMode.HARDCORE) {
                    check(pilot.collectAmmo() == 0 && pilot.volleySize() == 1, "Неограниченная стрельба");
                    Files.writeString(file, "4|210\n7|22|80|3|0|0|3|" + mode + "|0|0|MOUSE|0|0|0|121|0|0|75|1|1|2|1|1|1|1");
                    var old = new ProgressSave(file).checkpoint();
                    check(old != null && old.ammo() == -1 && !old.ship().single(), "Перенос пустого магазина Lab");
                }
                var cp = new Checkpoint(1,0,pilot.getLives(),0,0,3,mode,500,pilot.getArmor(),true,
                        42,pilot.progress().snapshot(),RivalFleet.EMPTY,0);
                new ProgressSave(file).save(cp);
                check(cp.equals(new ProgressSave(file).checkpoint()), "Нулевой запас ракет после загрузки");
            }
            checkHullLinksAndBreach(file);
            PauseCheck.run(new ProgressSave(file));
            com.mrtgames.core.coop.BossRunCheck.run(() -> new ProgressSave(file));
            com.mrtgames.core.coop.PayloadCheck.run(() -> new ProgressSave(file));
            System.out.println("ProgressSave checks passed");
        } finally {
            Files.deleteIfExists(legacy);
            Files.deleteIfExists(score);
            Files.deleteIfExists(file);
            for (GameMode mode : GameMode.values()) Files.deleteIfExists(dir.resolve("progress.sav." + mode + ".scores"));
            Files.delete(dir);
        }
    }

    /** Проверяем реальные попадания и подбор из пустого запаса на десяти последовательных переходах. */
    private static void checkLateGenerationBalance() {
        var pilot = new Player();
        GamePanel.player = pilot;
        var mode = GameMode.HARDCORE;
        pilot.resetForNewRun(mode);
        var ship = pilot.progress();
        var boss = CreateNewEnemies.planFleet(100, RivalFleet.EMPTY, 17).get(0);
        for (int generation = 1; generation <= 10; generation++) {
            ship.earn(ship.xpToEvolution(), 17);
            int before = hitsToDefeat(boss);
            pilot.evolve(ship.evolution().choices(17).get(generation % 3), 17);
            int after = hitsToDefeat(boss);
            check(after >= before && after - before <= Math.max(2, before / 20),
                    "Плавный рост прочности флагмана при смене поколения");
            pilot.restoreFromCheckpoint(ship.snapshot(), 0, 0, 0, 3, mode, 0, 0);
            check(pilot.collectAmmo() == 80 && pilot.getAmmo() == 80, "Полный залп получает 80 патронов");
        }
    }

    private static int hitsToDefeat(ShipSpec spec) {
        var enemy = new Enemy(spec, 100);
        int hits = 0;
        while (!enemy.isDead() && hits < 10000) {
            enemy.hit(100);
            hits++;
        }
        check(enemy.isDead(), "Флагман уязвим на поздних поколениях");
        return hits;
    }

    private static void checkScoreBatching(Path file, Checkpoint wave) throws IOException {
        var clock = new java.util.concurrent.atomic.AtomicLong();
        var profile = new ProgressSave(file, clock::get);
        int start = profile.bestScore();
        String original = Files.readString(file);
        for (int i = 1; i <= 300; i++) {
            profile.updateBestScore(start + i);
            profile.processPending(true);
            clock.addAndGet(3_000_000L);
        }
        clock.set(999_999_999L);
        profile.processPending(true);
        check(profile.bestScore() == start + 300 && original.equals(Files.readString(file)),
                "Счёт в памяти обновляется сразу, файл ещё не изменился");
        clock.incrementAndGet();
        profile.processPending(true);
        var saved = new ProgressSave(file);
        check(saved.bestScore() == start + 300 && wave.equals(saved.checkpoint()),
                "Серия очков записана через секунду от первого изменения вместе с исходной волной");
        profile.updateBestScore(start + 301);
        profile.processPending(false);
        check(new ProgressSave(file).bestScore() == start + 301, "Пауза сохраняет рекорд сразу");
        profile.updateBestScore(start + 302);
        profile.clear(0);
        saved = new ProgressSave(file);
        check(saved.bestScore() == start + 302 && saved.checkpoint() == null, "Поражение сохраняет рекорд");
        profile.updateBestScore(start + 303);
        profile.save(wave);
        saved = new ProgressSave(file);
        check(saved.bestScore() == start + 303 && wave.equals(saved.checkpoint()), "Волна без задержки");
        profile.updateBestScore(start + 304);
        profile.flushPendingWrite();
        check(new ProgressSave(file).bestScore() == start + 304, "Выход до истечения секунды");
        checkNoTemporaryFiles(file);
    }

    private static void checkProfileProtection(Path file, Checkpoint wave) throws IOException {
        String original = Files.readString(file);
        for (String future : new String[]{"5|12345", "4|12345\n23|future"}) {
            Files.writeString(file, future);
            var profile = new ProgressSave(file);
            check(!profile.ready(), "Новая версия должна блокировать запуск");
            profile.updateBestScore(50000);
            profile.save(wave);
            profile.clear(60000);
            profile.processPending(true);
            profile.flushPendingWrite();
            check(future.equals(Files.readString(file)), "Новая версия осталась без изменений");
        }
        Files.writeString(file, original);
        if (!System.getProperty("os.name").startsWith("Windows")) return;
        ProgressSave recovering;
        try (var lock = Files.newByteChannel(file, java.nio.file.StandardOpenOption.READ,
                com.sun.nio.file.ExtendedOpenOption.NOSHARE_READ)) {
            recovering = new ProgressSave(file);
            check(lock.isOpen() && !recovering.ready(), "Временная блокировка чтения");
            recovering.clear(99999);
            recovering.save(wave);
        }
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!recovering.ready() && System.nanoTime() < deadline) {
            recovering.processPending(true);
            java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
        }
        check(recovering.ready() && wave.equals(recovering.checkpoint())
                && original.equals(Files.readString(file)), "Повторное чтение с сохранением волны");
        int score = recovering.bestScore() + 1;
        recovering.updateBestScore(score);
        recovering.flushPendingWrite();
        check(new ProgressSave(file).bestScore() == score, "Запись после восстановления чтения");
    }

    private static void checkHullDamage() {
        var original = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB_PRE);
        var brush = original.createGraphics();
        brush.fillOval(8, 8, 84, 84);
        brush.dispose();
        int[] percent = {100, 76, 75, 51, 50, 26, 25, 11, 10, 1};
        int[] stages = {0, 0, 1, 1, 2, 2, 3, 3, 4, 4};
        var images = new java.util.HashSet<Integer>();
        for (int i = 0; i < percent.length; i++) {
            int stage = HullDamage.stage(percent[i] / 100.0);
            check(stage == stages[i], "Порог повреждения корпуса");
            var sprite = HullDamage.sprite(original, stage);
            check(sprite == HullDamage.sprite(original, stage), "Повторное использование слоя");
            images.add(Arrays.hashCode(sprite.getRGB(0, 0, 100, 100, null, 0, 100)));
            for (int y = 0; y < 100; y++) for (int x = 0; x < 100; x++) {
                check((sprite.getRGB(x,y) >>> 24) == (original.getRGB(x,y) >>> 24), "Контур корпуса");
            }
        }
        check(images.size() == 5 && HullDamage.sprite(original, 0) == original, "Восстановление корпуса");
        var canvas = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = canvas.createGraphics();
        for (Boss boss : Boss.values()) {
            var enemy = new Enemy(new ShipSpec(Role.TANK, 2, Rarity.COMMON, java.util.Set.of(), boss, 0, 42), 1);
            var fx = enemy.breakup();
            var transform = g.getTransform();
            g.translate(200 - enemy.getX(), 200 - enemy.getY());
            int ticks = 1;
            while (!fx.update() && ticks < 60) {
                fx.draw(g);
                ticks++;
            }
            check(ticks == (boss == Boss.NONE ? 32 : 53), "Срок жизни осколков");
            // Одинаковая геометрия не должна связывать таймеры двух взрывов.
            var fresh = enemy.breakup();
            for (int age = 1; age <= ticks; age++)
                check(fresh.update() == (age == ticks), "Повторный распад корпуса " + boss);
            check(!enemy.isDead(), "Отрисовка не наносит урон");
            g.setTransform(transform);
        }
        g.dispose();
    }


    private static void checkDamageMultipliers() {
        var spec = new ShipSpec(Role.TANK, 1, Rarity.COMMON,
                java.util.Set.of(), Boss.NONE, 0, 123L);
        for (int multiplier = 1; multiplier <= 3; multiplier++) {
            for (int shot : new int[]{100, 135, 400}) {
                var enemy = new Enemy(spec, 1);
                if (multiplier >= 2) enemy.setDoubDamage();
                if (multiplier == 3) enemy.setTripleDamage();
                if (multiplier >= 2) enemy.setDoubDamage();
                enemy.hitByShot(shot, BossEncounter.Part.CORE);
                enemy.hit(100, BossEncounter.Part.CORE);
                enemy.hit(200);
                // У танка первой волны 1900 единиц. Оставляем ровно одну.
                enemy.hit(1900 - multiplier * shot - 300 - 1);
                check(!enemy.isDead(), "Завышенный урон или усиленный таран");
                enemy.hit(1);
                check(enemy.isDead(), "Заниженный урон снаряда");
            }
        }
    }

    private static void checkReplacement(Path file, Checkpoint wave) throws IOException {
        var profile = new ProgressSave(file);
        profile.save(wave);
        int start = profile.bestScore();
        if (System.getProperty("os.name").startsWith("Windows")) {
            byte[] original = Files.readAllBytes(file);
            // Обычная блокировка диапазона FileLock не запрещает переименование в Windows.
            try (var reader = Files.newByteChannel(file, java.nio.file.StandardOpenOption.READ,
                    com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE)) {
                check(reader.isOpen(), "Открыт канал с блокировкой замены");
                profile.updateBestScore(start + 1);
                profile.processPending(false);
                profile.clear(start + 2);
                check(Arrays.equals(original, Files.readAllBytes(file)), "Занятый файл должен остаться целым");
                checkNoTemporaryFiles(file);
            }
            // Имитируем кадры Game Over: новых очков и новых событий сохранения нет.
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (Arrays.equals(original, Files.readAllBytes(file)) && System.nanoTime() < deadline) {
                profile.processPending(false);
                java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
            }
            var recovered = new ProgressSave(file);
            check(recovered.bestScore() == start + 2 && recovered.checkpoint() == null,
                    "После снятия блокировки нужно записать последние очки и поражение");
        }
        if (System.getProperty("os.name").startsWith("Windows")) {
            try (var reader = Files.newByteChannel(file, java.nio.file.StandardOpenOption.READ,
                    com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE)) {
                check(reader.isOpen(), "Открыт канал с блокировкой замены");
                profile.save(wave);
            }
            profile.flushPendingWrite();
            check(wave.equals(new ProgressSave(file).checkpoint()), "Волна записана при выходе");
        }
        for (int i = 1; i <= 300; i++) {
            profile.updateBestScore(start + 2 + i);
        }
        profile.flushPendingWrite();
        check(new ProgressSave(file).bestScore() == start + 302, "Последний рекорд при частой записи");
        checkNoTemporaryFiles(file);
    }

    private static void checkNoTemporaryFiles(Path file) throws IOException {
        try (var leftovers = Files.newDirectoryStream(file.getParent(), "progress.sav.*.tmp")) {
            check(!leftovers.iterator().hasNext(), "Временные файлы должны удаляться");
        }
    }

    private static void checkFleet(Path file) {
        var fleet = RivalFleet.EMPTY;
        var ram = new RivalFleet.Meeting(9, RivalFleet.Outcome.RAM, true);
        var shot = new RivalFleet.Meeting(10, RivalFleet.Outcome.GUNFIRE, false);
        var loss = new RivalFleet.Meeting(11, RivalFleet.Outcome.DESTROYED, false);
        for (int id = 1; id <= 3; id++) {
            fleet = fleet.record(new Rival(id, 1, 1, id), id == 1 ? ram : shot);
        }
        fleet = fleet.record(new Rival(1, 1, 2, 1), ram);
        fleet = fleet.record(new Rival(2, 1, 2, 2), shot);
        check(fleet.find(1).trait() == RivalFleet.Trait.EVASIVE &&
                fleet.find(2).trait() == RivalFleet.Trait.PLATED, "Адаптация к истории боёв");
        var point = new Checkpoint(11, 0, 3, 0, 0, 3, GameMode.NORMAL, -1, 0, false,
                44, ShipProgress.legacy(GameMode.NORMAL, 3), fleet);
        new ProgressSave(file).save(point);
        check(point.equals(new ProgressSave(file).checkpoint()), "Сохранение списка и шрамов");
        var fire = fleet.record(new Rival(2, 1, 3, 2), new RivalFleet.Meeting(11, RivalFleet.Outcome.FIRE, true))
                .record(new Rival(2, 1, 4, 2), new RivalFleet.Meeting(12, RivalFleet.Outcome.FIRE, false));
        var specialized = new Checkpoint(13, 0, 3, 0, 0, 3, GameMode.NORMAL, -1, 0, false,
                44, ShipProgress.legacy(GameMode.NORMAL, 3), fire);
        new ProgressSave(file).save(specialized);
        check(specialized.equals(new ProgressSave(file).checkpoint()) &&
                fire.find(2).trait() == RivalFleet.Trait.INSULATED, "Смена тактики и сохранение истории охоты");
        var enemies = new ArrayList<Enemy>();
        CreateNewEnemies.spawnFleet(enemies, 11, fleet, 44);
        check(enemies.stream().filter(e -> e.rivalLevel() > 0).count() == 3, "Три капитана в бою");
        var armored = enemies.stream().filter(e -> e.spec().seed() == 2).findFirst().orElseThrow();
        var reference = new Enemy(armored.spec(), 11);
        int delta = 0;
        while (!reference.isDead()) { reference.hit(); armored.hit(); }
        while (!armored.isDead()) { armored.hit(); delta++; }
        check(delta == 3, "Дополнительные бронепластины после обстрела");
        fleet = fleet.record(fleet.leader(), loss);
        check(fleet.active().size() == 2 && fleet.find(2).dead() && fleet.leader().shipSeed() == 1,
                "Гибель лидера и преемник");
        for (int id = 4; id < 20; id++) {
            var next = new Rival(1, 1, 1, id);
            fleet = fleet.record(next, ram).record(next, loss);
        }
        check(fleet.entries().size() == 10 && fleet.active().size() == 2, "Ограниченный архив");
    }

    private static void checkFaults() {
        var player = new Player();
        check(ShipFault.from(Role.SCOUT) == null, "Разведчик не повреждает системы");
        check(ShipFault.from(Role.TANK) == ShipFault.DRIVE, "Повреждение двигателя");
        check(ShipFault.from(Role.INTERCEPTOR) == ShipFault.MANEUVER, "Повреждение манёвровых систем");
        for (var mode : GameMode.values()) {
            for (var fault : ShipFault.values()) {
                player.resetForNewRun(mode);
                for (int i = 0; i < mode.getStartingArmor(); i++) player.takeDamage(fault);
                check(player.fault() == null && player.progress().hp() == player.progress().maxHp(), "Защита бронёй");
                player.takeDamage(fault);
                check(player.fault() == fault, "Удар по корпусу");
                for (int i = 1; i < fault.duration; i++) player.update();
                check(player.faultTicks() == 1, "Таймер повреждения");
                player.takeDamage(ShipFault.DRIVE);
                check(player.fault() == fault && player.faultTicks() == 1, "Без продления и замены");
                player.update();
                check(player.fault() == null, "Автовосстановление");
                player.gainLife();
                player.takeDamage(fault);
                player.gainLife();
                check(player.fault() == null && player.faultTicks() == 0, "Ремонт");
                player.takeDamage(fault);
                player.resetForNewRun(mode);
                check(player.fault() == null, "Сброс в новом забеге");
            }
        }
        for (var fault : java.util.List.of(ShipFault.DRIVE, ShipFault.MANEUVER)) {
            player.resetForNewRun(GameMode.NORMAL);
            player.takeDamage();
            player.takeDamage(fault);
            player.setUp(true);
            var reference = new Player();
            reference.setUp(true);
            GamePanel.mouseX = reference.getX();
            GamePanel.mouseY = 0;
            int frames = fault == ShipFault.DRIVE ? 100 : 35;
            for (int i = 0; i < frames; i++) {
                reference.update();
                player.update();
            }
            check(player.getY() > reference.getY(), "Влияние неисправности на движение");
        }
    }

    private static void checkHullLinksAndBreach(Path file) throws IOException {
        var player = new Player();
        var ship = player.progress();
        for (var hull : Evolution.Hull.values()) {
            var profile = new ShipProgress.Snapshot(java.util.List.of(1,1,1,1,1,1), 0, 60, false,
                    java.util.List.of(hull, hull));
            ship.restore(GameMode.NORMAL, profile);
            for (var perk : Perk.ALL) {
                check(ship.effectivePerk(perk) == 0, "Связь требует подбора");
                while (ship.upgrade(perk)) { }
                check(ship.effectivePerk(perk) == (hull.affinity() == perk ? 5 : 3), "Предел связи");
            }
        }
        player.resetForNewRun(GameMode.NORMAL);
        var ram = new ShipSpec(Role.BERSERKER, 3, Rarity.COMMON,
                java.util.Set.of(), Boss.NONE, 0, 15);
        player.takeImpact(ram, 35);
        check(ship.scars() == 0 && ship.breachThroughWave() == 0, "Броня защитила обшивку");
        player.takeImpact(ram, 35);
        int hp = ship.hp();
        for (int i = 0; i < 120; i++) player.update();
        check(ship.hp() == hp - 1 && ship.scars() == 1, "Утечка и след на корпусе");
        ship.beginWave(36);
        var point = new Checkpoint(36, 0, player.getLives(), 0, 0, 3, GameMode.NORMAL,
                -1, 0, false, null, 123, ship.snapshot());
        new ProgressSave(file).save(point);
        var loaded = new ProgressSave(file).checkpoint();
        check(point.equals(loaded), "Повреждения в контрольной точке");
        player.restoreFromCheckpoint(loaded.ship(), 0, 0, 0, 3, GameMode.NORMAL, -1, 0);
        ship.beginWave(36);
        check(ship.breachThroughWave() == 36 && ship.scars() == 1, "Продолжение той же волны");
        for (int i = 0; i < hp * 120; i++) ship.tick();
        check(ship.hp() == 1, "Утечка оставляет шанс спастись");
        ship.beginWave(37);
        check(ship.breachThroughWave() == 0, "Герметизация после второй волны");
        ship.breach(38);
        player.gainLife();
        check(ship.breachThroughWave() == 0 && ship.scars() == 1, "Ремонт сохраняет боевой шрам");
        player.setShifting(true);
        player.takeDamage(ShipFault.from(Role.PHANTOM));
        player.setShifting(true);
        check(!player.getShifting() && player.energyPercent()==75, "ЭМИ разряжает накопитель и отключает рывок");
        for (int i = 0; i < ShipFault.EMP.duration; i++) player.update();
        player.setShifting(true);
        check(player.getShifting(), "Рывок доступен после ЭМИ");
        player.resetForNewRun(GameMode.NORMAL);
        check(ship.scars() == 0 && ship.breachThroughWave() == 0, "Целая обшивка в новом забеге");
        Files.writeString(file, "4|420\n11|9|40|3|0|0|3|NORMAL|-1|1|MOUSE|0|0|0|121|0|0|75|0|1|1|1|1|1|1|0|-|1|2|3|0|5|1");
        var old = new ProgressSave(file).checkpoint().ship();
        check(old.breachThroughWave() == 0 && old.scars() == 0 && old.kills() == 5, "Перенос версии 11");
    }

    private static void checkPayload() {
        var pilot = new Player();
        GamePanel.bullets = new ArrayList<>();
        for (var mode : GameMode.values()) {
            pilot.resetForNewRun(mode);
            double initialSpeed = pilot.cruiseSpeed();
            check(pilot.thrustFactor() == 1 && pilot.payloadKg() == (mode.hasLimitedAmmo() ? 60 : 10),
                    "Стартовая нагрузка");
            pilot.launchMissile();
            check(pilot.cruiseSpeed() > initialSpeed, "Ускорение после пуска");
            pilot.missiles = 2;
            double loadedSpeed = pilot.cruiseSpeed();
            check(loadedSpeed < initialSpeed, "Вес второй ракеты");
            pilot.missiles = 1;
            pilot.gainAmmo(100);
            check(pilot.cruiseSpeed() == (mode.hasLimitedAmmo() ? loadedSpeed : initialSpeed),
                    "Масса ста патронов равна массе ракеты только в Hardcore");
            pilot.missiles = Integer.MAX_VALUE;
            pilot.gainAmmo(Integer.MAX_VALUE);
            check(pilot.thrustFactor() >= .70 && pilot.cruiseSpeed() >= .85 * initialSpeed,
                    "Корабль остаётся управляемым с большим запасом");
        }
    }

    private static void checkRelativeThrust() {
        for (var mode : GameMode.values()) checkRelativeThrust(mode);
    }

    private static void checkRelativeThrust(GameMode mode) {
        for (int[] facing : new int[][]{{0,-1},{1,0},{0,1},{-1,0}}) {
            for (int key = 0; key < 4; key++) {
                var pilot = new Player();
                pilot.resetForNewRun(mode);
                pilot.setWorldRelative(false);
                int x = pilot.getX(), y = pilot.getY();
                GamePanel.mouseX = x + 120 * facing[0];
                GamePanel.mouseY = y + 3 + 120 * facing[1];
                pilot.setUp(key == 0);
                pilot.setDown(key == 1);
                pilot.setRight(key == 2);
                pilot.setLeft(key == 3);
                for (int tick = 0; tick < 16; tick++) pilot.update();
                int dx = pilot.getX() - x, dy = pilot.getY() - y;
                int forward = dx * facing[0] + dy * facing[1];
                int right = dy * facing[0] - dx * facing[1];
                check(switch (key) {
                    case 0 -> forward > 0;
                    case 1 -> forward < 0;
                    case 2 -> right > 0;
                    default -> right < 0;
                }, "Тяга относительно корабля " + mode);
            }
        }
    }

    private static void checkGunJam() {
        var player = new Player();
        var ship = new ShipProgress.Snapshot(java.util.List.of(1, 5, 1, 1, 1, 1), 0, 75, false);
        for (int ammo = 0; ammo <= 6; ammo++) {
            player.restoreFromCheckpoint(ship, 0, 0, 0, 3, GameMode.HARDCORE, ammo, 0);
            player.takeDamage(ShipFault.GUN_JAM);
            check(player.volleySize() == Math.min(ammo, 4), "Повреждённый залп и доступные патроны");
            player.progress().toggleFire();
            check(player.volleySize() == Math.min(ammo, 1), "Одиночный выстрел при повреждении");
            player.progress().toggleFire();
            player.gainLife();
            check(player.volleySize() == Math.min(ammo, 5), "Восстановление залпа");
        }
    }

    private static void checkPerks(Path file) throws IOException {
        Files.writeString(file, "4|420\n9|9|40|3|0|0|3|NORMAL|-1|1|MOUSE|0|0|0|121|0|0|75|0|1|1|1|1|1|1|0|-");
        var ship = new ShipProgress();
        ship.restore(GameMode.NORMAL, new ProgressSave(file).checkpoint().ship());
        for (var perk : Perk.ALL) check(ship.perk(perk) == 0, "Старый профиль без бонусов");
        var ordinary = new Bullet(0, 399, 200, ship);
        check(ordinary.update(), "Без рикошета");
        ship.upgrade(Perk.PIERCE);
        ship.upgrade(Perk.BOUNCE);
        var shot = new Bullet(0, 399, 200, ship);
        var first = new Enemy(ShipSpec.drone(100), 1);
        var second = new Enemy(ShipSpec.drone(200), 1);
        check(shot.registerHit(first) && !shot.isConsumed(), "Пробитие");
        check(shot.bounceFrom(first) && !shot.registerHit(first), "Повтор после отскока");
        check(shot.registerHit(second) && !shot.isConsumed(), "Пробитие после отскока");
        check(shot.registerHit(new Enemy(ShipSpec.drone(300),1)) && shot.isConsumed(), "Третья цель");
        for (var perk : Perk.ALL) {
            for (int i = ship.perk(perk); i < Perk.LIMIT; i++) check(ship.upgrade(perk), "Улучшение");
            check(!ship.upgrade(perk), "Лимит бонуса");
        }
        check(ship.repairFromScrap() == 15 && ship.repairFromScrap() == 10, "Ремонт без переполнения");
        ship.earn(ship.xpToEvolution(), 121);
        ship.evolve(ship.evolution().choices(121).get(0), 121);
        var point = new Checkpoint(10, 9, (ship.hp()+24)/25, 0, 0, 3, GameMode.NORMAL,
                -1, 1, false, null, 121, ship.snapshot());
        new ProgressSave(file).save(point);
        var saved = new ProgressSave(file).checkpoint();
        check(point.equals(saved), "Профиль с бонусами");
        ship.restore(GameMode.NORMAL, saved.ship());
        for (var perk : Perk.ALL) check(ship.perk(perk) == Perk.LIMIT, "Бонусы после эволюции");
        ship.reset(GameMode.NORMAL);
        for (var perk : Perk.ALL) check(ship.perk(perk) == 0, "Сброс при новом забеге");
    }

    private static void checkEvolution(Path file) throws IOException {
        long seed = 71924;
        Files.writeString(file, "4|420\n8|9|40|3|0|0|3|NORMAL|-1|1|MOUSE|0|0|0|121|0|0|75|0|1|1|1|1|1|1|0");
        check(new ProgressSave(file).checkpoint().ship().history().isEmpty(), "Переход с версии 8");
        var seen = EnumSet.noneOf(Evolution.Hull.class);
        for (var mode : GameMode.values()) {
            var player = new Player();
            player.resetForNewRun(mode);
            var ship = player.progress();
            for (int mark = 1; mark <= 50; mark++) {
                ship.earn(ship.xpToEvolution() - 1, seed);
                check(ship.level() == 35 * mark && !ship.ready(), "Порог эволюции");
                ship.earn(8, seed);
                var options = ship.evolution().choices(seed);
                check(ship.ready() && options.stream().distinct().count() == 3, "Три разных корпуса");
                check(mark == 1 || !options.contains(ship.evolution().current()), "Смена корпуса");
                var next = ship.evolution().with(options.get(0));
                int hp = ship.previewHp(next), armor = ship.previewArmor(next);
                player.evolve(options.get(0), seed);
                seen.add(options.get(0));
                check(ship.level() == 35 * mark + 1 && ship.xp() == 7, "Перенос опыта");
                check(ship.maxHp() == hp && ship.maxArmor() == armor, "Совпадение с предпросмотром");
                check(ship.evolution().size() <= 1.25 && player.volleySize() == 5, "Ограничения размера и залпа");
                ship.onKill(true);
                ship.onKill(false);
                var cp = new Checkpoint(mark, 1, player.getLives(), 0, 0, 3, mode,
                        player.getAmmo(), player.getArmor(), false, null, seed, ship.snapshot());
                new ProgressSave(file).save(cp);
                var loaded = new ProgressSave(file).checkpoint();
                check(cp.equals(loaded), "История корпусов после загрузки");
                ship.restore(mode, loaded.ship());
                check(ship.evolution().choices(seed).equals(next.choices(seed)), "Повторяемость вариантов");
            }
            player.resetForNewRun(mode);
            check(ship.evolution().mark() == 1 && ship.level() == 1 && ship.kills() == 0 && ship.bosses() == 0, "Сброс поколений и статистики");
        }
        check(seen.size() == Evolution.Hull.values().length, "Доступны все модификации");
        var player = new Player();
        var ship = player.progress();
        var saved = new ShipProgress.Snapshot(java.util.List.of(1, 1, 1, 1, 1, 1), 0, 50, false,
                java.util.List.of(Evolution.Hull.GUARDIAN, Evolution.Hull.REAPER, Evolution.Hull.SINGULARITY));
        player.restoreFromCheckpoint(saved, 0, 0, 0, 3, GameMode.NORMAL, -1, 0);
        ship.onKill(true);
        check(ship.bosses() == 1 && ship.kills() == 1, "Учёт уничтоженного босса");
        check(ship.hp() == 51, "Ремонт за победу");
        for (int i = 0; i < 1200; i++) player.update();
        check(player.getArmor() == 1, "Восстановление пластины");
        var token = new PowerUp(1, 150, 150);
        for (int tick = 0; tick < 24; tick++) {
            token.attract(200, 150, ship.evolution().count(Evolution.Hull.SINGULARITY));
            token.update();
        }
        check(token.getX() > 190, "Притяжение бонусов");
    }

    private static void checkShip(Path file) throws IOException {
        Files.writeString(file, "4|420\n6|9|40|10|0|0|3|NORMAL|-1|0|MOUSE|0|0|0|121|0");
        var old = new ProgressSave(file).checkpoint();
        check(old.ship().hp() == 250 && old.ship().maxHp(GameMode.NORMAL) >= 250, "Старые бонусные жизни");
        var player = new Player();
        var ship = player.progress();
        for (GameMode mode : GameMode.values()) {
            player.resetForNewRun(mode);
            int start = ship.hp();
            check(ship.level() == 1 && ship.xp() == 0 && ship.notice() == null && !ship.single(), "Сброс");
            for (int i = 0; i < mode.getStartingArmor(); i++) player.takeDamage();
            check(ship.hp() == start && player.getArmor() == 0, "Броня до корпуса");
            player.takeDamage();
            check(ship.hp() == start - 25, "Урон корпусу");
            ship.earn(53, 121);
            check(ship.level() == 3 && ship.xp() == 3 && ship.notice() != null, "Два уровня за победу");
            ship.toggleFire();
            check(ship.single() == mode.hasLimitedAmmo(), "Одиночный огонь");
            var point = new Checkpoint(11, 90, player.getLives(), 0, 0, 3, mode,
                    player.getAmmo(), 0, true, null, 121, ship.snapshot());
            new ProgressSave(file).save(point);
            var restored = new ProgressSave(file).checkpoint();
            check(point.equals(restored), "Загрузка всех систем");
            var copy = new ShipProgress();
            copy.restore(mode, restored.ship());
            ship.earn(1000, 121);
            copy.earn(1000, restored.runSeed());
            check(ship.snapshot().equals(copy.snapshot()), "Повторяемость улучшений после загрузки");
            ship.earn(Integer.MAX_VALUE, 121);
            for (var system : ShipProgress.SYSTEMS) check(ship.rank(system) == system.limit, "Предел " + system);
            check(ship.level() == ShipProgress.LEVELS_PER_MARK && ship.ready(), "Максимальный уровень");
            check(ship.hp() == start - 25 && player.getArmor() == 0, "Рост вместимости без лечения");
            for (int i = 0; i < 20; i++) player.gainLife();
            check(ship.hp() == ship.maxHp() && player.gainArmor(50) == ship.maxArmor(), "Лимиты ремонта");
            check(player.damagePercent() == 235, "Мощность");
            if (mode.hasLimitedAmmo()) {
                check(player.volleySize() == 1, "Экономия патронов");
                ship.toggleFire();
                check(player.volleySize() == 5, "Полный залп");
                player.restoreFromCheckpoint(ship.snapshot(), 0, 0, 0, 3, mode, 2, 0);
                check(player.volleySize() == 2, "Осталось два патрона");
            }
        }
        Files.writeString(file, "4|420\n7|9|40|1|0|0|3|NORMAL|-1|0|MOUSE|0|0|0|121|0|0|25|0|99|1|1|1|1|1");
        var broken = new ProgressSave(file);
        check(broken.checkpoint() == null && broken.bestScore() == 420, "Некорректный уровень системы");
    }

    private static void checkEndlessWaves(Path file) throws IOException {
        var enemies = new ArrayList<Enemy>();
        var styles = EnumSet.noneOf(Enemy.Style.class);
        var roles = EnumSet.noneOf(Role.class);
        var rarities = EnumSet.noneOf(Rarity.class);
        var traits = EnumSet.noneOf(Mod.class);
        long seed = -92736110934985L;
        int previousWave = 0;
        var previousEvent = WaveEvent.NONE;
        var gaps = new java.util.HashSet<Integer>();
        check(!CreateNewEnemies.planFleet(100, RivalFleet.EMPTY, seed).equals(CreateNewEnemies.planFleet(100, RivalFleet.EMPTY, seed+1)), "Новый забег");
        for (int wave = 1; wave <= 10000; wave++) {
            enemies.clear();
            var plan = CreateNewEnemies.planFleet(wave, RivalFleet.EMPTY, seed);
            CreateNewEnemies.spawnFleet(enemies, wave, RivalFleet.EMPTY, seed);
            check(plan.equals(enemies.stream().map(Enemy::spec).toList()), "Повторяемость состава");
            Boss expected = wave % 100 == 0 ? Boss.FLAGSHIP : wave % 25 == 0 ? Boss.DREADNOUGHT
                    : wave % 10 == 0 ? Boss.MINI : Boss.NONE;
            check(plan.get(0).boss() == expected, "Расписание боссов");
            var event = WaveEvent.at(wave,seed);
            if (event != WaveEvent.NONE) {
                check(event != previousEvent, "Чередование событий");
                int gap = wave - previousWave;
                check(gap >= 3 && gap <= 7, "Интервал событий");
                gaps.add(gap);
                previousWave = wave;
                previousEvent = event;
                if (event==WaveEvent.ELITE)
                    check(plan.stream().filter(v->v.rarity().ordinal()>=3 && v.boss()==Boss.NONE).count()>=2,"Элитное звено");
            }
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
        check(gaps.size() == 5 && previousWave >= 9994, "Все интервалы от трёх до семи волн");
        check(styles.size() == Enemy.Style.values().length, "Разновидности врагов");
        check(roles.size() == Role.values().length && rarities.size() == 5 && traits.size() == 8, "Полнота генерации");
        Files.writeString(file, "4|120\n4|22|80|2|3|1|5|HARDCORE|70|2|MOUSE|3|2|1");
        check(new ProgressSave(file).checkpoint().rival().level() == 1, "Старый профиль соперника");
        check(new ProgressSave(file).checkpoint().rival().name().equals("NOVA-2"), "Позывной без ключа");
        var names = new java.util.HashSet<String>();
        for (int key = 1; key <= 1000; key++) {
            String name = new Rival(3, 2, 1, key).name();
            check(name.matches("[A-Z]{3,6}-[0-9]{2}"), "Формат позывного");
            names.add(name);
        }
        check(names.size() >= 980, "Разнообразие позывных одного типа");
        Files.writeString(file, "4|120\n7|22|80|2|3|1|5|HARDCORE|70|2|MOUSE|3|2|3|121|81542|0|50|0|1|1|1|1|1|1");
        check(new ProgressSave(file).checkpoint().rival().title() == Rival.Title.ELUSIVE, "Три старых отступления");
        var fighter = new ShipSpec(Role.FIGHTER, 1, Rarity.COMMON,
                java.util.Set.of(), Boss.NONE, 0, 81542L);
        Enemy survivor = new Enemy(fighter, 1);
        survivor.hit();
        check(survivor.retreatAfterHit(null, true).title() == Rival.Title.BREAKER, "Разбил пластину");
        check(survivor.retreatAfterHit(null, false).title() == Rival.Title.RAIDER, "Повредил корпус");
        for (int i = 0; i < 5; i++) survivor.hit();
        Rival rival = survivor.retreatAfterHit(null, false);
        check(rival.title() == Rival.Title.UNDYING, "Выжил с одной единицей прочности");
        survivor.hit();
        check(survivor.retreatAfterHit(null, false) == null, "Погибший не получает прозвище");
        String callsign = rival.name();
        var late = new Checkpoint(10000, 4000, 2, 3, 1, 5, GameMode.HARDCORE, 70, 2, true, rival, seed);
        new ProgressSave(file).save(late);
        check(late.equals(new ProgressSave(file).checkpoint()), "Возвращение соперника после загрузки");
        check(callsign.equals(new ProgressSave(file).checkpoint().rival().name()), "Позывной после загрузки");
        for (int level = 1; level <= Rival.MAX_LEVEL; level++) {
            check(rival.title() == Rival.Title.UNDYING, "Прозвище сохраняется после возвращения");
            check(callsign.equals(rival.name()), "Позывной при повторной встрече");
            enemies.clear();
            CreateNewEnemies.spawnFleet(enemies, 21 + level, RivalFleet.legacy(rival), seed);
            Enemy captain = enemies.get(0);
            check(captain.spec().seed() == 81542L, "Постоянный облик соперника");
            check(captain.rivalLevel() == level && captain.getType() == fighter.role().ordinal() + 1, "Уровень соперника");
            check(enemies.get(1).retreatAfterHit(rival, false) == null, "Только один соперник");
            captain.hit();
            rival = captain.retreatAfterHit(rival, false);
        }
        check(rival == null, "Предел отступлений");
        checkCombat(seed);
        checkBosses(seed);
    }

    /** Проверяем реальное появление на поле, время предупреждения, переходы и отключение секций. */
    private static void checkBosses(long seed) {
        for (int wave : new int[]{10, 25, 100}) {
            var plans = new java.util.HashSet<java.util.List<BossEncounter.Phase>>();
            for (int i = 0; i < 12; i++) {
                var spec = CreateNewEnemies.planFleet(wave, RivalFleet.EMPTY, seed + i).get(0);
                var enemy = new Enemy(spec, wave);
                var fight = enemy.boss();
                plans.add(fight.phases());
                check(fight.phases().equals(new Enemy(spec, wave).boss().phases()), "Повторяемость фаз");
                check(fight.phases().size() == spec.boss().ordinal() + 1, "Число фаз");
                GamePanel.player = new Player();
                GamePanel.enemies.clear();
                GamePanel.enemies.add(enemy);
                for (int t = 0; t < 800 && fight.clock() == 0; t++) enemy.update();
                check(fight.warning(), "Вход в бой");
                for (int phase = 0; phase < fight.phases().size(); phase++) {
                    check(fight.phase() == phase && fight.clock() == 1, "Начало фазы");
                    for (int tick = 0; tick < BossEncounter.WARNING; tick++) {
                        check(fight.warning() && !fight.active(), "Время на реакцию");
                        enemy.update();
                    }
                    check(fight.active() && !fight.warning(), "Приём после предупреждения");
                    if (phase == 0 && wave == 100) check(GamePanel.enemies.size() == 4, "Группа дронов");
                    for (int hit = 0; hit < 500 && !enemy.isDead() && fight.phase() == phase; hit++) {
                        enemy.hit();
                        enemy.update();
                    }
                }
                check(enemy.isDead(), "Победа через центральный корпус");
                enemy = new Enemy(spec, wave);
                fight = enemy.boss();
                for (int sign : new int[]{1,-1}) {
                    if (sign==1 && spec.boss()==Boss.MINI) continue;
                    double targetY=enemy.getY()+sign*.55*enemy.getR();
                    var module = sign<0 ? BossEncounter.Part.SHIELD : spec.boss()==Boss.FLAGSHIP
                            ? BossEncounter.Part.HANGAR : BossEncounter.Part.TURRET;
                    check(enemy.contact(enemy.getX(),targetY,1)==module,"Попадание в секцию");
                    for (int n=0; n<500 && enemy.contact(enemy.getX(),targetY,1)==module; n++) enemy.hit(100,module);
                    check(!enemy.isDead() && enemy.contact(enemy.getX(),targetY,1)==BossEncounter.Part.CORE,"Открыта обшивка");
                    check(sign<0 ? fight.projector()==0 : !fight.signatureEnabled(),"Отключена способность");
                }
                for (int side : new int[]{-1, 1}) {
                    double x = enemy.getX() + side * .7 * enemy.getR();
                    var part = enemy.contact(x, enemy.getY(), 2);
                    check(part == (side < 0 ? BossEncounter.Part.ENGINE : BossEncounter.Part.REACTOR), "Борт");
                    for (int n = 0; n < 500 && enemy.contact(x, enemy.getY(), 2) == part; n++) enemy.hit(100, part);
                    check(!enemy.isDead() && enemy.contact(x, enemy.getY(), 2) == BossEncounter.Part.MISS,
                            "Разрушенный модуль больше не участвует в столкновении");
                }
                check(!fight.signatureEnabled() && fight.engine() == 0, "Обе секции отключены");
            }
            check(plans.size() > 1, "Разные забеги дают разные фазы");
        }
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
                CreateNewEnemies.spawnFleet(fleet, wave, RivalFleet.EMPTY, seed);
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
