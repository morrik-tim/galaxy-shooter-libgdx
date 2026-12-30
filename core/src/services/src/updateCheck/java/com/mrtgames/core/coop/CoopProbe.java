package com.mrtgames.core.coop;

import java.io.IOException;
import java.nio.ByteBuffer;
import com.mrtgames.core.spawning.rivals.RivalFleet;

public final class CoopProbe {
    private static void disconnect(CoopRoom client) throws IOException { client.close(); }

    private static void survival(CoopBattle battle,CoopRoom room,CoopRoom[] clients) throws InterruptedException, IOException {
        int now=battle.tick;
        battle.pause();
        battle.step(room);
        if (battle.phase!=CoopBattle.PAUSE || battle.tick!=now) throw new AssertionError("pause");
        room.frame=battle.snapshot();
        int round=ByteBuffer.wrap(room.frame).getInt(CoopBattle.HEADER-108);
        var ready=new CoopRoom.Input(CoopBattle.PAUSE_READY,1280,round);
        room.submit(ready,false);
        for (var client:clients) client.submit(ready,false);
        for (int i=0;i<300 && battle.phase==CoopBattle.PAUSE;i++) {
            Thread.sleep(10);
            battle.step(room);
        }
        if (battle.phase!=CoopBattle.PLAY || battle.tick!=now) throw new AssertionError("pause votes");
        room.submit(CoopRoom.IDLE,true);
        for (var client:clients) client.submit(CoopRoom.IDLE,true);
        for (int i=0;i<4;i++) {
            var pilot=battle.pilot(i);
            for (int k=0;k<100 && !pilot.isDead();k++) pilot.progress().damage();
            if (!pilot.isDead()) throw new AssertionError("death");
            battle.step(room);
            if (i<3 && (battle.phase!=CoopBattle.PLAY || GamePanel.player!=battle.pilot(i+1)))
                throw new AssertionError("spectator "+i);
        }
        if (battle.phase!=CoopBattle.OVER) throw new AssertionError("team defeat");
        System.out.println("Pause, host death, last pilot and team defeat passed");
    }

    private static void progression(CoopBattle battle,CoopRoom room,CoopRoom[] peers) throws Exception {
        GamePanel.enemies.clear();
        GamePanel.bullets.clear();
        for (int i=0;i<4;i++) battle.pilot(i).progress().earn(150,42+i);
        battle.step(room);
        int frozen=battle.tick;
        if (battle.phase!=CoopBattle.LEVEL) throw new AssertionError("equipment choice");
        byte[] frame=battle.snapshot();
        int offset=CoopBattle.HEADER-108;
        var data=ByteBuffer.wrap(frame);
        int round=data.getInt(offset);
        room.controls=new CoopRoom.Input(1,1280,round);
        battle.step(room);
        if (battle.tick!=frozen || battle.phase!=CoopBattle.LEVEL) throw new AssertionError("early resume");
        byte[] pending=battle.snapshot();
        if (pending[130]!=1 || pending[131]!=0 || pending[132]!=0 || pending[133]!=0)
            throw new AssertionError("Ready indicators");
        for (var peer:peers) peer.controls=new CoopRoom.Input(1+peer.slot%3,1280,round);
        awaitVotes(battle,room,round,false);
        if (battle.phase!=CoopBattle.PLAY || battle.tick!=frozen) throw new AssertionError("ready");
        for (int i=0;i<4;i++) {
            var progress=battle.pilot(i).progress();
            int id=data.getShort(offset+6+26*i+2*(i%3))&255;
            var part=com.mrtgames.core.entities.player.progression.Loadout.Part.values()[id];
            if (progress.loadout().at(part.slot).part()!=part) throw new AssertionError("part "+i);
            progress.earn(progress.xpToEvolution(),17+i);
        }
        battle.step(room);
        data=ByteBuffer.wrap(battle.snapshot());
        int next=data.getInt(offset);
        if (battle.phase!=CoopBattle.LEVEL || next==round) throw new AssertionError("evolution choice");
        battle.step(room);
        if (battle.phase!=CoopBattle.LEVEL) throw new AssertionError("stale confirmation");
        room.controls=new CoopRoom.Input(3,1280,next);
        for (var peer:peers) peer.controls=new CoopRoom.Input(3,1280,next);
        awaitVotes(battle,room,next,true);
        for (int i=0;i<4;i++) {
            int id=data.getShort(offset+10+26*i);
            var evo=battle.pilot(i).progress().evolution();
            if (evo.mark()!=2 || evo.history().get(0).ordinal()!=id) throw new AssertionError("evolution "+i);
        }
        // При выдаче опыта до MK II накапливаются дополнительные награды.
        for (int n=0;n<40 && battle.phase==CoopBattle.LEVEL;n++) {
            int token=ByteBuffer.wrap(battle.snapshot()).getInt(offset);
            room.controls=new CoopRoom.Input(1,1280,token);
            for (var peer:peers) peer.controls=room.controls;
            for (int k=0;k<150 && battle.phase==CoopBattle.LEVEL &&
                    ByteBuffer.wrap(battle.snapshot()).getInt(offset)==token;k++) {
                Thread.sleep(10);
                battle.step(room);
            }
            if (battle.phase==CoopBattle.LEVEL && ByteBuffer.wrap(battle.snapshot()).getInt(offset)==token)
                throw new AssertionError("Pending reward "+token);
        }
        if (battle.phase!=CoopBattle.PLAY) throw new AssertionError("Rewards did not finish");
        System.out.println("Four individual loadouts, wait for team, stale vote and MK II passed");
    }

