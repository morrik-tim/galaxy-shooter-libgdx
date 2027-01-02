package com.mrtgames.core.coop;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import com.mrtgames.core.network.RelayConnection;

/** Хост передаёт один кадр на всех ведомых. Отправка и приём независимы от отрисовки. */
final class OnlineRelay {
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
        return RelayConnection.open();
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
                out.writeBytes("GSH2");
                out.writeLong(owner);
                out.writeBytes(pin.isEmpty() ? "----" : pin);
            } else {
                out.writeBytes("GS02");
                out.write(invite.isEmpty() ? new byte[8] : invite.getBytes(StandardCharsets.US_ASCII));
            }
            out.writeBytes(room.identity);
            out.flush();
            int id = in.readUnsignedByte();
            if (id == 254) throw new IOException("coop.incompatible");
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
                        byte[] frame = room.pollControl();
                        if (frame != null) {
                            out.writeInt(frame.length);
                            out.write(frame);
                            out.flush();
                            continue;
                        }
                        frame = room.frame;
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
                                (input.x()==1278?638:input.x()==1277?637:input.x()==1276?636:Math.min(635,input.x()/2))+639*((input.keys()>>5)&1),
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
                    if(size>=-4 && size<=-2) {
                        room.terminalReason=size==-2?"kicked":size==-3?"banned":"hostLeft";
                        throw new IOException("Session ended: "+room.terminalReason);
                    }
                    if (size < 0 || size > 65536) throw new IOException("Bad frame");
                    byte[] data = new byte[size];
                    in.readFully(data);
                    // Событие перехода сохраняется, даже если следующий кадр
                    // уже успел заменить roster до отрисовки клиента.
                    if (CoopLobby.isRoster(data)) {
                        room.seenLobbyEpoch=java.nio.ByteBuffer.wrap(data).getInt(16);
                        if (room.inMatch) room.lobbyRequested=true;
                    }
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
        if (keys==254 || keys==253) {
            room.peers.set(i, keys==254 ? null : new CoopRoom.Peer());
            return;
        }
        if (keys == 255) {
            // Слот остаётся зарезервированным на ретрансляторе. Сохраняем Peer,
            // чтобы хост продолжал показывать прежний корабль без управления.
            var peer = room.peers.get(i);
            if (peer != null) { peer.seen = 0; peer.reserveSeconds=x; }
            return;
        }
        var peer = room.peers.get(i);
        if (peer == null) peer = new CoopRoom.Peer();
        if (x<1278 && y<600) {
            keys|=(x/639)*32+(y/300)*64;
            x=(x%639)*2;
            y=(y%300)*2;
            if (x>=1272) x=x==1272?1276:x==1274?1277:1278;
        }
        var cmd=new CoopRoom.Input(keys,x,y);
        if (room.trace!=null) room.trace.log(System.nanoTime(),"receive",i,-1,CoopTrace.key(cmd),5);
        room.receive(peer,i,cmd);
        room.peers.set(i, peer);
    }
}
