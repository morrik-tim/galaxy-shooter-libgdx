package com.mrtgames.core.simulation;

import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.Role;
import com.mrtgames.core.simulation.combat.EnemyFire;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.sun.management.ThreadMXBean;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

import static com.mrtgames.core.coop.GamePanel.enemies;

/** Изолируем логику флота и выстрелов от генерации, столкновений с пулями игрока и отрисовки. */
public final class FleetProfile {
    private FleetProfile() {}

    private static void deploy(int wave, int seed, boolean squad) {
        enemies.clear();
        if (!squad) {
            CreateNewEnemies.spawnFleet(enemies, wave, RivalFleet.EMPTY, seed);
            return;
        }
        // Искусственный состав с повышенной долей ролей, которым нужен поиск союзников.
        Role[] roles = {Role.SUPPORT, Role.GUARDIAN, Role.TANK, Role.ENGINEER, Role.INTERCEPTOR, Role.SNIPER};
        for (int i = 0; i < 24; i++) {
            var spec = new ShipSpec(roles[i % roles.length], 2, ShipSpec.Rarity.COMMON,
                    Set.of(), ShipSpec.Boss.NONE, 0, seed * 31L + i);
            enemies.add(new Enemy(spec, wave));
        }
    }

    public static void run() {
        var memory = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        var fire = new EnemyFire();
        System.out.println("AI,scenario,maxShips,medianUs,p95Us,p99Us,bytesPerTick,checksum");
        for (String scenario : new String[]{"99", "100", "199", "200", "499", "500", "squad"}) {
            boolean squad = scenario.equals("squad");
            int wave = squad ? 499 : Integer.parseInt(scenario);
            int steps = 1200, samples = 12, peak = 0;
            long[] times = new long[steps * samples];
            long bytes = 0, hash = 0;
            for (int run = -samples; run < samples; run++) {
                fire.reset();
                deploy(wave, 42 + Math.floorMod(run, samples), squad);
                for (int tick = 0; tick < steps; tick++) {
                    CombatClock.advance();
                    long before = memory.getCurrentThreadAllocatedBytes();
                    long start = System.nanoTime();
                    for (int i = 0, n = enemies.size(); i < n; i++) enemies.get(i).update();
                    fire.update(wave, false);
                    long elapsed = System.nanoTime() - start;
                    if (run < 0) continue;
                    bytes += memory.getCurrentThreadAllocatedBytes() - before;
                    times[run * steps + tick] = elapsed;
                    peak = Math.max(peak, enemies.size());
                    hash = hash * 31 + fire.size();
                    if (tick % 60 == 0) {
                        for (var enemy : enemies) {
                            hash = hash * 31 + Double.doubleToLongBits(enemy.getX());
                            hash = hash * 31 + Double.doubleToLongBits(enemy.getY());
                        }
                    }
                }
            }
            Arrays.sort(times);
            int n = times.length;
            System.out.printf(Locale.ROOT, "AI,%s,%d,%.3f,%.3f,%.3f,%.2f,%016x%n", scenario, peak,
                    times[n/2]/1e3, times[n*95/100-1]/1e3, times[n*99/100-1]/1e3, bytes/(double)n, hash);
        }
    }
}
