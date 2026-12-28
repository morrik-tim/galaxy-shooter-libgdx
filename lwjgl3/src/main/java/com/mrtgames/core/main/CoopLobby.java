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
    private boolean online = true, connecting;
    private int address, request, mask, hovered;
    private String input = "", error = "", invite;
    private float copied;
    LanRoom room;
    boolean host, start, exit;

    CoopLobby() {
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
        if (online) drawFitted(g, tr("coop.limit"), 200, 198, BODY_FONT, MUTED, 296);
        else if (button(g, "IP   " + addresses.get(address) + "   >", 200, 192, 296, false))
            address = (address + 1) % addresses.size();
        if (button(g, tr("coop.create"), 200, 244, 296, true)) connect(true);
        drawFitted(g, tr(online ? "coop.code" : "coop.ip"), 200, 310, BODY_FONT, CYAN, 296);
        drawFitted(g, input + (System.currentTimeMillis() % 1000 < 550 ? "|" : " "),
                140, 357, BUTTON_FONT, TEXT, 174);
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
            if (mask != active) {
                mask = active;
                room.frame = ByteBuffer.allocate(28).putInt(ROSTER).putInt(mask).array();
            }
        } else {
            var frame = ByteBuffer.wrap(room.frame);
            if (frame.remaining() >= 28) {
                int header = frame.getInt();
                if (header == ROSTER) mask = frame.getInt() & 15;
                else if (header == 1273) start = true;
            }
            mask |= 1 | (1 << room.slot);
        }
        drawFitted(g, tr(online ? "coop.code" : "coop.ip"), 200, 126, BODY_FONT, MUTED, 296);
        drawFitted(g, invite, 200, 162, VALUE_FONT, GOLD, 296);
        copied -= Gdx.graphics.getDeltaTime();
        if (button(g, tr(copied > 0 ? "coop.copied" : "coop.copy"), 200, 198, 246, false)) {
            Gdx.app.getClipboard().setContents(invite);
            copied = 2;
        }
        drawBadge(g, tr("coop.squad") + "   " + Integer.bitCount(mask) + " / 4", 200, 253);
        for (int i = 0; i < 4; i++) {
            boolean active = (mask & (1 << i)) != 0;
            String name = tr(i == 0 ? "coop.host" : active ? "coop.pilot" : "coop.free");
            boolean self = i == room.slot;
            drawFitted(g, "P" + (i+1) + "   " + name + (self ? "  ·  " + tr("coop.you") : ""),
                    200, 299 + 32*i, BUTTON_FONT, self ? CYAN : active ? TEXT : MUTED, 300);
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
