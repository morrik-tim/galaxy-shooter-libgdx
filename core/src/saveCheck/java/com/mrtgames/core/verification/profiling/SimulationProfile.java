package com.mrtgames.core.verification.profiling;

import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.SimulationFixture;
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
import static com.mrtgames.core.coop.GamePanel.*;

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

    private static void ordinaryShots(int count, int iteration) {
        bullets.clear();
        var rng = new Random(321L+iteration);
        for (int i=0;i<count;i++) bullets.add(new Bullet(i%360,rng.nextInt(fieldWidth()),rng.nextInt(HEIGHT),player.progress()));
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

    /** Измеряем выделения отдельно от подготовки сцены. Эффекты остаются видимы после вызова. */
    private static void allocations() {
        scene(24, true);
        measure("pilot-idle", 12000, i -> {}, player::update);
        measure("breakup-24", 600, i -> explosions.clear(), () -> {
            for (int i = 0; i < enemies.size(); i++) explosions.add(enemies.get(i).breakup());
        });
        // После прогрева классов проходим все варианты: первый обход строит недостающие формы,
        // второй позволяет отделить затраты самого эффекта от разового заполнения кэша.
        var variants = new ArrayList<Enemy>(1024);
        for (int kind = 0; kind < 4; kind++) {
            for (int rotation = 0; rotation < 256; rotation++) {
                variants.add(new Enemy(new ShipSpec(ShipSpec.Role.TANK, Math.min(kind + 1, 3),
                        ShipSpec.Rarity.COMMON, Set.of(), kind == 3 ? ShipSpec.Boss.FLAGSHIP : ShipSpec.Boss.NONE,
                        0, rotation), 100));
            }
        }
        explosions.ensureCapacity(variants.size());
        for (int pass = 1; pass <= 2; pass++) {
            explosions.clear();
            long before = memory.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < variants.size(); i++) explosions.add(variants.get(i).breakup());
            long allocated = memory.getCurrentThreadAllocatedBytes() - before;
            System.out.printf(Locale.ROOT, "SHAPES,pass-%d,%d,%d%n", pass, variants.size(), allocated);
        }
        explosions.clear();
        measure("rings-24", 600, i -> explosions.clear(), () -> {
            for (int i = 0; i < 24; i++)
                explosions.add(new com.mrtgames.core.effects.Explosion(i, i, 2, 40));
        });
        measure("fire-60", 3000, i -> bullets.clear(), () -> {
            for (int i = 0; i < 60; i++) bullets.add(new Bullet(i, 100, 100, player.progress()));
        });
        for (int size : new int[]{60, 300, 1000}) {
            measure("expire-" + size, 1200, i -> {
                bullets.clear();
                for (int n = 0; n < size; n++)
                    bullets.add(new Bullet(270, n, n % 3 == 0 ? 0 : 100, player.progress()));
            }, () -> {
                bullets.removeIf(Bullet::update);
                checksum = checksum * 31 + bullets.size();
                if (!bullets.isEmpty()) checksum += (long) bullets.get(bullets.size()-1).getX();
            });
        }
    }

    public static void main(String[] args) {
        if (!GameDataDirectory.resolve("progress.sav").getParent().endsWith("simulation-profile"))
            throw new IllegalStateException("Запускайте через :core:profileSimulation");
        SimulationFixture.resize(1920,1080);
        var simulation = SimulationFixture.start(new com.mrtgames.core.save.ProgressSave());
        player = new Player() { @Override public boolean isVulnerable() { return false; } };
        if (args.length == 1 && args[0].equals("grid")) {
            player.progress().upgrade(Perk.PIERCE);
            for (int width : new int[]{1920,400}) {
                SimulationFixture.resize(width,1080);
                com.mrtgames.core.simulation.combat.GridProfile.run();
                // Ракеты создают взрывы и уничтожают соседей. Для сравнения нужен постоянный состав.
                powerUps.clear();
                // Прогреваем обе ветви, иначе первая маленькая сцена оплачивает компиляцию прямого перебора.
                scene(24,true);
                for (int i=0;i<12000;i++) {
                    ordinaryShots(i%2==0 ? 8 : 32,i);
                    combat.resolve(RivalFleet.EMPTY,100,123);
                }
                for (boolean boss : new boolean[]{false,true}) {
                    for (int count : new int[]{6,12,24}) {
                        for (int size : new int[]{8,16,32,64,128}) {
                            scene(count,boss);
                            measure(fieldWidth()+"-"+(boss?"boss":"fleet")+count+"x"+size, 1500,
                                    i -> ordinaryShots(size,i), () -> {
                                combat.resolve(RivalFleet.EMPTY,100,123);
                                if (enemies.size()!=count) throw new AssertionError("Изменился состав мишеней");
                                checksum = checksum * 31 + bullets.size();
                            });
                        }
                    }
                }
            }
            return;
        }
        if (args.length == 1 && args[0].equals("ai")) {
            com.mrtgames.core.simulation.FleetProfile.run();
            return;
        }
        if (args.length == 1 && args[0].equals("allocations")) {
            allocations();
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
