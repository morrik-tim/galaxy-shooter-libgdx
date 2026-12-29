package com.mrtgames.core.verification.balance;

import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.SimulationFixture;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.RunStats.Key;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.menu.PartsMenu;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import static com.mrtgames.core.coop.GamePanel.*;

/** Непрерывный забег от первой волны. Бот управляет кораблём только через игровые команды. */
public final class RunBalance {
    private static final int LAST = Integer.getInteger("galaxy.lastWave", 400);
    private static final int SAMPLES = Integer.getInteger("galaxy.samples", 4);
    private static final int LIMIT = 120 * 60;
    private static final Loadout.SetName[] SETS = Loadout.SetName.values();
    private int style;
    private double lastX, lastY;
    private Enemy previous;
    private double targetX, targetY;

    public static void main(String[] args) {
        if (!GameDataDirectory.resolve("progress.sav").getParent().endsWith("run-balance"))
            throw new IllegalStateException("Нужна отдельная папка теста");
        var profile = new ProgressSave();
        var sim = SimulationFixture.start(profile);
        SimulationFixture.resize(1920, 1080);
        for (var mode : GameMode.values()) {
            while (getSelectedMode() != mode) toggleSelectedMode();
            for (int i = 0; i < SAMPLES; i++) for (int build = 0; build < 3; build++) {
                restartRun();
                if (getGameMode() != mode || !profile.ready()) throw new AssertionError("Профиль");
                new RunBalance().run(sim, profile, mode, 2389L + i, build);
            }
        }
        profile.flushPendingWrite();
    }

    private void run(GameSimulation sim, ProgressSave profile, GameMode mode, long seed, int build) {
        style = build;
        sim.resumeAtWave(1, RivalFleet.EMPTY, seed);
        lastX = player.getX();
        lastY = player.getY();
        var ship = player.progress();
        int elapsed = 0;
        double peakKg = 0, minThrust = Double.MAX_VALUE;
        int bossTicks = 0;
        int wave = 0, ticks = 0, mk4 = 0, mk5 = 0, empty = 0, firstDry = 0, longest = 0, dry = 0, maxSet = 0;
        while (!player.isDead() && wave <= LAST && ticks < LIMIT) {
            if (ship.ready()) player.evolve(ship.evolution().choices(seed).get(0), seed);
            if (mk4 == 0 && ship.evolution().mark() >= 4) mk4 = wave;
            if (mk5 == 0 && ship.evolution().mark() >= 5) mk5 = wave;
            while (ship.awaitingPart()) {
                var menu = new PartsMenu(seed, ship);
                var best = menu.choice();
                for (int i = 1; i < 3; i++) {
                    menu.select(i);
                    if (value(menu.choice()) > value(best)) best = menu.choice();
                }
                ship.choosePart(best);
                for (var set : SETS) maxSet = Math.max(maxSet, best.count(set));
            }
            if (ticks % 30 == 0) {
                peakKg = Math.max(peakKg, player.payloadKg());
                minThrust = Math.min(minThrust, player.thrustFactor());
            }
            for (int i = 0; i < enemies.size(); i++) {
                if (enemies.get(i).boss() != null) {
                    bossTicks++;
                    break;
                }
            }
            steer(mode, ticks);
            sim.update();
            ticks++;
            elapsed++;
            if (wave != sim.getWaveNumber()) {
                if (wave % 200 == 0 || wave == LAST) {
                    var stats = ship.stats();
                    System.out.printf("DETAIL,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                            mode, seed, style, wave, elapsed, stats.get(Key.FIRED), player.getAmmo(),
                            stats.get(Key.REPAIRED), stats.get(Key.GUN), stats.get(Key.MISSILE),
                            stats.get(Key.BLAST), stats.get(Key.FIRE), stats.get(Key.RAM), ship.evolution().mark());
                }
                if (wave == 200) System.out.printf("HALF,%s,%d,%d,%d,%d,%d%n",
                        mode, seed, ship.level(), ship.evolution().mark(), player.getAmmo(), empty);
                if (bossTicks > 0) System.out.printf("BOSS_TIME,%s,%d,%d,%d,%d,%d%n",
                        mode, seed, style, wave, ship.evolution().mark(), bossTicks);
                bossTicks = 0;
                wave++;
                ticks = 0;
                var point = profile.checkpoint();
                if (wave != sim.getWaveNumber() || point == null || point.waveNumber() != wave
                        || point.runSeed() != seed || point.gameMode() != mode)
                    throw new AssertionError("Контрольная точка " + wave);
            }
            if (player.getAmmo() == 0) {
                if (!mode.hasLimitedAmmo()) throw new AssertionError("Боезапас вне Hardcore");
                if (firstDry == 0) firstDry = wave;
                empty++;
                longest = Math.max(longest, ++dry);
            } else dry = 0;
        }
        if (player.isDead() && profile.checkpoint() != null) throw new AssertionError("Сохранение после гибели");
        System.out.printf("OUTCOME,%s,%d,%d,%d,%d%n", mode, seed, style, Math.min(wave, LAST), elapsed);
        System.out.printf(java.util.Locale.ROOT, "PAYLOAD,%s,%d,%d,%.2f,%.4f%n", mode, seed, style, peakKg, minThrust);
        String end = player.isDead() ? "dead" : wave > LAST ? "clear" : "timeout";
        if (ticks >= LIMIT && previous != null)
            System.out.printf("STALL,%s,%d,%d,%s,%d,%d,%.0f,%.0f,%d%n", mode, seed, wave, previous.spec().role(),
                    player.getX(), player.getY(), previous.getX(), previous.getY(), enemies.size());
        System.out.printf("RUN,%s,%d,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                mode, seed, end, Math.min(wave, LAST), ship.level(), ship.evolution().mark(), ship.stats().get(Key.SWAPS),
                maxSet, ship.stats().get(Key.FIRED), player.getAmmo(), firstDry, empty, longest, ship.bosses(), mk4, mk5);
    }

