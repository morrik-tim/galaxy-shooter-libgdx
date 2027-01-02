package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.mrtgames.core.screens.settings.GameSettings;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Отдельное соединение меню. Игровые кадры не ждут ответов каталога. */
final class CoopDirectory {
    // Идентификатор не меняется между запусками и не зависит от никнейма.
    final long owner = ownerId();
    private static long ownerId() {
        try { return java.util.UUID.fromString(GameSettings.pilotId()).getMostSignificantBits(); }
        catch (IllegalArgumentException ignored) { return new SecureRandom().nextLong(); }
    }
    private record Request(int generation,String action,String target,String pin) {}
    private final LinkedBlockingQueue<Request> commands = new LinkedBlockingQueue<>(1);
    private volatile String page="idle", name="";
    private volatile int generation;
    private volatile boolean closed;
    JsonValue rows, invite;
    String code="", status="";
    boolean busy, connected;
    private boolean visible=Gdx.app.getPreferences("GalaxyShooterSettings").getBoolean("allowInvites",true);

    boolean visible() { return visible; }

    void toggleVisibility() {
        visible=!visible;
        Gdx.app.getPreferences("GalaxyShooterSettings").putBoolean("allowInvites",visible).flush();
        show("home");
    }

    CoopDirectory() { this(true); }
    CoopDirectory(boolean connect) { if(connect) CoopRoom.start(this::run); }

    void show(String next) {
        name=GameSettings.pilotName();
        if (!visible) next=switch(next) {
            case "menu" -> "idle";
            case "home" -> "hidden";
            case "rooms" -> "hiddenRooms";
            default -> next;
        };
        if (next.equals(page)) return;
        page=next;
        generation++;
        commands.clear();
        busy=false;
        rows=invite=null;
        code=status="";
    }

    void send(String action,String target,String pin) {
        if (busy) return;
        if (!connected) { status="failed"; return; }
        busy=commands.offer(new Request(generation,action,target,pin));
        status="";
        invite=null;
    }

    void close() { closed=true; }

    private void run() {
        while (!closed) {
            try {
                if (page.equals("idle")) { Thread.sleep(250); continue; }
                try (var socket=com.mrtgames.core.network.RelayConnection.open()) {
                    var out=new DataOutputStream(socket.getOutputStream());
                    var in=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));
                    out.writeBytes("GSD2");
                    out.writeLong(owner);
                    var json=new JsonReader();
                    boolean first=true;
                    while (!closed && !page.equals("idle")) {
                        Request req=commands.poll(first?0:1000,TimeUnit.MILLISECONDS);
                        first=false;
                        int stamp=generation;
                        if (req!=null && req.generation()!=stamp) continue;
                        String command=req==null?"\t\t":req.action()+"\t"+req.target()+"\t"+req.pin();
                        out.write((name+"\t"+page+"\t"+command+"\n").getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        String line=in.readLine();
                        if (line==null) throw new EOFException();
                        JsonValue result=json.parse(line);
                        Gdx.app.postRunnable(()->{
                            if (closed || generation!=stamp || (busy && req==null)) return;
                            connected=true;
                            rows=result.get("rows");
                            invite=result.get("invite");
                            if (req!=null) {
                                busy=false;
                                status=result.getString("status","");
                                code=result.getString("code","");
                            }
                        });
                    }
                }
            } catch (Exception unavailable) {
                if (closed) return;
                Gdx.app.postRunnable(()->{
                    connected=false;
                    rows=invite=null;
                    if (busy) status="failed";
                    busy=false;
                    commands.clear();
                });
                try { Thread.sleep(5000); }
                catch (InterruptedException stopped) { return; }
            }
        }
    }
}
