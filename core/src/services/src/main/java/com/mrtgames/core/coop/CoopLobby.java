package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.utils.JsonValue;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.ui.UiLayout;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;

/** Подготовка сетевого забега. Подключение выполняется вне потока отрисовки. */
final class CoopLobby extends InputAdapter {
    private static final int ROSTER = 0x47534c42;
    private GameMode mode = GamePanel.getSelectedMode();
    private final String nick = com.mrtgames.core.screens.settings.GameSettings.pilotName();
    private boolean connecting;
    private int request, mask, hovered;
    private int sentBotMask = -1;
    private String input = "", error = "";
    private final CoopDirectory directory;
    private boolean popup, locked, keyOnly;
    private String page="home", pin="", target="";
    private int offset;
    static boolean isRoster(byte[] data) {
        return data != null && data.length==124 && ByteBuffer.wrap(data).getInt()==ROSTER;
    }

    static boolean isBattleStart(byte[] data) {
        return data != null && data.length>=CoopBattle.HEADER
                && CoopLab.validWidth(ByteBuffer.wrap(data).getInt()) && (data[128]&128)==0;
    }

    CoopLobby(CoopDirectory directory,boolean popup) {
        this.directory=directory;
        this.popup=popup;
        if (!popup) screen("home");
    }

    private void screen(String next) {
        page=next;
        offset=0;
        error=pin=input="";
        directory.show(next);
        directory.status="";
    }
    private float copied;
    CoopRoom room;
    boolean host, start, exit;

    private String modeLabel() {
        return tr("mode")+" "+tr(mode.name().toLowerCase(Locale.ROOT));
    }

