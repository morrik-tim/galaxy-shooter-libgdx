package com.mrtgames.core.main;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import java.io.IOException;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;

/** Подготовка сетевого забега. Подключение выполняется вне потока отрисовки. */
final class CoopLobby extends InputAdapter {
    private static final int ROSTER = 0x47534c42;
    private final List<String> addresses = new ArrayList<>();
    private String nick = Gdx.app.getPreferences("GalaxyShooterSettings").getString("pilotName", "");
    private boolean editing;
    private boolean online = true, connecting;
    private int address, request, mask, hovered;
    private String input = "", error = "", invite;
    private float copied;
    LanRoom room;
    boolean host, start, exit;

    CoopLobby() {
        String role=System.getProperty("galaxy.lanRole");
        if (role!=null) {
            online=false;
            input=System.getProperty("galaxy.lanHost","127.0.0.1");
            addresses.add(input);
            connect(role.equals("host"));
        }
        try {
            for (var net : java.util.Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!net.isUp()) continue;
                for (var ip : java.util.Collections.list(net.getInetAddresses()))
                    if (ip instanceof Inet4Address && ip.isSiteLocalAddress()) addresses.add(ip.getHostAddress());
            }
        } catch (SocketException e) {
            Gdx.app.error("LAN", "Cannot list interfaces", e);
        }
        addresses.add("127.0.0.1");
    }

    private boolean button(UiCanvas g, String title, int x, int y, int width, boolean primary) {
        boolean over = contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, 38);
        drawButton(g, title, x, y, width, 38, over, primary);
        if (!over) return false;
        hovered = x + 400*y;
        if (!Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) return false;
        Sfx.CLICK.play();
        return true;
    }

    void draw(UiCanvas g) {
        hovered = 0;
        drawPanel(g, 200, 300, 360, 540);
        drawTitle(g, tr("coop.title"), 200, 86, CYAN);
        if (room != null && room.error != null) {
            close();
            error = "coop.failed";
        }
        if (connecting || (room != null && !host && room.slot == 0)) {
            drawFitted(g, tr("coop.connecting"), 200, 300, BUTTON_FONT, CYAN, 308);
            if (button(g, tr("back"), 200, 516, 296, false)) close();
        } else if (room == null) {
            setup(g);
        } else {
            roster(g);
        }
        Sfx.hover(hovered);
    }

    private void setup(UiCanvas g) {
        if (button(g, tr("coop.online"), 123, 134, 142, online)
                || button(g, "LAN", 277, 134, 142, !online)) {
            online = GamePanel.mouseX < 200;
            input = error = "";
        }
        if (button(g, tr("coop.nick")+"   "+nick+(editing?"|":""), 200, 185, 296, editing)) editing = !editing;
        if (online) drawFitted(g, tr("coop.limit"), 200, 224, SMALL_FONT, MUTED, 296);
        else if (button(g, "IP   " + addresses.get(address) + "   >", 200, 229, 296, false))
            address = (address + 1) % addresses.size();
        if (button(g, tr("coop.create"), 200, 275, 296, true)) connect(true);
        drawFitted(g, tr(online ? "coop.code" : "coop.ip"), 200, 324, BODY_FONT, CYAN, 296);
        g.setColor(new java.awt.Color(76,186,228,140));
        g.fillRect(52,370,176,1);
        drawFitted(g, input + (System.currentTimeMillis() % 1000 < 550 ? "|" : " "),
                140, 357, BUTTON_FONT, TEXT, 174);
        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT) && GamePanel.mouseY > 300) editing = false;
        if (button(g, tr("coop.paste"), 294, 350, 108, false)) paste();
        if (button(g, tr("coop.join"), 200, 412, 296, false)) connect(false);
        if (!error.isEmpty()) drawFitted(g, tr(error), 200, 468, BODY_FONT, DANGER, 312);
        if (button(g, tr("back"), 200, 516, 296, false)) exit = true;
    }

    private void roster(UiCanvas g) {
        // Отдельный заголовок отличает состав комнаты от первого кадра боя.
        if (host) {
            int active = 1;
            for (int i = 1; i < 4; i++) {
                var peer = room.peers.get(i);
                if (peer != null && peer.seen != 0) active |= 1 << i;
            }
            boolean changed = false;
            for (int i=1;i<4;i++) {
                var peer = room.peers.get(i);
                String name = peer == null ? "" : peer.name;
                if (name.isBlank()) name = "P"+(i+1);
                if (!room.names[i].equals(name)) changed = true;
                room.names[i] = name;
            }
            if (button(g,tr(room.friendly?"coop.ffon":"coop.ffoff"),200,395,296,false)) {
                room.friendly = !room.friendly;
                changed = true;
            }
            if (mask != active || changed) {
                mask = active;
                var packet = ByteBuffer.allocate(124).putInt(ROSTER).putInt(mask).putInt(room.friendly?1:0);
                packet.position(28);
                for (String name:room.names)
                    for (int k=0;k<12;k++) packet.putChar(k<name.length()?name.charAt(k):' ');
                room.frame = packet.array();
            }
        } else {
            var frame = ByteBuffer.wrap(room.frame);
            if (frame.remaining() >= 28) {
                int header = frame.getInt();
                if (header == ROSTER && frame.limit()>=124) {
                    mask = frame.getInt() & 15;
                    room.friendly = frame.getInt()!=0;
                    frame.position(28);
                    room.readNames(frame);
                }
                else if (header == 1273 && frame.limit()>=136 && frame.getShort(134)==0x4753) start = true;
            }
            drawFitted(g,tr(room.friendly?"coop.ffon":"coop.ffoff"),200,401,BODY_FONT,GOLD,300);
            mask |= 1 | (1 << room.slot);
        }
        drawFitted(g, tr(online ? "coop.code" : "coop.ip"), 200, 126, BODY_FONT, MUTED, 296);
        drawFitted(g, invite, 200, 162, VALUE_FONT, GOLD, 296);
        copied -= Gdx.graphics.getDeltaTime();
        if (button(g, tr(copied > 0 ? "coop.copied" : "coop.copy"), 200, 198, 246, false)) {
            Gdx.app.getClipboard().setContents(invite);
            copied = 2;
        }
        drawBadge(g, tr("coop.squad") + "   " + Integer.bitCount(mask) + " / 4", 200, 241);
        for (int i = 0; i < 4; i++) {
            boolean active = (mask & (1 << i)) != 0;
            String name = active ? room.names[i] + (i==0?" · "+tr("coop.host"):"") : tr("coop.free");
            boolean self = i == room.slot;
            drawFitted(g, "P" + (i+1) + "   " + name + (self ? "  ·  " + tr("coop.you") : ""),
                    200, 276 + 28*i, BUTTON_FONT, active ? CoopLab.COLORS[i] : MUTED, 300);
        }
        if (host) {
            if (button(g, tr("coop.launch"), 200, 452, 296, true)) start = true;
        } else drawFitted(g, tr("coop.wait"), 200, 456, BODY_FONT, CYAN, 300);
        if (button(g, tr("coop.leave"), 200, 516, 296, false)) close();
    }

    private void connect(boolean hosting) {
        if (connecting || room != null) return;
        if (!hosting && !input.matches(online ? "[A-HJ-NP-Z2-9]{8}" : "[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            error = "coop.invalid";
            return;
        }
        host = hosting;
        connecting = true;
        error = "";
        int ticket = ++request;
        boolean internet = online;
        String target = hosting ? (internet ? "" : addresses.get(address)) : input;
        LanRoom.start(() -> {
            try {
                LanRoom link = internet ? new LanRoom(target) : new LanRoom(parseAddress(target), hosting);
                Gdx.app.postRunnable(() -> {
                    if (ticket != request) { disconnect(link); return; }
                    connecting = false;
                    room = link;
                    String name = nick.trim();
                    Gdx.app.getPreferences("GalaxyShooterSettings").putString("pilotName",name).flush();
                    if (hosting) room.names[0] = name.isEmpty()?"P1":name;
                    else room.nickname = name;
                    invite = internet ? link.code : target;
                });
            } catch (Exception failure) {
                Gdx.app.postRunnable(() -> {
                    if (ticket != request) return;
                    connecting = false;
                    error = "coop.failed";
                    Gdx.app.error("Coop", "Connection failed", failure);
                });
            }
        });
    }

    private static InetAddress parseAddress(String ip) throws UnknownHostException {
        String[] parts = ip.split("\\.");
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            int value = Integer.parseInt(parts[i]);
            if (value > 255) throw new UnknownHostException();
            bytes[i] = (byte)value;
        }
        return InetAddress.getByAddress(bytes);
    }

    private void paste() {
        String value = Gdx.app.getClipboard().getContents();
        if (value == null) return;
        input = "";
        for (char c : value.strip().toCharArray()) keyTyped(c);
    }

    @Override public boolean keyTyped(char c) {
        if (editing && !connecting && room == null) {
            if (nick.length()<12 && LanRoom.LETTERS.indexOf(c)>=0) nick+=c;
            return true;
        }
        if (connecting || room != null || input.length() >= (online ? 8 : 15)) return false;
        if (c >= '0' && c <= '9' || (online ? c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' : c == '.')) {
            input += String.valueOf(c).toUpperCase(Locale.ROOT);
            error = "";
        }
        return true;
    }

    @Override public boolean keyDown(int key) {
        if (key == Input.Keys.ESCAPE) {
            if (connecting || room != null) close();
            else exit = true;
        } else if (!connecting && room == null) {
            if (editing) {
                if (key == Input.Keys.BACKSPACE && !nick.isEmpty()) nick=nick.substring(0,nick.length()-1);
                if (key == Input.Keys.ENTER || key == Input.Keys.TAB) editing=false;
                return true;
            }
            if (key == Input.Keys.BACKSPACE && !input.isEmpty()) input = input.substring(0, input.length()-1);
            if (key == Input.Keys.V && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
                    || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT))) paste();
            if (key == Input.Keys.ENTER) connect(false);
        } else if (room != null && host && key == Input.Keys.ENTER) start = true;
        return true;
    }

    void close() {
        request++;
        connecting = start = false;
        mask = 0;
        copied = 0;
        if (room != null) disconnect(room);
        room = null;
    }

    private static void disconnect(LanRoom link) {
        try { link.close(); }
        catch (IOException e) { Gdx.app.error("Coop", "Disconnect failed", e); }
    }
}