    private static void awaitVotes(CoopBattle battle,CoopRoom room,int round,boolean evolution) throws Exception {
        long start=System.nanoTime();
        long elapsed=0;
        boolean late=false;
        while (evolution?battle.pilot(0).progress().ready():battle.phase==CoopBattle.LEVEL) {
            Thread.sleep(10);
            battle.step(room);
            elapsed=(System.nanoTime()-start)/1_000_000L;
            if ((!late && elapsed>1500) || elapsed>6000 || room.error!=null) {
                late=true;
                var votes=java.util.Arrays.copyOfRange(battle.snapshot(),130,134);
                System.out.printf("Round %d after %d ms: votes=%s connection=%s%n",
                        round,elapsed,java.util.Arrays.toString(votes),room.error);
                if (elapsed>6000 || room.error!=null) throw new AssertionError("Missing votes");
            }
        }
        System.out.printf("Round %d completed in %d ms%n",round,elapsed);
        if (late) throw new AssertionError("Votes delivered late: "+elapsed+" ms");
    }

    private static int port;
    private static CoopRoom connect(String code) throws Exception {
        return port==0 ? new CoopRoom(code) : new CoopRoom(code,new java.net.Socket("127.0.0.1",port));
    }

    public static void main(String[] args) throws Exception {
        if (args.length==0) { check(); return; }
        var process=new ProcessBuilder("python","-B",args[0],"--serve")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try {
            port=Integer.parseInt(process.inputReader().readLine());
            check();
        } finally {
            process.destroy();
            process.waitFor();
        }
    }

    private static void lifecycle() throws Exception {
        try (var room=new CoopRoom()) {
            var battle=new CoopBattle(room.mode);
            try {
                battle.step(room);
                if (battle.tick!=1 || battle.pilot(1)!=null) throw new AssertionError("Solo host");
                for (int i=1;i<=3;i++) {
                    var peer=new CoopRoom.Peer();
                    peer.accept(CoopRoom.IDLE);
                    room.peers.set(i,peer);
                    battle.step(room);
                    if (battle.pilot(i)==null) throw new AssertionError("Join "+i);
                }
                var guest=battle.pilot(1);
                for (int i=0;i<20 && !guest.isDead();i++) guest.loseLife();
                battle.step(room);
                int wave=1;
                for (int i=0;i<900 && wave<4;i++) {
                    GamePanel.enemies.clear();
                    battle.step(room);
                    wave=ByteBuffer.wrap(battle.snapshot()).getInt(4);
                    if (wave<4 && !guest.isDead()) throw new AssertionError("Early revival");
                }
                if (wave!=4 || guest.isDead() || guest.isVulnerable()) throw new AssertionError("Revival");
                for (int boss:new int[]{10,25,100}) {
                    for (int gap=0;gap<=3;gap++) if (CoopBattle.returnAfterDeath(boss-gap)!=boss+1)
                        throw new AssertionError("Boss revival "+boss);
                    if (CoopBattle.returnAfterDeath(boss-4)!=boss-1) throw new AssertionError("Three waves");
                }
                battle.pause();
                battle.restart();
                var peer=room.peers.get(1);
                peer.accept(new CoopRoom.Input(16,1278,50));
                peer.accept(new CoopRoom.Input(12,1279,0));
                if (!peer.waiting() || peer.current(true)!=CoopRoom.IDLE) throw new AssertionError("Stale run");
                peer.accept(new CoopRoom.Input(12,1279,1));
                if (peer.waiting() || peer.current(true)!=CoopRoom.IDLE) throw new AssertionError("Restart marker");
                battle.step(room);
                if (battle.tick!=1 || !GamePanel.bullets.isEmpty()) throw new AssertionError("Stale fire");
            } finally { battle.close(); }
        }
        System.out.println("Solo host, 1-3 joins, wave revival, boss schedule and stale input passed");
    }

