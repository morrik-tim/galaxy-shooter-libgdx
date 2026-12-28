package com.mrtgames.core.main;

import com.badlogic.gdx.*;
import com.badlogic.gdx.backends.lwjgl3.*;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.FitViewport;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;

/** Минимальный экран LAN. У клиента нет собственной симуляции или файлов забега. */
public final class CoopLab extends ApplicationAdapter {
    private static final Color[] COLORS = {Color.CYAN, Color.YELLOW, Color.LIME, Color.VIOLET,
            Color.SCARLET, Color.MAGENTA, Color.WHITE, Color.GREEN, Color.ORANGE};
    private final FitViewport view = new FitViewport(1273, 660);
    private final Vector2 cursor = new Vector2();
    private final LanRoom room;
    private final boolean host;
    private CoopBattle battle;
    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private BitmapFont font;
    private float elapsed;
    private boolean started;

    CoopLab(LanRoom room, boolean host) { this.room = room; this.host = host; }

    private boolean waitForRelease;
    void startMatch() {
        started = true;
        waitForRelease = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
    }

    public static void main(String[] args) throws Exception {
        boolean online = args.length == 3 && args[2].equals("online");
        boolean host = args[1].equals("host");
        if (!host && !args[1].equals("join")) throw new IllegalArgumentException("host / join");
        try (var room = online ? new LanRoom(args[0]) : new LanRoom(InetAddress.getByName(args[0]), host)) {
            var cfg = new Lwjgl3ApplicationConfiguration();
            cfg.setTitle(online ? "Galaxy Shooter / " + room.code : "Galaxy Shooter LAN / " + args[0]);
            cfg.setWindowedMode(1060, 550);
            cfg.setForegroundFPS(60);
            cfg.disableAudio(true);
            new Lwjgl3Application(new CoopLab(room, host), cfg);
        }
    }

    public void create() {
        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        font = new BitmapFont();
        if (host) {
            try { battle = new CoopBattle(); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }

    public void resize(int width, int height) { view.update(width, height, true); }

    public void render() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) Gdx.app.exit();
        view.unproject(cursor.set(Gdx.input.getX(), Gdx.input.getY()));
        int keys = 0;
        if (Gdx.input.isKeyPressed(Input.Keys.W)) keys |= 1;
        if (Gdx.input.isKeyPressed(Input.Keys.A)) keys |= 2;
        if (Gdx.input.isKeyPressed(Input.Keys.S)) keys |= 4;
        if (Gdx.input.isKeyPressed(Input.Keys.D)) keys |= 8;
        boolean pressed = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        if (!pressed) waitForRelease = false;
        if ((pressed && !waitForRelease) || Gdx.input.isKeyPressed(Input.Keys.SPACE)) keys |= 16;
        room.controls = new LanRoom.Input(keys, Math.max(0, Math.min(1273, (int)cursor.x)),
                Math.max(0, Math.min(600, 600 - (int)cursor.y)));
        if (host && Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) started = true;
        if (host && started && room.error == null) {
            elapsed += Math.min(.1f, Gdx.graphics.getDeltaTime());
            while (elapsed >= 1f/60) {
                battle.step(room);
                elapsed -= 1f/60;
            }
            try { room.frame = battle.snapshot(); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
        Gdx.gl.glClearColor(.01f, .025f, .065f, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.setProjectionMatrix(view.getCamera().combined);
        shapes.setProjectionMatrix(view.getCamera().combined);
        var data = ByteBuffer.wrap(room.frame);
        String status = host ? "ENTER to start    Pilots: 1" : "Waiting for host";
        if (host) for (int i = 1; i < 4; i++) {
            var peer = room.peers.get(i);
            if (peer != null && peer.seen != 0) status += "  " + (i+1);
        }
        if (room.error != null) status = room.error;
        else if (data.remaining() >= 28 && data.getInt() == 1273) {
            status = "WAVE " + data.getInt() + "     SCORE " + data.getInt();
            for (int i = 0; i < 4; i++) {
                int hp = data.getInt();
                if (hp >= 0) status += "      P" + (i+1) + " HP " + hp;
                if (hp == 0 && i == 0) status = "COMMANDER LOST     ESC";
            }
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            while (data.remaining() >= 6) {
                int kind = data.get() & 255;
                int x = data.getShort(), y = 600-data.getShort(), r = data.get() & 255;
                if (kind >= COLORS.length) continue;
                shapes.setColor(COLORS[kind]);
                if (kind == 7) shapes.rect(x-r,y-r,2*r,2*r);
                else shapes.circle(x,y,r,16);
                if (kind == room.slot) {
                    shapes.setColor(Color.WHITE);
                    shapes.circle(x,y,4,10);
                    float dx = cursor.x-x, dy = cursor.y-y;
                    float length = Math.max(1f, (float)Math.hypot(dx,dy));
                    shapes.rectLine(x,y,x+dx*(r+8)/length,y+dy*(r+8)/length,2);
                }
            }
            shapes.end();
        }
        batch.begin();
        if (room.code != null) {
            font.setColor(Color.GOLD);
            font.draw(batch, "ROOM   " + room.code, 1060, 645);
        }
        font.setColor(COLORS[Math.min(3, room.slot)]);
        font.draw(batch, "P" + (room.slot+1) + "   " + status, 16, 645);
        font.setColor(Color.WHITE);
        font.draw(batch, "Protect P1   /   WASD   /   Mouse + LMB   /   Esc", 16, 622);
        batch.end();
    }

    public void dispose() {
        if (battle != null) battle.close();
        shapes.dispose();
        batch.dispose();
        font.dispose();
    }
}
