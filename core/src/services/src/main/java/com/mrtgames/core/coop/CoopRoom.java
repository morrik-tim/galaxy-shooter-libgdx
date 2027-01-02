package com.mrtgames.core.coop;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Один поток на подключение. Игра читает только последнюю команду, клиенты получают готовый кадр. */
final class CoopRoom implements AutoCloseable {
    final CoopTrace trace=CoopTrace.open();
    GameMode mode=GameMode.NORMAL;
    record Input(int keys, int x, int y) {}
    static final Input IDLE = new Input(0, 0, 0);
    // Сохраняем нажатие и отпускание даже при смене прицела между сетевыми тактами.
    private static final class Actions {
        private final java.util.ArrayDeque<Input> edges = new java.util.ArrayDeque<>();
        private static boolean action(Input cmd) { return cmd.x==1277 || cmd.x==1278; }
        void record(Input old,Input next) {
            boolean wasFiring = old.x < 1279 && (old.keys & 16) != 0;
            boolean fireChanged = next.x < 1279 && wasFiring != ((next.keys & 16) != 0);
            if (fireChanged || old.x!=next.x && (action(old) || action(next))) {
                if (edges.size()==8) edges.removeFirst();
                edges.addLast(next);
            }
        }
        Input poll(Input latest) { return edges.isEmpty()?latest:edges.removeFirst(); }
        void clear() { edges.clear(); }
    }

    static final class Peer {
        private Input input = IDLE;
        private final Actions actions=new Actions();
        private volatile int pendingRun=-1;
        synchronized void restart(int run) {
            reset();
            pendingRun=run%601;
        }
        boolean waiting() { return pendingRun>=0; }

        synchronized void accept(Input cmd) {
            if (cmd.x==1279 && cmd.keys==12) {
                if (cmd.y==pendingRun) pendingRun=-1;
                return;
            }
            if (waiting()) return;
            seen=System.nanoTime();
            actions.record(input,cmd);
            input=cmd;
        }

        synchronized void reset() { actions.clear(); input=IDLE; }
        volatile long seen;
        volatile int reserveSeconds;
        volatile int lobbyAck=-1;
        final char[] nick = "            ".toCharArray();
        volatile String name = "";
        synchronized Input current(boolean playing) {
            if (System.nanoTime()-seen>=500_000_000L) { reset(); return IDLE; }
            if (!playing) actions.clear();
            return actions.poll(input);
        }
    }
    // Во время ожидания передаём по одной букве вместо координат прицела.
    static final String LETTERS = " abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    volatile String nickname = "";
    private int letter;
    volatile boolean inMatch;
    volatile boolean lobbyRequested;
    private final Actions pending=new Actions();

    synchronized void submit(Input next,boolean playing) {
        if (confirmRun>=0) return;
        if (playing && slot!=0) pending.record(controls,next);
        else pending.clear();
        controls=next;
    }

    private int confirmRun=-1;

    // Хост повторяет запрос в снимках, пока не увидит границу забега в TCP-потоке гостя.
    synchronized void confirm(int run,boolean requested) {
        if (requested) {
            pending.clear();
            controls=IDLE;
        }
        confirmRun=requested?run%601:-1;
    }

    synchronized Input outgoing() {
        if (!inMatch && seenLobbyEpoch>=0 && sentLobbyEpoch!=seenLobbyEpoch) {
            sentLobbyEpoch=seenLobbyEpoch;
            return new Input(13,1279,seenLobbyEpoch);
        }
        if (confirmRun>=0) return new Input(12,1279,confirmRun);
        String name = nickname;
        if (name.isEmpty() || inMatch && letter>=24) return pending.poll(controls);
        int n = letter++ % 12;
        return new Input(n,1279,n < name.length() ? Math.max(0,LETTERS.indexOf(name.charAt(n))) : 0);
    }
    boolean friendly;
    volatile boolean allowActiveJoin;
    volatile int botMask;
    final String[] names = {"P1","P2","P3","P4"};
    void receive(Peer peer, int i, Input cmd) {
        if (cmd.x==1279 && cmd.keys==13) {
            peer.lobbyAck=cmd.y;
            peer.seen=System.nanoTime();
        } else if (cmd.x == 1279 && cmd.keys < 12 && cmd.y < LETTERS.length()) {
            peer.nick[cmd.keys] = LETTERS.charAt(cmd.y);
            peer.name = new String(peer.nick).trim();
            peer.seen = System.nanoTime();
        } else peer.accept(cmd);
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
    private volatile byte[] controlFrame;
    volatile Input controls = IDLE;
    volatile int slot;
    volatile String error;
    volatile String terminalReason;
    private final Socket client;

    final String code;
    volatile int lobbyEpoch, seenLobbyEpoch=-1;
    private int sentLobbyEpoch=-1;
    boolean canStart() {
        for (int i=1;i<4;i++) {
            var peer=peers.get(i);
            if (peer!=null && peer.seen!=0 && peer.lobbyAck!=lobbyEpoch) return false;
        }
        return true;
    }
    String identity=com.mrtgames.core.screens.settings.GameSettings.pilotId();

    synchronized void requestKick(int slot, boolean block) {
        if (slot < 1 || slot > 3) return;
        controlFrame = new byte[]{'G','S','K','I',(byte)(slot-1),(byte)(block?1:0),0,0,0,0,0,0};
    }

    synchronized byte[] pollControl() {
        byte[] next=controlFrame;
        controlFrame=null;
        return next;
    }

    /** Воспроизведение записанных снимков без подключения к ретранслятору. */
    CoopRoom() { code=""; client=null; }

    CoopRoom(String pin,long owner) throws IOException, java.security.GeneralSecurityException {
        var relay = new OnlineRelay(this,"",OnlineRelay.connect(""),pin,owner);
        code = relay.code;
        client = relay.start();
    }

    CoopRoom(String invite) throws IOException, java.security.GeneralSecurityException {
        var relay = new OnlineRelay(this, invite);
        code = relay.code;
        client = relay.start();
    }

    /** Локальный стенд GS01 с изолированной комнатой. */
    CoopRoom(String invite,Socket loopback) throws IOException {
        this(invite,loopback,java.util.UUID.randomUUID().toString());
    }

    CoopRoom(String invite,Socket loopback,String identity) throws IOException {
        this.identity=identity;
        if (!loopback.getInetAddress().isLoopbackAddress()) throw new IllegalArgumentException();
        loopback.setSoTimeout(6000);
        loopback.setTcpNoDelay(true);
        var relay=new OnlineRelay(this,invite,loopback);
        code=relay.code;
        client=relay.start();
    }

    static void start(Runnable task) {
        Thread thread = new Thread(task, "coop-link");
        thread.setDaemon(true);
        thread.start();
    }

    public void close() throws IOException { try { if (client!=null) client.close(); } finally { if (trace!=null) trace.save(slot); } }
}