    // Потеря P3 задана сценарием. Все противники должны погибнуть от обычных выстрелов.
    private static void bossRevival(GameMode mode) throws IOException {
        try (var room=new CoopRoom()) {
            room.mode=mode;
            var battle=new CoopBattle(mode);
            try {
                for (int i=1;i<4;i++) {
                    var peer=new CoopRoom.Peer();
                    peer.accept(CoopRoom.IDLE);
                    room.peers.set(i,peer);
                }
                var sim=GamePanel.activeSimulation();
                sim.resumeAtWave(10,RivalFleet.EMPTY,12345);
                battle.step(room);
                var fallen=battle.pilot(2);
                com.mrtgames.core.entities.enemy.Enemy boss=null;
                for (int frame=0;frame<5400 && battle.phase!=CoopBattle.OVER;frame++) {
                    if (boss==null) for (var enemy:GamePanel.enemies) {
                        if (enemy.boss()==null) continue;
                        boss=enemy;
                        for (int n=0;n<20 && !fallen.isDead();n++) fallen.loseLife();
                        if (!fallen.isDead()) throw new AssertionError("P3 still alive");
                        break;
                    }
                    int round=battle.phase==CoopBattle.LEVEL
                            ? ByteBuffer.wrap(battle.snapshot()).getInt(CoopBattle.HEADER-108) : -1;
                    for (int i=0;i<4;i++) {
                        var pilot=battle.pilot(i);
                        var input=CoopRoom.IDLE;
                        if (round>=0) input=new CoopRoom.Input(1,1280,round);
                        else if (!pilot.isDead()) {
                            double nearest=Double.MAX_VALUE;
                            for (var enemy:GamePanel.enemies) {
                                double dist=Math.hypot(enemy.getX()-pilot.getX(),enemy.getY()-pilot.getY());
                                if (dist>=nearest) continue;
                                nearest=dist;
                                input=new CoopRoom.Input(16,Math.max(0,Math.min(1273,(int)enemy.getX())),
                                        Math.max(0,Math.min(600,(int)enemy.getY())));
                            }
                        }
                        if (i==0) room.submit(input,round<0);
                        else room.peers.get(i).accept(input);
                    }
                    battle.step(room);
                    if (boss==null || fallen.isDead()) continue;
                    int bosses=0;
                    for (int i=0;i<4;i++) {
                        int count=battle.pilot(i).progress().bosses();
                        if (count>1 || (i==2 && count!=0) || (!battle.pilot(i).isDead() && i!=2 && count!=1))
                            throw new AssertionError("Boss reward P"+(i+1));
                        bosses+=count;
                    }
                    if (!boss.isDead() || sim.getWaveNumber()!=11 || fallen.isVulnerable() || bosses==0)
                        throw new AssertionError(mode+" revival wave="+sim.getWaveNumber()+" bosses="+bosses);
                    System.out.println(mode+" wave 10 boss killed, P3 revived on wave 11, tick "+battle.tick);
                    return;
                }
                throw new AssertionError(mode+" boss fight failed, phase="+battle.phase+" tick="+battle.tick+
                        " enemies="+GamePanel.enemies.size());
            } finally { battle.close(); }
        }
    }

