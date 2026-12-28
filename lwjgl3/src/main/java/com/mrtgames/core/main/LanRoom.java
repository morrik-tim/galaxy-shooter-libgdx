package com.mrtgames.core.main;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Один поток на подключение. Игра читает только последнюю команду, клиенты получают готовый кадр. */
final class LanRoom implements AutoCloseable {
    static final int PORT = 35461;
    private static final int VERSION = 0x47530001;
    record Input(int keys, int x, int y) {}
    static final Input IDLE = new Input(0, 0, 0);
    static final class Peer {
        final Socket socket;
        volatile Input input = IDLE;
        volatile long seen;
        final char[] nick = "            ".toCharArray();
        volatile String name = "";
        Peer(Socket socket) { this.socket = socket; }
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
    private final ServerSocket server;
    private final Socket client;

    final String code;

    LanRoom(String invite) throws IOException, java.security.GeneralSecurityException {
        server = null;
        var relay = new OnlineRelay(this, invite);
        code = relay.code;
        client = relay.start();
    }

    LanRoom(InetAddress address, boolean hosting) throws IOException {
        code = null;
        if (!address.isSiteLocalAddress() && !address.isLoopbackAddress())
            throw new IOException("Use a private LAN address");
        if (hosting) {
            client = null;
            server = new ServerSocket(PORT, 4, address);
            start(this::accept);
        } else {
            server = null;
            client = new Socket();
            start(() -> connect(address));
        }
    }

    static void start(Runnable task) {
        Thread thread = new Thread(task, "coop-link");
        thread.setDaemon(true);
        thread.start();
    }

    private void accept() {
        while (!server.isClosed()) {
            try {
                Socket socket = server.accept();
                Peer peer = new Peer(socket);
                int i = 1;
                while (i < 4 && !peers.compareAndSet(i, null, peer)) i++;
                if (i == 4) socket.close();
                else {
                    int id = i;
                    start(() -> serve(peer, id));
                }
            } catch (IOException e) {
                if (!server.isClosed()) error = "Host disconnected";
                return;
            }
        }
    }

    private void serve(Peer peer, int id) {
        try (Socket socket = peer.socket) {
            socket.setSoTimeout(3000);
            socket.setTcpNoDelay(true);
            var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            var out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            if (in.readInt() != VERSION) return;
            out.writeByte(id);
            out.flush();
            while (!server.isClosed()) {
                int keys = in.readUnsignedByte(), x = in.readUnsignedShort(), y = in.readUnsignedShort();
                if (keys > 31 || x > 1280 || y > 600) return;
                receive(peer,id,new Input(keys,x,y));
                byte[] snapshot = frame;
                out.writeInt(snapshot.length);
                out.write(snapshot);
                out.flush();
                Thread.sleep(15);
            }
        } catch (IOException | InterruptedException ignored) {
            // После разрыва место снова доступно.
        } finally { peers.compareAndSet(id, peer, null); }
    }

    private void connect(InetAddress address) {
        try (Socket socket = client) {
            socket.connect(new InetSocketAddress(address, PORT), 3000);
            socket.setSoTimeout(3000);
            socket.setTcpNoDelay(true);
            var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            var out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            out.writeInt(VERSION);
            out.flush();
            slot = in.readUnsignedByte();
            if (slot < 1 || slot > 3) throw new IOException();
            while (!socket.isClosed()) {
                Input cmd = outgoing();
                out.writeByte(cmd.keys());
                out.writeShort(cmd.x());
                out.writeShort(cmd.y());
                out.flush();
                int size = in.readInt();
                if (size < 0 || size > 262144) throw new IOException();
                byte[] bytes = new byte[size];
                in.readFully(bytes);
                frame = bytes;
            }
        } catch (IOException e) { error = "Disconnected or room full"; }
    }

    public void close() throws IOException {
        if (client != null) client.close();
        if (server != null) server.close();
        for (int i = 1; i < 4; i++) {
            Peer peer = peers.get(i);
            if (peer != null && peer.socket != null) peer.socket.close();
        }
    }
}
