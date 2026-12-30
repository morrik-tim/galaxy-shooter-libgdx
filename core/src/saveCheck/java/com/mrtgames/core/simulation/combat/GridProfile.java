package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.entities.enemy.BossEncounter.Part;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.spawning.ShipSpec;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.mrtgames.core.coop.GamePanel.*;

/** Сравниваем только поиск контактов в неизменном снимке. Урон и награды всегда последовательны. */
public final class GridProfile {
    private final EnemyGrid grid = new EnemyGrid();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final double[] xs = new double[4096], ys = new double[4096];
    private final int[] result = new int[4096];

    public static void run() {
        var test = new GridProfile();
        try {
            System.out.println("GRID,width,fleet,shots,path,medianUs,p95Us,checksum");
            test.scene(24,64,true,0);
            for (boolean boss : new boolean[]{false,true}) {
                for (int count : new int[]{6,12,24}) {
                    for (int shots : new int[]{8,16,32,64,128}) test.scene(count,shots,boss,1200);
                }
            }
            test.scene(150,1000,true,240);
            test.scene(500,4096,true,60);
        } finally {
            test.worker.shutdown();
        }
    }

    private void scene(int count, int shots, boolean boss, int samples) {
        enemies.clear();
        var rng = new Random(753);
        for (int i=0;i<count;i++) {
            var spec = new ShipSpec(ShipSpec.Role.values()[i%12], 1+i%3, ShipSpec.Rarity.COMMON,
                    Set.of(), boss && i==0 ? ShipSpec.Boss.FLAGSHIP : ShipSpec.Boss.NONE, 0, rng.nextLong());
            var target = new Enemy(spec,100);
            enemies.add(target);
            for (int k=0;k<120;k++) target.update();
        }
        for (int i=0;i<xs.length;i++) {
            xs[i]=rng.nextDouble()*fieldWidth();
            ys[i]=rng.nextDouble()*HEIGHT;
        }
        int repeats = samples==0 ? 4000 : samples;
        int expected=0;
        for (int path=0;path<3;path++) {
            long[] times=new long[repeats];
            int hash=1;
            for (int k=-repeats;k<repeats;k++) {
                int offset=(k*53)&4095;
                long start=System.nanoTime();
                if (path!=0) grid.build(enemies,fieldWidth());
                if (path==2) {
                    var first=CompletableFuture.runAsync(() -> search(0,shots/2,offset,true),worker);
                    search(shots/2,shots,offset,true);
                    first.join();
                } else search(0,shots,offset,path==1);
                long elapsed=System.nanoTime()-start;
                if (k<0) continue;
                times[k]=elapsed;
                for (int i=0;i<shots;i++) hash=31*hash+result[i];
            }
            if (path==0) expected=hash;
            else if (hash!=expected) throw new AssertionError("Различаются цели или порядок попаданий");
            Arrays.sort(times);
            if (samples>0) System.out.printf(Locale.ROOT,"GRID,%d,%s%d,%d,%s,%.3f,%.3f,%08x%n",fieldWidth(),
                    boss?"boss":"normal",count,shots,path==0?"direct":path==1?"grid":"parallel",
                    times[repeats/2]/1e3,times[repeats*95/100]/1e3,hash);
        }
    }

    private void search(int start, int end, int offset, boolean indexed) {
        for (int i=start;i<end;i++) {
            int p=(i+offset)&4095;
            double x=xs[p], y=ys[p];
            int hits=0;
            if (indexed) {
                for (int link=grid.first(x,y);link!=-1;link=grid.next(link))
                    hits=contact(grid.target(link),x,y,hits);
            } else {
                for (int n=0;n<enemies.size();n++) hits=contact(n,x,y,hits);
            }
            result[i]=hits;
        }
    }

    private static int contact(int index, double x, double y, int hits) {
        Part part=enemies.get(index).contact(x,y,Bullet.radius());
        return part==Part.MISS ? hits : 31*hits+index*16+part.ordinal()+1;
    }
}