    // Предпочитаем пороги комплектов и модернизацию, не заглядывая в следующие награды.
    private int value(Loadout gear) {
        int result = 0;
        for (var set : SETS) result += 5 * gear.tier(set);
        for (var slot : Loadout.Slot.values()) if (gear.active().installed(slot))
            result += 4 + gear.at(slot).rank();
        return result + switch (style) {
            case 1 -> (int)Math.round(100 * gear.damageFactor());
            case 2 -> (int)Math.round(100 * gear.thrustFactor() - gear.massKg() * .25);
            default -> 0;
        };
    }

    private void steer(GameMode mode, int ticks) {
        double x = player.getX(), y = player.getY();
        Enemy target = null;
        double distance = Double.MAX_VALUE;
        for (var enemy : enemies) {
            double d = Math.hypot(enemy.getX() - x, enemy.getY() - y);
            if (d < distance) { distance = d; target = enemy; }
        }
        double dx = fieldWidth() * .5 - x, dy = HEIGHT * .5 - y;
        double aimX = 0, aimY = -1;
        if (target != null) {
            double lead = target == previous ? Math.min(45, distance / 7) : 0;
            aimX = target.getX() - x + lead * (target.getX() - targetX);
            aimY = target.getY() - y + lead * (target.getY() - targetY);
            targetX = target.getX();
            targetY = target.getY();
            double range = Math.max(1, distance);
            dx = (targetX - x) * (1 - 170 / range);
            dy = (targetY - y) * (1 - 170 / range);
            if (distance < 220) {
                dx -= 65 * (targetY - y) / range;
                dy += 65 * (targetX - x) / range;
            }
        }
        previous = target;
        boolean low = mode.hasLimitedAmmo() && player.getAmmo() < 100;
        if (mode.hasLimitedAmmo() && low != player.progress().single()) player.progress().toggleFire();
        double nearest = low ? Double.MAX_VALUE : target == null ? 520 : 210;
        if (distance > 95 || player.getAmmo() == 0) for (var item : powerUps) {
            if (low && item.getType() != PowerUp.TYPE_AMMO) continue;
            double d = Math.hypot(item.getX() - x, item.getY() - y);
            if (d < nearest) {
                nearest = d;
                dx = item.getX() - x;
                dy = item.getY() - y;
            }
        }
        mouseX = (int) Math.round(x + aimX);
        mouseY = (int) Math.round(y + aimY);
        player.setFiring(target != null && distance < 450);
        if (target != null && ticks % 120 == 0 && (target.boss() != null || enemies.size() >= 4))
            player.launchMissile();
        // Переводим направление движения из координат поля в систему корабля с учётом инерции.
        dx = Math.max(40, Math.min(fieldWidth() - 40, x + dx)) - x - 18 * (x - lastX);
        dy = Math.max(40, Math.min(HEIGHT - 40, y + dy)) - y - 18 * (y - lastY);
        lastX = x;
        lastY = y;
        double forward = dx * aimX + dy * aimY;
        double side = dy * aimX - dx * aimY;
        double threshold = Math.hypot(aimX, aimY) * 4;
        player.setUp(forward > threshold);
        player.setDown(forward < -threshold);
        player.setRight(side > threshold);
        player.setLeft(side < -threshold);
    }
}
