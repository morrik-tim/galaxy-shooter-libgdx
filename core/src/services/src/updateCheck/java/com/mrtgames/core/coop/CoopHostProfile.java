package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.effects.Explosion;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.locks.LockSupport;

import static com.mrtgames.core.coop.GamePanel.*;

/** Замер одного хоста с настоящими подключениями GS01. Гости только принимают снимки. */
final class CoopHostProfile {
    private static final int COUNT=180;

    static void run(GalaxyShooterGame game,int w,int h) {
        try (var room=new CoopRoom(""); var csv=new PrintWriter("host-profile.csv")) {
            csv.println("players,scene,step_p95_ms,snapshot_p95_ms,draw_p95_ms,total_p95_ms,cpu_ms_per_frame,max_bytes,lag_p95_ticks,lag_max_ticks");
            var host=new CoopLab(room,true,game);
            var peers=new CoopRoom[4];
            host.create();
            try {
                host.resize(w,h);
                for (int count:new int[]{1,2,4}) {
                    for (int i=1;i<count;i++) if (peers[i]==null) peers[i]=new CoopRoom(room.code);
                    long end=System.nanoTime()+6_000_000_000L;
                    while (count>1 && room.peers.get(count-1)==null && System.nanoTime()<end) Thread.sleep(5);
                    for (boolean stress:new boolean[]{false,true}) {
                        measure(host,room,peers,count,stress,csv);
                    }
                }
            } finally {
                for (var peer:peers) if (peer!=null) peer.close();
                host.dispose();
            }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static void measure(CoopLab host,CoopRoom room,CoopRoom[] peers,int count,
                                boolean stress,PrintWriter csv) throws IOException {
        var battle=host.hostBattle();
        battle.pause();
        battle.restart();
        battle.step(room);
        for (int i=0;i<4;i++) if ((battle.pilot(i)!=null)!=(i<count)) throw new AssertionError("Roster");
        CoopTraceProbe.scene(false);
        var bean=ManagementFactory.getThreadMXBean();
        var times=new long[4][COUNT];
        long next=System.nanoTime(), cpuStart=0;
        int[] lag=new int[COUNT];
        int run=-1;
        int max=0;
        for (int i=-60;i<COUNT;i++) {
            if (stress) {
                while (bullets.size()<350)
                    bullets.add(new Bullet(270,20+bullets.size()%25,300+bullets.size()%200,player.progress(),false));
                while (explosions.size()<35) explosions.add(new Explosion(30+explosions.size()*30,260,8,48));
            }
            if (i==0) cpuStart=bean.getCurrentThreadCpuTime();
            long start=System.nanoTime();
            battle.step(room);
            long stepped=System.nanoTime();
            byte[] data=battle.snapshot();
            room.frame=data;
            long built=System.nanoTime();
            host.present(data,1f/60);
            Gdx.gl.glFlush();
            long drawn=System.nanoTime();
            if (i>=0) {
                run=java.nio.ByteBuffer.wrap(data).getShort(CoopBattle.SNAPSHOT_OFFSET-2);
                for (int j=1;j<count;j++) {
                    byte[] received=peers[j].frame;
                    boolean current=received.length>=CoopBattle.HEADER &&
                            java.nio.ByteBuffer.wrap(received).getShort(CoopBattle.SNAPSHOT_OFFSET-2)==run;
                    lag[i]=Math.max(lag[i],battle.tick-(current?CoopTrace.tick(received):0));
                }
                times[0][i]=stepped-start;
                times[1][i]=built-stepped;
                times[2][i]=drawn-built;
                times[3][i]=drawn-start;
                max=Math.max(max,data.length+4);
            }
            if (battle.tick!=i+62 || room.error!=null) throw new AssertionError("Battle "+battle.tick);
            next=Math.max(next+16_666_667L,drawn);
            LockSupport.parkNanos(next-System.nanoTime());
        }
        long cpu=bean.getCurrentThreadCpuTime()-cpuStart;
        Arrays.sort(lag);
        for (int i=1;i<count;i++) {
            byte[] data=peers[i].frame;
            if (peers[i].error!=null || CoopTrace.tick(data)<1 ||
                    java.nio.ByteBuffer.wrap(data).getShort(CoopBattle.SNAPSHOT_OFFSET-2)!=run)
                throw new AssertionError("Guest "+i);
        }
        String row=count+","+(stress?"stress":"wave");
        for (var samples:times) {
            Arrays.sort(samples);
            row+=String.format(Locale.ROOT,",%.3f",samples[COUNT*95/100-1]/1e6);
        }
        row+=String.format(Locale.ROOT,",%.3f,%d,%d,%d",cpu/1e6/COUNT,max,lag[COUNT*95/100-1],lag[COUNT-1]);
        csv.println(row);
        csv.flush();
        System.out.println(row);
    }
}
