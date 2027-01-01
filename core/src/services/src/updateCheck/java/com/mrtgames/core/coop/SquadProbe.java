package com.mrtgames.core.coop;

import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import java.io.*;
import java.net.Socket;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static com.mrtgames.core.coop.GamePanel.*;

/** Четыре независимых процесса, один локальный GS01. Каждый процесс рисует свою камеру. */
public final class SquadProbe {
    private static final Path ROOT=Path.of(System.getProperty("coop.root","."));
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory(Path.of(".").toAbsolutePath(),"match-").normalize();
        System.out.println(root);
        var relay=new ProcessBuilder("python","-B",args[0],"--serve")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        var children=new ArrayList<Process>();
        try {
            int port=Integer.parseInt(relay.inputReader().readLine());
            String[] sizes={"1280x720","1024x768","480x900","801x801"};
            for (int id=0;id<4;id++) {
                String size=sizes[Boolean.getBoolean("coop.mixed")?id:0];
                String[] dimensions=size.split("x");
                Path dir=Files.createDirectories(root.resolve("p"+id+"/solo-reference/"+size));
                var child=new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(),"-Xmx384m",
                        "-Dcoop.squad=true","-Dcoop.trace=true","-Dcoop.port="+port,"-Dcoop.id="+id,
                        "-Dreference.english="+Boolean.getBoolean("reference.english"),
                        "-Dcoop.root="+root,"-cp",System.getProperty("java.class.path"),
                        SoloReference.class.getName(),dimensions[0],dimensions[1]).directory(dir.toFile())
                        .redirectErrorStream(true).redirectOutput(root.resolve("p"+id+".log").toFile()).start();
                children.add(child);
            }
            for (var child:children) if (!child.waitFor(100,TimeUnit.SECONDS) || child.exitValue()!=0)
                throw new AssertionError("See "+root);
            for (var mode:GameMode.values()) for (int i=1;i<4;i++) {
                if (Files.mismatch(root.resolve(mode+"-0.frame"),root.resolve(mode+"-"+i+".frame"))!=-1)
                    throw new AssertionError("Разные состояния "+mode+" P"+(i+1));
            }
        } finally {
            for (var child:children) if (child.isAlive()) child.destroyForcibly();
            relay.destroy();
        }
    }

    static void play(GalaxyShooterGame game,int w,int h) {
        int id=Integer.getInteger("coop.id");
        try {
            for (var mode:GameMode.values()) run(game,w,h,id,mode);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static void run(GalaxyShooterGame game,int w,int h,int id,GameMode mode) throws Exception {
        var invite=ROOT.resolve(mode+".room");
        long timeout=System.nanoTime()+25_000_000_000L;
        while (id!=0 && !Files.exists(invite)) {
            if (System.nanoTime()>timeout) throw new IOException("Host timeout");
            Thread.sleep(10);
        }
        try (var room=new CoopRoom(id==0?"":Files.readString(invite),
                new Socket("127.0.0.1",Integer.getInteger("coop.port")))) {
            room.mode=mode;
            room.inMatch=true;
            var match=new CoopLab(room,id==0,game);
            try {
                if (id==0) {
                    Files.move(Files.writeString(ROOT.resolve("invite.tmp"),room.code),invite);
                    while (room.peers.get(3)==null && System.nanoTime()<timeout) Thread.sleep(10);
                    match.create();
                    activeSimulation().resumeAtWave(100,RivalFleet.EMPTY,12345);
                    match.advanceHost(1f/60);
                    if (match.hostBattle().pilot(3)==null) throw new AssertionError("No P4");
                } else {
                    while (room.frame.length<CoopBattle.HEADER && System.nanoTime()<timeout) Thread.sleep(5);
                    match.create();
                }
                match.resize(w,h);
                measure(match,room,mode,w,h);
            } finally { match.dispose(); }
        }
    }

    private static long cpu() {
        return ProcessHandle.current().info().totalCpuDuration().orElseThrow().toNanos();
    }

    private static void measure(CoopLab match,CoopRoom room,GameMode mode,int w,int h) throws Exception {
        long start=System.nanoTime(), next=start, cpu=cpu(), peak=0;
        var stamp=Instant.now();
        long offset=stamp.getEpochSecond()*1_000_000_000L+stamp.getNano()-System.nanoTime();
        var battle=match.hostBattle();
        int slot=room.slot, frames=0;
        boolean captured=false, revived=false;
        while (System.nanoTime()-start<15_000_000_000L) {
            if (room.error!=null) throw new IOException(room.error);
            int x=100+2*(frames%500), y=30+2*(frames/500);
            var input=new CoopRoom.Input(32|(frames%120<60?2:8),x,y);
            room.trace.log(System.nanoTime(),"input",slot,-1,CoopTrace.key(input),0);
            room.submit(input,true);
            match.localAim(input.keys(),x*fieldWidth()/1273.0,y);
            if (battle!=null) {
                if (battle.tick==198) {
                    if (enemies.stream().noneMatch(e->e.boss()!=null)) throw new AssertionError("No flagship");
                    for (int i=0;i<35;i++) explosions.add(new Explosion(40+i*32,260,8,48));
                    for (int i=0;i<20 && !battle.pilot(2).isDead();i++) battle.pilot(2).loseLife();
                }
                if (battle.tick==245) {
                    if (!battle.pilot(2).isDead()) throw new AssertionError("P3 must be spectating");
                    enemies.clear();
                }
                if (battle.tick>245 && !battle.pilot(2).isDead()) revived=true;
                match.advanceHost(1f/60);
                if (battle.phase!=CoopBattle.PLAY) throw new AssertionError("Unexpected phase "+battle.phase);
            }
            var data=room.frame;
            int tick=CoopTrace.tick(data);
            match.present(data,1f/60);
            org.lwjgl.glfw.GLFW.glfwSwapBuffers(org.lwjgl.glfw.GLFW.glfwGetCurrentContext());
            frames++;
            peak=Math.max(peak,Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory());
            if (!captured && tick>=210) {
                if (tick!=210) throw new AssertionError("Capture missed "+tick);
                CoopResizeCheck.checkAim(match,w,h,fieldWidth(),slot==0);
                CoopReference.capture(mode+"-"+slot,match,data,w,h);
                Files.write(ROOT.resolve(mode+"-"+slot+".frame"),data);
                Files.writeString(ROOT.resolve(mode+"-"+slot+".ready"),"ok");
                captured=true;
                if (battle!=null) {
                    for (int i=1;i<4;i++) {
                        long end=System.nanoTime()+3_000_000_000L;
                        while (!Files.exists(ROOT.resolve(mode+"-"+i+".ready")) && System.nanoTime()<end) Thread.sleep(5);
                    }
                }
            }
            if (slot==3 && tick>=264 || slot!=3 && tick>=300) break;
            next=Math.max(next+16_666_667L,System.nanoTime());
            LockSupport.parkNanos(next-System.nanoTime());
        }
        if (!captured || CoopTrace.tick(room.frame)<(slot==3?264:300)) throw new AssertionError("Timeout");
        if (battle!=null && (revived || battle.pilot(3)!=null)) throw new AssertionError("Unexpected revival or missing departure");
        double seconds=(System.nanoTime()-start)/1e9;
        System.out.printf(Locale.ROOT,"METRIC %s %d %.1f %.1f %.1f %d%n",mode,slot,frames/seconds,
                (cpu()-cpu)/1e7/seconds,peak/1048576.,offset);
        Files.writeString(ROOT.resolve(mode+"-"+slot+".done"),"ok");
        if (battle!=null) for (int i=1;i<=3;i++) {
            long end=System.nanoTime()+3_000_000_000L;
            while (!Files.exists(ROOT.resolve(mode+"-"+i+".done")) && System.nanoTime()<end) Thread.sleep(5);
        }
    }
}
