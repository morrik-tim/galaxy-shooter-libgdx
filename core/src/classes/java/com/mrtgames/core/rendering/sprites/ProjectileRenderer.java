package com.mrtgames.core.rendering.sprites;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.coop.GamePanel;

import java.util.List;

/** Одна текстура для всех снарядов. Каждый след и головка отправляются в один SpriteBatch. */
public final class ProjectileRenderer implements Disposable {
    private static final int CELL = 64;
    private static final int[] COLORS = {0xffcd67, 0x62faff, 0xffad55, 0xff718e, 0xe7eeff, 0xff532d, 0xe896ff, 0x6daaff, 0xffbe38, 0x36ffbe, 0xbafa38};
    private final Texture atlas;
    private final TextureRegion[] tips = new TextureRegion[COLORS.length];
    private final TextureRegion trail;

    public ProjectileRenderer() {
        var pixels = new Pixmap(CELL * (COLORS.length + 1), CELL, Pixmap.Format.RGBA8888);
        try {
            pixels.setBlending(Pixmap.Blending.None);
            for (int i = 0; i < COLORS.length; i++) {
                // Контур ракеты вдвое шире пули. Внутри него остаётся золотая головка.
                for (int y = 0; y < CELL; y++) {
                    for (int x = 0; x < CELL; x++) {
                        double r = Math.hypot(x - 31.5, y - 31.5);
                        int rgb = r < 6 ? 0xecf5ff : i == 3 && r < 12 ? COLORS[0] : COLORS[i];
                        int alpha = (int) (255 * Math.max(0, Math.min(1, (i == 3 ? 25 : 13) - r)));
                        pixels.drawPixel(i * CELL + x, y, premultiply(rgb, alpha));
                    }
                }
            }
            // Прозрачные поля не дают фильтрации захватить соседнюю ячейку.
            for (int y = 0; y < CELL; y++) {
                int alpha = (int) (90 * Math.max(0, Math.min(1, (14 - Math.abs(y - 31.5)) / 6)));
                for (int x = 4; x < 60; x++) pixels.drawPixel(CELL * COLORS.length + x, y, premultiply(0xffa742, alpha));
            }
            atlas = new Texture(pixels);
        } finally {
            pixels.dispose();
        }
        atlas.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        for (int i = 0; i < tips.length; i++) tips[i] = new TextureRegion(atlas, i * CELL, 0, CELL, CELL);
        trail = new TextureRegion(atlas, CELL * COLORS.length + 5, 0, 54, CELL);
    }

    private static int premultiply(int rgb, int a) {
        return ((rgb >> 16) * a / 255 << 24) | (((rgb >> 8) & 255) * a / 255 << 16)
                | ((rgb & 255) * a / 255 << 8) | a;
    }

    /** Поле трясётся вместе с кораблём, границы HUD остаются неподвижными. */
    public void draw(SpriteBatch batch, Viewport viewport, List<Bullet> shots,
                     int hudTop, int hudBottom, int shakeX, int shakeY, ShipAtlas ships) {
        float scale = viewport.getScreenHeight() / viewport.getWorldHeight();
        int bottom = Math.round(hudBottom * scale);
        int top = viewport.getScreenHeight() - Math.round(hudTop * scale);
        batch.flush();
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        try {
            HdpiUtils.glScissor(viewport.getScreenX(), viewport.getScreenY() + bottom,
                    viewport.getScreenWidth(), top - bottom);
            drawShots(batch, shots, shakeX, hudTop + shakeY);
            if (used!=0) flushRemote(batch,shakeX,hudTop+shakeY);
            if (ships != null) ships.draw(batch, shakeX, hudTop + shakeY);
            batch.flush();
        } finally {
            Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        }
    }

    private void drawShots(SpriteBatch batch, List<Bullet> shots, float offsetX, float offsetY) {
        for (var shot:shots) {
            drawShot(batch,offsetX+(float)shot.getX(),offsetY+(float)shot.getY(),
                    (float)Math.toDegrees(Math.atan2(shot.velocityY(),shot.velocityX())),
                    (float)Math.hypot(shot.velocityX(),shot.velocityY()),skin(shot));
        }
    }

    public static int skin(Bullet shot) {
        return shot.missile ? 3 : switch (shot.round) {
                case AP -> 4;
                case INCENDIARY -> 5;
                case ENERGY -> 6;
                case CRYO -> 7;
                case EXPLOSIVE -> 8;
                case IMPULSE -> 9;
                case CORROSIVE -> 10;
                default -> shot.piercing() ? 1 : shot.canBounce() ? 2 : 0;
            };
    }

    private void drawShot(SpriteBatch batch,float x,float y,float angle,float speed,int kind) {
        float size=(float)GamePanel.shotScale(), half=5*size, trailHalf=1.5f*size;
        float length=size*speed;
        batch.draw(trail,x-length,y-trailHalf,length,trailHalf,length,2*trailHalf,1,1,angle);
        batch.draw(tips[kind],x-half,y-half,2*half,2*half);
    }

    private float[] remote=new float[320];
    private int used;
    public void queue(double x,double y,double angle,double speed,int kind) {
        if (kind>=tips.length || kind<0) return;
        if (used==remote.length) remote=java.util.Arrays.copyOf(remote,2*used);
        remote[used++]=(float)x; remote[used++]=(float)y; remote[used++]=(float)angle;
        remote[used++]=(float)speed; remote[used++]=kind;
    }

    private void flushRemote(SpriteBatch batch,int left,int top) {
        for (int i=0;i<used;i+=5)
            drawShot(batch,remote[i]+left,remote[i+1]+top,remote[i+2],remote[i+3],(int)remote[i+4]);
        used=0;
    }

    @Override public void dispose() { atlas.dispose(); }

    public int texturePixels() { return atlas.getWidth() * atlas.getHeight(); }
}
