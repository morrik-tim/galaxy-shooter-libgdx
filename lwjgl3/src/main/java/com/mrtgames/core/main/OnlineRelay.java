package com.mrtgames.core.main;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.util.Objects;

/** Хост передаёт один кадр на всех ведомых. Отправка и приём независимы от отрисовки. */
final class OnlineRelay {
    private static final String HOST = "217.196.103.47";
    private final LanRoom room;
    private final SSLSocket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    final String code;

    OnlineRelay(LanRoom room, String invite) throws IOException, GeneralSecurityException {
        this.room = room;
        if (!invite.isEmpty() && !invite.matches("[A-HJ-NP-Z2-9]{8}"))
            throw new IOException("Invalid room code");
        var trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);
        try (var pem = Objects.requireNonNull(getClass().getResourceAsStream("/galaxy-relay.pem"))) {
            trust.setCertificateEntry("relay", CertificateFactory.getInstance("X.509").generateCertificate(pem));
        }
        var manager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        manager.init(trust);
        var context = SSLContext.getInstance("TLS");
        context.init(null, manager.getTrustManagers(), null);
        socket = (SSLSocket) context.getSocketFactory().createSocket();
        try {
            var params = socket.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(params);
            socket.connect(new InetSocketAddress(HOST, 443), 6000);
            socket.setSoTimeout(6000);
            socket.setTcpNoDelay(true);
            socket.startHandshake();
            in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            out.writeBytes("GS01");
            out.write(invite.isEmpty() ? new byte[8] : invite.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            int id = in.readUnsignedByte();
            if (id > 3 || (id == 0) != invite.isEmpty()) throw new IOException("Room unavailable or full");
            byte[] token = new byte[8];
            in.readFully(token);
            code = new String(token, StandardCharsets.US_ASCII);
            room.slot = id;
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    Socket start() {
        LanRoom.start(() -> pump(true));
        LanRoom.start(() -> pump(false));
        return socket;
    }

    private void pump(boolean sending) {
        try {
            while (!socket.isClosed()) {
                if (sending) {
                    if (room.slot == 0) {
                        byte[] frame = room.frame;
                        if (frame.length > 65536) throw new IOException("Snapshot too large");
                        out.writeInt(frame.length);
                        out.write(frame);
                    } else {
                        var input = room.controls;
                        out.writeByte(input.keys());
                        out.writeShort(input.x());
                        out.writeShort(input.y());
                    }
                    out.flush();
                    Thread.sleep(33);
                } else if (room.slot == 0) {
                    for (int i = 1; i < 4; i++) readPilot(i);
                } else {
                    int size = in.readInt();
                    if (size < 0 || size > 65536) throw new IOException("Bad frame");
                    byte[] data = new byte[size];
                    in.readFully(data);
                    room.frame = data;
                }
            }
        } catch (IOException | InterruptedException e) {
            room.error = "Connection lost / Esc";
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    private void readPilot(int i) throws IOException {
        int keys = in.readUnsignedByte(), x = in.readUnsignedShort(), y = in.readUnsignedShort();
        if (keys == 255) {
            room.peers.set(i, null);
            return;
        }
        var peer = room.peers.get(i);
        if (peer == null) peer = new LanRoom.Peer(null);
        peer.input = new LanRoom.Input(keys, x, y);
        peer.seen = System.nanoTime();
        room.peers.set(i, peer);
    }
}
