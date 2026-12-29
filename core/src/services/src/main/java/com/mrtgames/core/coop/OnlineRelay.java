package com.mrtgames.core.coop;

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
    private final CoopRoom room;
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    final String code;

    OnlineRelay(CoopRoom room, String invite) throws IOException, GeneralSecurityException {
        this(room,invite,connect(invite));
    }

    static SSLSocket connect(String invite) throws IOException, GeneralSecurityException {
        if (!invite.isEmpty() && !invite.matches("[A-HJ-NP-Z2-9]{8}"))
            throw new IOException("Invalid room code");
        var trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);
        try (var pem = Objects.requireNonNull(OnlineRelay.class.getResourceAsStream("/galaxy-relay.pem"))) {
            trust.setCertificateEntry("relay", CertificateFactory.getInstance("X.509").generateCertificate(pem));
        }
        var manager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        manager.init(trust);
        var context = SSLContext.getInstance("TLS");
        context.init(null, manager.getTrustManagers(), null);
        var socket = (SSLSocket) context.getSocketFactory().createSocket();
        try {
            var params = socket.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(params);
            socket.connect(new InetSocketAddress(HOST, 443), 6000);
            socket.setSoTimeout(6000);
            socket.setTcpNoDelay(true);
            socket.startHandshake();
            return socket;
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    OnlineRelay(CoopRoom room,String invite,Socket socket) throws IOException {
        this(room,invite,socket,null,0);
    }

    OnlineRelay(CoopRoom room,String invite,Socket socket,String pin,long owner) throws IOException {
        this.socket=socket;
        this.room=room;
        try {
            in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            if (pin != null) {
                out.writeBytes("GSH1");
                out.writeLong(owner);
                out.writeBytes(pin.isEmpty() ? "----" : pin);
            } else {
                out.writeBytes("GS01");
                out.write(invite.isEmpty() ? new byte[8] : invite.getBytes(StandardCharsets.US_ASCII));
            }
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
        CoopRoom.start(() -> pump(true));
        CoopRoom.start(() -> pump(false));
        return socket;
    }

    static boolean sameFrame(byte[] previous,byte[] next) {
        if (previous==next) return true;
        if (previous==null || previous.length!=next.length) return false;
        if (next.length<CoopBattle.HEADER) return java.util.Arrays.equals(previous,next);
        int id=CoopBattle.SNAPSHOT_OFFSET;
        return java.util.Arrays.equals(previous,0,id,next,0,id)
                && java.util.Arrays.equals(previous,id+4,next.length,next,id+4,next.length);
    }

    private void pump(boolean sending) {
        byte[] previous=null;
        CoopRoom.Input lastInput=null;
        long deadline=0, heartbeat=0;
        try {
            while (!socket.isClosed()) {
                if (sending) {
                    long remaining=deadline-System.nanoTime();
                    if (remaining>0) {
                        Thread.sleep(remaining/1_000_000L,(int)(remaining%1_000_000L));
                        continue;
                    }
                    // После медленной записи не пытаемся дослать пропущенные интервалы.
                    deadline=System.nanoTime()+1_000_000_000L/30;
                }
                var trace=room.trace;
                long start=trace==null?0:System.nanoTime();
                if (sending) {
                    int tick=-1, command=-1, bytes=5;
                    if (room.slot == 0) {
                        byte[] frame = room.frame;
                        if (frame.length > 65536) throw new IOException("Snapshot too large");
                        if (System.nanoTime()<heartbeat && sameFrame(previous,frame)) continue;
                        previous=frame;
                        heartbeat=System.nanoTime()+1_000_000_000L;
                        if (trace!=null) { tick=CoopTrace.tick(frame); command=CoopTrace.sequence(frame); bytes=frame.length+4; }
                        out.writeInt(frame.length);
                        out.write(frame);
                    } else {
                        var input = room.outgoing();
                        if (trace!=null) command=CoopTrace.key(input);
                        // Ретранслятор принимает пять бит кнопок. Два флага движения кодируем в координатах.
                        if (input.x()<1279) input=new CoopRoom.Input(input.keys()&31,
                                (input.x()==1278?638:input.x()==1277?637:input.x()/2)+639*((input.keys()>>5)&1),
                                Math.min(299,input.y()/2)+300*((input.keys()>>6)&1));
                        if (System.nanoTime()<heartbeat && input.equals(lastInput)) continue;
                        lastInput=input;
                        heartbeat=System.nanoTime()+150_000_000L;
                        out.writeByte(input.keys());
                        out.writeShort(input.x());
                        out.writeShort(input.y());
                    }
                    out.flush();
                    if (trace!=null) trace.log(start,"send",room.slot,tick,command,bytes);
                } else if (room.slot == 0) {
                    for (int i = 1; i < 4; i++) readPilot(i);
                    if (trace!=null) trace.log(start,"read",0,-1,-1,15);
                } else {
                    int size = in.readInt();
                    if (size < 0 || size > 65536) throw new IOException("Bad frame");
                    byte[] data = new byte[size];
                    in.readFully(data);
                    if (trace!=null) trace.log(start,"read",room.slot,CoopTrace.tick(data),CoopTrace.sequence(data),size+4);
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
        if (peer == null) peer = new CoopRoom.Peer();
        if (x<1278 && y<600) {
            keys|=(x/639)*32+(y/300)*64;
            x=(x%639)*2;
            y=(y%300)*2;
            if (x>=1274) x=x==1274?1277:1278;
        }
        var cmd=new CoopRoom.Input(keys,x,y);
        if (room.trace!=null) room.trace.log(System.nanoTime(),"receive",i,-1,CoopTrace.key(cmd),5);
        room.receive(peer,i,cmd);
        room.peers.set(i, peer);
    }
}
