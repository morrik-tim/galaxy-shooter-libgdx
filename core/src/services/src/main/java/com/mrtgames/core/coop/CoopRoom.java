package com.mrtgames.core.coop;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Один поток на подключение. Игра читает только последнюю команду, клиенты получают готовый кадр. */
final class CoopRoom implements AutoCloseable {
    GameMode mode=GameMode.NORMAL;
    record Input(int keys, int x, int y) {}
    static final Input IDLE = new Input(0, 0, 0);
    static final class Peer {
        volatile Input input = IDLE;
        volatile long seen;
        final char[] nick = "            ".toCharArray();
        volatile String name = "";
        Input current() { return System.nanoTime() - seen < 500_000_000L ? input : IDLE; }
    }
    // Во время ожидания передаём по одной букве вместо координат прицела.
    static final String LETTERS = " abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    volatile String nickname = "";
    private int letter;
    volatile boolean inMatch;
    Input outgoing() {
        String name = nickname;
        if (name.isEmpty() || inMatch && letter>=24) return controls;
        int n = letter++ % 12;
        return new Input(n,1279,n < name.length() ? Math.max(0,LETTERS.indexOf(name.charAt(n))) : 0);
    }
    boolean friendly;
    final String[] names = {"P1","P2","P3","P4"};
    void receive(Peer peer, int i, Input cmd) {
        if (cmd.x == 1279 && cmd.keys < 12 && cmd.y < LETTERS.length()) {
            peer.nick[cmd.keys] = LETTERS.charAt(cmd.y);
            peer.name = new String(peer.nick).trim();
        } else peer.input = cmd;
        peer.seen = System.nanoTime();
    }
    void writeNames(DataOutputStream out) throws IOException {
        for (String name : names)
            for (int k=0;k<12;k++) out.writeChar(k<name.length()?name.charAt(k):' ');
    }
    void readNames(java.nio.ByteBuffer data) {
        for (int i=0;i<4;i++) {
            StringBuilder name = new StringBuilder();
            for (int k=0;k<12;k++) {
                char c = data.getChar();
                if (LETTERS.indexOf(c)>=0) name.append(c);
            }
            names[i] = name.toString().trim();
        }
    }
    final AtomicReferenceArray<Peer> peers = new AtomicReferenceArray<>(4);
    volatile byte[] frame = new byte[0];
    volatile Input controls = IDLE;
    volatile int slot;
    volatile String error;
    private final Socket client;

    final String code;

    /** Воспроизведение записанных снимков без подключения к ретранслятору. */
    CoopRoom() { code=""; client=null; }

    CoopRoom(String invite) throws IOException, java.security.GeneralSecurityException {
        var relay = new OnlineRelay(this, invite);
        code = relay.code;
        client = relay.start();
    }

    static void start(Runnable task) {
        Thread thread = new Thread(task, "coop-link");
        thread.setDaemon(true);
        thread.start();
    }

    public void close() throws IOException { if (client!=null) client.close(); }
}
