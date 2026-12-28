package com.mrtgames.core.main;

import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.simulation.combat.CombatResolver;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.*;
import static com.mrtgames.core.main.GamePanel.*;

/** Изолированные замеры без окна, сохранений и звука. Мишени фиксируют порядок и силу попаданий. */
public final class SimulationProfile {
    private static final CombatResolver combat = new CombatResolver();
    private static final ThreadMXBean memory = (ThreadMXBean)ManagementFactory.getThreadMXBean();
    private static long checksum;
    private static final class Target extends Enemy {
        Target(ShipSpec spec) { super(spec,100); }
        @Override public void hitByShot(int damage, BossEncounter.Part part) {
            checksum = 31*checksum + spec().seed()*7 + damage + part.ordinal();
        }
    }

    private static void scene(int count, boolean boss) {
        enemies.clear();
        var random = new Random(408);
        for (int i=0;i<count;i++) {
            var e = new Target(new ShipSpec(ShipSpec.Role.SCOUT,1+i%3,ShipSpec.Rarity.COMMON,
                    Set.of(), boss && i==0 ? ShipSpec.Boss.FLAGSHIP : ShipSpec.Boss.NONE,0,random.nextLong()));
            for (int t=0,n=random.nextInt(160);t<n;t++) e.update();
            enemies.add(e);
        }
    }

    private static void shots(int n, int iteration) {
        bullets.clear();
        var rng = new Random(321L+iteration);
        for (int i=0;i<n;i++) bullets.add(new Bullet(i%360,rng.nextInt(fieldWidth()+5)-2,
                rng.nextInt(HEIGHT+5)-2,player.progress(),i%20==0));
    }

    private static void measure(String name, int repeats, java.util.function.IntConsumer prepare, Runnable action) {
        long[] ns = new long[repeats];
        long bytes=0;
        for (int i=-repeats;i<repeats;i++) {
            prepare.accept(i);
            if (i==0) checksum=0;
            long before = memory.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            action.run();
            long elapsed = System.nanoTime()-start;
            if (i>=0) {
                ns[i]=elapsed;
                bytes+=memory.getCurrentThreadAllocatedBytes()-before;
            }
        }
        Arrays.sort(ns);
        System.out.printf(Locale.ROOT,"SIM,%s,%.3f,%.3f,%d,%016x%n", name, ns[repeats/2]/1e3,
                ns[(repeats*95-1)/100]/1e3,bytes/repeats,checksum);
    }

    public static void main(String[] args) {
        if (!GameDataDirectory.resolve("progress.sav").getParent().endsWith("simulation-profile"))
            throw new IllegalStateException("Запускайте через :core:profileSimulation");
        resizeArena(1920,1080);
        var simulation = new GamePanel().initializeRun(new com.mrtgames.core.save.ProgressSave());
        player = new Player() { @Override public boolean isVulnerable() { return false; } };
        if (args.length == 1 && args[0].equals("ai")) {
            com.mrtgames.core.simulation.FleetProfile.run();
            return;
        }
        player.progress().upgrade(Perk.PIERCE);
        for (int[] load : new int[][]{{12,50,4000},{50,300,800},{150,1000,250},{500,3000,70},{1000,10000,25}}) {
            scene(load[0],true);
            measure("shots-"+load[0]+"x"+load[1], load[2],i -> shots(load[1],i), () -> {
                combat.resolve(RivalFleet.EMPTY,100,123);
                checksum=checksum*31+bullets.size();
            });
            measure("missiles-"+load[0]+"x16",1000,i -> shots(320,i), () -> {
                for (int i=0;i<320;i+=20) {
                    var b=bullets.get(i);
                    b.update();
                    checksum=checksum*31+Double.doubleToLongBits(b.getX())+Double.doubleToLongBits(b.getY());
                }
            });
        }
        // Полный шаг с движением, наведением, попаданиями и таймерами. Состав восстанавливаем вне замера.
        for (int[] load : new int[][]{{12,50,4000},{50,300,800},{150,1000,250},{500,3000,70},{1000,10000,25}}) {
            scene(load[0],false);
            measure("tick-"+load[0]+"x"+load[1], load[2],i -> shots(load[1],i), simulation::update);
        }
        measure("waves-1-200",60,i -> {}, () -> {
            for (int wave=1;wave<=200;wave++) {
                var plan=CreateNewEnemies.planFleet(wave,RivalFleet.EMPTY,42);
                for (var spec:plan) checksum=checksum*31+spec.seed()+spec.role().ordinal();
            }
        });
        measure("create-1000",250,i -> {}, () -> shots(1000,5));
    }
}