    private static void check() throws Exception {
        lifecycle();
        for (var mode:GameMode.values()) bossRevival(mode);
        try (var host = connect(""); var a = connect(host.code);
             var b = connect(host.code); var c = connect(host.code)) {
            var battle = new CoopBattle(host.mode);
            var clients = new CoopRoom[]{a,b,c};
            for (int i = 0; i < 3; i++) clients[i].controls = new CoopRoom.Input(17, 200+i*200, 30);
            for (int i = 0; i < 100 && (a.slot*b.slot*c.slot == 0); i++) Thread.sleep(20);
            if (a.slot*b.slot*c.slot != 6 || a.slot == b.slot || b.slot == c.slot || a.slot == c.slot)
                throw new AssertionError("slots");
            boolean hit = false;
            for (int i = 0; i < 320; i++) {
                battle.step(host);
                hit |= !GamePanel.bullets.isEmpty();
                host.frame = battle.snapshot();
                if (i%10 == 0) Thread.sleep(18);
            }
            if (!hit || GamePanel.enemies.isEmpty()) throw new AssertionError("combat");
            for (var peer : clients) {
                for (int i = 0; i < 300 && !java.util.Arrays.equals(peer.frame,host.frame); i++) Thread.sleep(10);
                if (!java.util.Arrays.equals(peer.frame,host.frame)) throw new AssertionError("snapshot");
                if (ByteBuffer.wrap(peer.frame).getInt(12+4*peer.slot) <= 0) throw new AssertionError("ship");
            }
            survival(battle,host,clients);
            battle.close();
            battle=new CoopBattle(host.mode);
            battle.step(host);
            progression(battle,host,clients);
            try (var extra = connect(host.code)) {
                throw new AssertionError("capacity, extra slot " + extra.slot);
            } catch (IOException expected) {
                if (!"Room unavailable or full".equals(expected.getMessage())) throw expected;
            }
            int freed = c.slot;
            int team=ByteBuffer.wrap(battle.snapshot()).getInt(8);
            int xp=battle.pilot(0).progress().xp();
            var checkpoint=GamePanel.getSavedProgress();
            battle.pause();
            battle.step(host);
            if (battle.phase!=CoopBattle.PAUSE) throw new AssertionError("Pause before rejoin");
            disconnect(c);
            for (int i = 0; i < 300 && host.peers.get(freed) != null; i++) Thread.sleep(10);
            battle.step(host);
            if (ByteBuffer.wrap(battle.snapshot()).getInt(12+4*freed) != -1) throw new AssertionError("stale ship");
            try (var replacement = connect(host.code)) {
                // Первый кадр может прийти до уведомления ведущего о подключении.
                for (int i=0;i<300 && host.peers.get(freed)==null;i++) Thread.sleep(10);
                battle.step(host);
                host.frame=battle.snapshot();
                if (replacement.slot!=freed || ByteBuffer.wrap(host.frame).getInt(12+4*freed)<=0)
                    throw new AssertionError("rejoin at host");
                for (int i=0;i<300 && !java.util.Arrays.equals(replacement.frame,host.frame);i++) Thread.sleep(10);
                if (!java.util.Arrays.equals(replacement.frame,host.frame))
                    throw new AssertionError("rejoin at client");
                var joined=battle.pilot(freed);
                if (joined.progress().evolution().mark()!=1 || joined.getScore()!=0 ||
                        battle.pilot(0).progress().xp()!=xp || ByteBuffer.wrap(host.frame).getInt(8)!=team ||
                        checkpoint!=GamePanel.getSavedProgress() || !host.names[freed].equals("P"+(freed+1)))
                    throw new AssertionError("Rejoin duplicated progress");
                battle.restart();
                battle.step(host);
                host.frame=battle.snapshot();
                for (var guest:new CoopRoom[]{a,b,replacement}) {
                    for (int i=0;i<300 && !java.util.Arrays.equals(guest.frame,host.frame);i++) Thread.sleep(10);
                    if (!java.util.Arrays.equals(guest.frame,host.frame) || (guest.frame[130+guest.slot]&128)==0)
                        throw new AssertionError("Missing restart P"+guest.slot+" phase "+battle.phase);
                    guest.confirm(ByteBuffer.wrap(guest.frame).getShort(CoopBattle.SNAPSHOT_OFFSET-2)&65535,true);
                }
                for (int i=1;i<=3;i++) {
                    for (int n=0;n<300 && host.peers.get(i).waiting();n++) Thread.sleep(10);
                    if (host.peers.get(i).waiting()) throw new AssertionError("Restart confirmation "+i);
                }
                disconnect(host);
                for (var guest:new CoopRoom[]{a,b,replacement}) {
                    for (int i=0;i<650 && guest.error==null;i++) Thread.sleep(10);
                    if (guest.error==null) throw new AssertionError("Host left");
                }
                battle.close();
            }
            System.out.println("Relay: four pilots, live wave, wing fire, identical snapshots, capacity and rejoin");
        }
    }
}
