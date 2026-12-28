package com.mrtgames.core.main;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.ByteBuffer;

public final class CoopProbe {
    private static void disconnect(LanRoom client) throws IOException { client.close(); }

    public static void main(String[] args) throws Exception {
        var ip = InetAddress.getByName("127.0.0.1");
        try (var host = new LanRoom(ip,true); var a = new LanRoom(ip,false);
             var b = new LanRoom(ip,false); var c = new LanRoom(ip,false)) {
            var battle = new CoopBattle();
            var clients = new LanRoom[]{a,b,c};
            for (int i = 0; i < 3; i++) clients[i].controls = new LanRoom.Input(17, 200+i*200, 30);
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
                for (int i = 0; i < 100 && !java.util.Arrays.equals(peer.frame,host.frame); i++) Thread.sleep(10);
                if (!java.util.Arrays.equals(peer.frame,host.frame)) throw new AssertionError("snapshot");
                if (ByteBuffer.wrap(peer.frame).getInt(12+4*peer.slot) <= 0) throw new AssertionError("ship");
            }
            try (var extra = new LanRoom(ip,false)) {
                for (int i = 0; i < 100 && extra.error == null; i++) Thread.sleep(10);
                if (extra.error == null || extra.slot != 0) throw new AssertionError("capacity");
            }
            int freed = c.slot;
            disconnect(c);
            for (int i = 0; i < 100 && host.peers.get(freed) != null; i++) Thread.sleep(10);
            battle.step(host);
            if (ByteBuffer.wrap(battle.snapshot()).getInt(12+4*freed) != -1) throw new AssertionError("stale ship");
            try (var replacement = new LanRoom(ip,false)) {
                for (int i = 0; i < 100 && replacement.frame.length == 0; i++) Thread.sleep(10);
                battle.step(host);
                if (replacement.slot != freed || ByteBuffer.wrap(battle.snapshot()).getInt(12+4*freed) <= 0)
                    throw new AssertionError("rejoin");
            }
            System.out.println("LAN: four pilots, live wave, wing fire, identical snapshots, capacity and rejoin");
        }
    }
}
