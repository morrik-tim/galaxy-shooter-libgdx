package com.mrtgames.core.coop;

import java.io.IOException;
import java.nio.ByteBuffer;

public final class CoopProbe {
    private static void disconnect(CoopRoom client) throws IOException { client.close(); }

    private static void survival(CoopBattle battle,CoopRoom room) {
        int now=battle.tick;
        battle.pause();
        battle.step(room);
        if (battle.phase!=CoopBattle.PAUSE || battle.tick!=now) throw new AssertionError("pause");
        battle.pause();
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
        for (var peer:peers) peer.controls=new CoopRoom.Input(1+peer.slot%3,1280,round);
        for (int i=0;i<150 && battle.phase==CoopBattle.LEVEL;i++) { Thread.sleep(10); battle.step(room); }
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
        for (int i=0;i<150 && battle.pilot(0).progress().ready();i++) { Thread.sleep(10); battle.step(room); }
        for (int i=0;i<4;i++) {
            int id=data.getShort(offset+10+26*i);
            var evo=battle.pilot(i).progress().evolution();
            if (evo.mark()!=2 || evo.history().get(0).ordinal()!=id) throw new AssertionError("evolution "+i);
        }
        System.out.println("Four individual loadouts, wait for team, stale vote and MK II passed");
    }

    public static void main(String[] args) throws Exception {
        try (var host = new CoopRoom(""); var a = new CoopRoom(host.code);
             var b = new CoopRoom(host.code); var c = new CoopRoom(host.code)) {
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
            survival(battle,host);
            battle.close();
            battle=new CoopBattle(host.mode);
            battle.step(host);
            progression(battle,host,clients);
            try (var extra = new CoopRoom(host.code)) {
                throw new AssertionError("capacity, extra slot " + extra.slot);
            } catch (IOException expected) {
                if (!"Room unavailable or full".equals(expected.getMessage())) throw expected;
            }
            int freed = c.slot;
            disconnect(c);
            for (int i = 0; i < 300 && host.peers.get(freed) != null; i++) Thread.sleep(10);
            battle.step(host);
            if (ByteBuffer.wrap(battle.snapshot()).getInt(12+4*freed) != -1) throw new AssertionError("stale ship");
            try (var replacement = new CoopRoom(host.code)) {
                // Первый кадр может прийти до уведомления ведущего о подключении.
                for (int i=0;i<300 && host.peers.get(freed)==null;i++) Thread.sleep(10);
                battle.step(host);
                host.frame=battle.snapshot();
                if (replacement.slot!=freed || ByteBuffer.wrap(host.frame).getInt(12+4*freed)<=0)
                    throw new AssertionError("rejoin at host");
                for (int i=0;i<300 && !java.util.Arrays.equals(replacement.frame,host.frame);i++) Thread.sleep(10);
                if (!java.util.Arrays.equals(replacement.frame,host.frame))
                    throw new AssertionError("rejoin at client");
            }
            System.out.println("Relay: four pilots, live wave, wing fire, identical snapshots, capacity and rejoin");
        }
    }
}