    private boolean button(UiCanvas g, String title, int x, int y, int width, boolean primary) {
        int height=room!=null && host && !UiLayout.wide() && y>=402 ? 28 : 38;
        boolean over = contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, height);
        drawButton(g, title, x, y, width, height, over, primary);
        if (!over) return false;
        hovered = x + 400*y;
        if (!Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) return false;
        Sfx.CLICK.play();
        return true;
    }

    void draw(UiCanvas g) {
        hovered = 0;
        if (!directory.code.isEmpty() && !connecting && room==null) {
            input=directory.code;
            directory.code="";
            popup=false;
            connect(false);
        }
        if (directory.invite!=null && !connecting && room==null) {
            invitation(g,directory.invite);
            return;
        }
        if (popup && !directory.busy && directory.status.isEmpty()) { exit=true; return; }
        if (popup && !directory.status.isEmpty()) popup=false;
        drawPanel(g, 200, 300, room!=null && UiLayout.wide()?Math.min(1100,UiLayout.availableWidth()-48):360, 576);
        drawTitle(g, tr("coop.title"), 200, 86, CYAN);
        if (room != null && room.error != null) {
            close();
            error = "coop.failed";
        }
        if (directory.busy) {
            drawFitted(g,tr("coop.connecting"),200,300,BUTTON_FONT,CYAN,308);
        } else if (connecting || (room != null && !host && room.slot == 0)) {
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
        switch (page) {
            case "home" -> {
                drawFitted(g,tr("coop.nick")+"   "+nick,200,166,BUTTON_FONT,CYAN,296);
                if (button(g,tr("coop.create"),200,249,296,true)) screen("create");
                if (button(g,tr("coop.browse"),200,309,296,false)) screen("rooms");
                if (button(g,tr(directory.visible()?"coop.visible":"coop.hidden"),200,381,296,false))
                    directory.toggleVisibility();
            }
            case "create", "pin" -> {
                boolean create=page.equals("create");
                if (create) {
                    if (button(g,modeLabel(),200,162,296,false)) mode=mode.next();
                    if (button(g,tr(keyOnly?"coop.keyOnly":locked?"coop.private":"coop.public"),200,215,296,false)) {
                        if (keyOnly) keyOnly=false;
                        else if (locked) { keyOnly=true; locked=false; }
                        else locked=true;
                        pin="";
                    }
                    if (!directory.connected && !keyOnly) {
                        drawFitted(g,tr("coop.offline"),200,252,SMALL_FONT,MUTED,302);
                        if (button(g,tr("coop.keyOnly"),200,439,296,false)) {
                            keyOnly=true;
                            locked=false;
                            pin=error="";
                        }
                    }
                }
                if (!create || locked) {
                    drawFitted(g,tr("coop.pin"),200,275,BODY_FONT,CYAN,300);
                    drawFitted(g,(create?pin:"*".repeat(pin.length()))+"_".repeat(4-pin.length()),200,318,VALUE_FONT,GOLD,250);
                }
                if (button(g,tr(create?"coop.create":"coop.join"),200,385,296,true)) submit();
            }
            case "rooms", "people" -> list(g);
            case "key" -> {
                drawFitted(g,tr("coop.code"),200,196,BODY_FONT,CYAN,296);
                drawFitted(g,input+"_",200,253,VALUE_FONT,GOLD,270);
                if (button(g,tr("coop.paste"),200,311,296,false)) paste();
                if (button(g,tr("coop.join"),200,370,296,true)) submit();
            }
        }
        String message=!error.isEmpty()?error:directory.status.isEmpty()?"":"coop."+directory.status;
        if (!message.isEmpty()) drawFitted(g,tr(message),200,468,BODY_FONT,message.equals("coop.sent")?CYAN:DANGER,312);
        if (button(g,tr("back"),200,516,296,false)) back();
    }

    private void list(UiCanvas g) {
        boolean people=page.equals("people");
        JsonValue rows=directory.rows;
        int size=rows==null?0:rows.size;
        offset=Math.min(offset,Math.max(0,(size-1)/4*4));
        drawFitted(g,tr(people?"coop.people":"coop.rooms")+" · "+size,200,126,BUTTON_FONT,CYAN,310);
        if (people && room != null) {
            int occupied = 1;
            for (int slot = 1; slot < 4; slot++) {
                var peer = room.peers.get(slot);
                if (peer != null && peer.seen != 0) occupied++;
            }
            drawFitted(g,tr("coop.roomCount").replace("{0}",String.valueOf(occupied)),200,148,
                    SMALL_FONT,GOLD,300);
        }
        if (size==0) drawFitted(g,tr(!directory.connected?"coop.offline":rows==null?"coop.connecting":"coop.empty"),200,247,BODY_FONT,MUTED,312);
        for (int i=offset;i<Math.min(size,offset+4);i++) {
            var row=rows.get(i);
            int y=167+(i-offset)*50;
            String label=row.getString("name");
            if (people) label+=" · "+row.getString("id").substring(0,4);
            else label+="  "+row.getInt("count")+"/4"+(row.getBoolean("locked")?"  PIN":"");
            drawFitted(g,label,141,y+(people?5:-3),BUTTON_FONT,CYAN,204);
            String state=people ? row.getString("state","idle") : "";
            if (!people) drawFitted(g,details(row),141,y+14,SMALL_FONT,MUTED,204);
            else drawFitted(g,tr("coop.invite."+state),141,y+20,SMALL_FONT,
                    "accepted".equals(state) ? CYAN : MUTED,204);
            boolean actionable=!people || "idle".equals(state) || "declined".equals(state) || "expired".equals(state);
            if (actionable && button(g,tr(people?"coop.invite":"coop.join"),300,y,108,false)) {
                target=row.getString("id");
                if (people) directory.send("invite",target,"");
                else if (row.getBoolean("locked")) screen("pin");
                else directory.send("join",target,"");
                return;
            }
        }
        if (offset>0 && button(g,"<",105,367,90,false)) offset-=4;
        if (offset+4<size && button(g,">",295,367,90,false)) offset+=4;
        if (!people && button(g,tr("coop.direct"),200,418,296,false)) screen("key");
        if (people && room != null && button(g,tr("coop.launch"),200,418,296,true)) start=true;
    }

    private String details(JsonValue row) {
        String text=tr(GameMode.values()[row.getInt("mode")].name().toLowerCase(Locale.ROOT))+" · "+
                tr(row.getBoolean("ff")?"coop.ffon":"coop.ffoff");
        if (row.getBoolean("active",false)) text+=" · "+tr("wave")+" "+row.getInt("wave",0);
        return text;
    }

    private void invitation(UiCanvas g,JsonValue offer) {
        if (popup) {
            GamePanel.mainMenu.draw(g);
            g.setColor(new java.awt.Color(0,7,19,195));
            g.fillRect(0,0,400,600);
        }
        drawPanel(g,200,300,360,338);
        drawFitted(g,tr("coop.invited"),200,186,BUTTON_FONT,CYAN,320);
        drawFitted(g,offer.getString("name")+" · "+offer.getInt("count")+"/4",200,238,VALUE_FONT,GOLD,305);
        drawFitted(g,details(offer),200,277,BODY_FONT,TEXT,314);
        if (button(g,tr("coop.accept"),200,338,296,true)) directory.send("accept",offer.getString("token"),"");
        if (button(g,tr("coop.decline"),200,397,296,false)) directory.send("decline",offer.getString("token"),"");
    }

    private void submit() {
        if (page.equals("key")) connect(false);
        else if (page.equals("pin") || page.equals("create")) {
            if ((locked || page.equals("pin")) && pin.length()!=4) { error="coop.pin"; return; }
            error="";
            if (page.equals("pin")) directory.send("join",target,pin);
            else connect(true);
        }
    }

    private void back() {
        if (page.equals("home")) exit=true;
        else if (page.equals("people")) screen("host");
        else screen(page.equals("pin") || page.equals("key")?"rooms":"home");
    }

    private void roster(UiCanvas g) {
        boolean wide=UiLayout.wide();
        int spread=wide?Math.min(260,UiLayout.availableWidth()/4):0;
        int info=200-spread, actions=200+spread;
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
            boolean browsing=page.equals("people");
            if (!browsing && button(g,modeLabel(),wide?actions:keyOnly?200:121,wide?140:356,wide?296:keyOnly?296:146,false)) {
                mode=mode.next();
                room.mode=mode;
                changed=true;
            }
            // После возврата из боя на короткое время оставляем в транспортном
            // кадре сигнал перехода, чтобы гости гарантированно его получили.
            if (mask != active || changed || room.botMask != sentBotMask || !isRoster(room.frame)) {
                mask = active;
                int roomFlags=(room.friendly?1:0)|(room.allowActiveJoin?2:0);
                var packet = ByteBuffer.allocate(124).putInt(ROSTER).putInt(mask | (room.botMask << 4)).putInt(roomFlags).putInt(mode.ordinal());
                packet.putInt(room.lobbyEpoch);
                packet.position(28);
                for (String name:room.names)
                    for (int k=0;k<12;k++) packet.putChar(k<name.length()?name.charAt(k):' ');
                room.frame = packet.array();
                sentBotMask = room.botMask;
            }
            if (browsing) { setup(g); return; }
        } else {
            var frame = ByteBuffer.wrap(room.frame);
            if (frame.remaining() >= 28) {
                int header = frame.getInt();
                if (header == ROSTER && frame.limit()>=124) {
                    int rosterMask=frame.getInt();
                    mask = rosterMask & 15;
                    room.botMask = (rosterMask >>> 4) & 7;
                    int roomFlags=frame.getInt();
                    room.friendly = (roomFlags&1)!=0;
                    room.allowActiveJoin = (roomFlags&2)!=0;
                    int id=frame.getInt();
                    if (id>=0 && id<GameMode.values().length) room.mode=mode=GameMode.values()[id];
                    frame.position(28);
                    room.readNames(frame);
                }
                else if (isBattleStart(room.frame)) {
                    int id=frame.limit()>=CoopBattle.HEADER ? frame.getShort(134)-CoopBattle.VERSION : -1;
                    if (id<0 || id>=GameMode.values().length ||
                            !CoopCompatibility.acceptsSnapshot(frame.getShort(134), GameMode.values()[id])) {
                        close();
                        error="coop.incompatible";
                        return;
                    }
                    room.mode=GameMode.values()[id];
                    start=true;
                }
            }
            drawFitted(g,modeLabel(),actions,wide?192:353,BUTTON_FONT,CYAN,296);
            drawFitted(g,tr(room.friendly?"coop.ffon":"coop.ffoff"),actions,wide?245:401,BODY_FONT,GOLD,300);
            mask |= 1 | (1 << room.slot);
        }
        drawFitted(g, tr("coop.code"), info, 111, SMALL_FONT, MUTED, 296);
        drawFitted(g, room.code, info, 140, VALUE_FONT, GOLD, 296);
        copied -= Gdx.graphics.getDeltaTime();
        if (button(g, tr(copied > 0 ? "coop.copied" : "coop.copy"), info, 170, 246, false)) {
            Gdx.app.getClipboard().setContents(room.code);
            copied = 2;
        }
        drawBadge(g, tr("coop.squad") + "   " + Integer.bitCount(mask) + " / 4", info, 210);
        for (int i = 0; i < 4; i++) {
            boolean active = (mask & (1 << i)) != 0;
            String name = active ? room.names[i] + (i==0?" · "+tr("coop.host"):"") : tr("coop.free");
            boolean self = i == room.slot;
            drawFitted(g, "P" + (i+1) + "   " + name + (self ? "  ·  " + tr("coop.you") : ""),
                    info, 244 + 24*i, BUTTON_FONT, active ? CoopLab.COLORS[i] : MUTED, 300);
        }
        if (host) {
            if (!keyOnly && button(g,tr("coop.people"),wide?actions:278,wide?192:356,wide?296:144,false)) screen("people");
            boolean debugBots=DeveloperAccess.enabled();
            int[] rows=UiLayout.stack(wide?238:391,574,debugBots?5:4,wide?38:28,wide?16:8);
            int row=0;
            if (debugBots && button(g,tr("coop.bots")+"  "+Integer.bitCount(room.botMask),actions,rows[row++],296,false)) {
                int count=Integer.bitCount(room.botMask);
                room.botMask=count>=3?0:room.botMask|(1<<(count+1));
            }
            if (button(g, tr(room.friendly?"coop.ffon":"coop.ffoff"),actions,rows[row++],296,false)) {
                room.friendly=!room.friendly;
                sentBotMask=-1;
            }
            if (button(g, tr(room.allowActiveJoin?"coop.activeJoinOn":"coop.activeJoinOff"),actions,rows[row++],296,false)) {
                room.allowActiveJoin=!room.allowActiveJoin;
                sentBotMask=-1;
            }
            if (button(g, tr(Integer.bitCount(mask)==1?"coop.solo":"coop.launch"), actions,rows[row++],296, true)) start = true;
            if (button(g, tr("coop.leave"), actions,rows[row],296,false)) close();
        } else {
            drawFitted(g, tr("coop.wait"), actions, wide?315:456, BODY_FONT, CYAN, 300);
            if (button(g, tr("coop.leave"), actions, wide?380:528, 296, false)) close();
        }
    }

    private void connect(boolean hosting) {
        if (connecting || room != null) return;
        if ("admin".equals(nick) && !DeveloperAccess.isPreReleaseAdmin()) {
            error = "coop.adminReserved";
            return;
        }
        if (!hosting && !input.matches("[A-HJ-NP-Z2-9]{8}")) {
            error = "coop.invalid";
            return;
        }
        host = hosting;
        connecting = true;
        error = "";
        int ticket = ++request;
        String target = hosting ? "" : input;
        String password=locked?pin:"";
        boolean listed=hosting && !keyOnly;
        directory.show("joining");
        CoopRoom.start(() -> {
            try {
                CoopRoom link = listed ? new CoopRoom(password,directory.owner) : new CoopRoom(target);
                Gdx.app.postRunnable(() -> {
                    if (ticket != request) { disconnect(link); return; }
                    connecting = false;
                    room = link;
                    screen(hosting?"host":"guest");
                    if (hosting) room.names[0] = nick;
                    else room.nickname = nick;
                    if (hosting) room.mode=mode;
                });
            } catch (Exception failure) {
                Gdx.app.postRunnable(() -> {
                    if (ticket != request) return;
                    connecting = false;
                    screen("home");
                    error = "coop.incompatible".equals(failure.getMessage()) ? "coop.incompatible" : "coop.failed";
                    Gdx.app.error("Coop", "Connection failed", failure);
                });
            }
        });
    }

    private void paste() {
        String value = Gdx.app.getClipboard().getContents();
        if (value == null) return;
        input = "";
        for (char c : value.strip().toCharArray()) keyTyped(c);
    }

    @Override public boolean keyTyped(char c) {
        if (connecting || room != null || directory.busy || directory.invite!=null) return false;
        if (page.equals("pin") || page.equals("create") && locked) {
            if (c>='0' && c<='9' && pin.length()<4) pin+=c;
            error=directory.status="";
            return true;
        }
        if (!page.equals("key") || input.length() >= 8) return false;
        if (c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z') {
            input += String.valueOf(c).toUpperCase(Locale.ROOT);
            error = "";
        }
        return true;
    }

    @Override public boolean keyDown(int key) {
        if (directory.invite!=null) {
            if (key==Input.Keys.ESCAPE) directory.send("decline",directory.invite.getString("token"),"");
            return true;
        }
        if (directory.busy) return true;
        if (key == Input.Keys.ESCAPE) {
            if (connecting || room != null && !page.equals("people")) close();
            else back();
        } else if (!connecting && room == null) {
            if (key==Input.Keys.BACKSPACE && !pin.isEmpty()) pin=pin.substring(0,pin.length()-1);
            if (key == Input.Keys.BACKSPACE && !input.isEmpty()) input = input.substring(0, input.length()-1);
            if (key == Input.Keys.V && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
                    || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT))) paste();
            if (key == Input.Keys.ENTER || key==Input.Keys.NUMPAD_ENTER) submit();
        } else if (room != null && host && page.equals("host") && key == Input.Keys.ENTER) start = true;
        return true;
    }

    void close() {
        screen("home");
        request++;
        connecting = start = false;
        mask = 0;
        copied = 0;
        if (room != null) disconnect(room);
        room = null;
    }

    /** Возвращает комнату из завершённого забега без разрыва сетевых соединений. */
    void resumeFromMatch() {
        start = false;
        exit = false;
        connecting = false;
        sentBotMask = -1;
        if (room != null) {
            if (host) room.lobbyEpoch=(room.lobbyEpoch+1)%601;
            room.inMatch = false;
            room.lobbyRequested = false;
            screen(host ? "host" : "guest");
        }
    }

    private static void disconnect(CoopRoom link) {
        try { link.close(); }
        catch (IOException e) { Gdx.app.error("Coop", "Disconnect failed", e); }
    }
}
