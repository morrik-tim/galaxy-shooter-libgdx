package com.mrtgames.core.verification.graphics;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.rendering.sprites.ProjectileRenderer;
import java.util.ArrayList;
import java.awt.image.BufferedImage;
import com.mrtgames.core.rendering.sprites.ShipAtlas;

/** Проверяем фактические пиксели OpenGL, включая тряску и обе границы HUD. */
final class ProjectileCheck {
    static void run() {
        var camera = new OrthographicCamera();
        camera.setToOrtho(true, 480, 270);
        var viewport = new FitViewport(480, 270, camera);
        viewport.update(1920, 1080, true);
        var renderer = new ProjectileRenderer();
        var batch = new SpriteBatch(2048);
        var ship = new ShipProgress();
        var shots = new ArrayList<Bullet>();
        shots.add(new Bullet(0, 50, 50, ship));
        ship.upgrade(Perk.BOUNCE);
        shots.add(new Bullet(0, 100, 50, ship));
        ship.upgrade(Perk.PIERCE);
        shots.add(new Bullet(0, 150, 50, ship));
        shots.add(new Bullet(0, 200, 50, ship, true));
        shots.add(new Bullet(0, 250, 0, ship, true));
        shots.add(new Bullet(0, 250, 200, ship, true));
        while (shots.size() < 1000) shots.add(new Bullet(90, 300, 90, ship));
        try {
            ScreenUtils.clear(0, 0, 0, 1);
            batch.setProjectionMatrix(camera.combined);
            batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.begin();
            renderer.draw(batch, viewport, shots, 35, 35, 2, 1, null);
            batch.end();
            if (batch.renderCalls != 1) throw new AssertionError("Снаряды требуют больше одного вызова");
            int width = Gdx.graphics.getBackBufferWidth(), height = Gdx.graphics.getBackBufferHeight();
            var pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
            try {
                color(pixels, 53.5, 86, 0xffcd67);
                color(pixels, 103.5, 86, 0xffad55);
                color(pixels, 153.5, 86, 0x62faff);
                color(pixels, 205, 86, 0xff718e);
                color(pixels, 47, 86, 0x5a3b17);
                color(pixels, 57, 86, 0);
                color(pixels, 252, 34, 0);
                color(pixels, 252, 236, 0);
                color(pixels, 252, 36, 0xecf5ff);
            } finally { pixels.dispose(); }
            ScreenUtils.clear(0,0,0,1);
            for (int pilot=0;pilot<4;pilot++) for(int tier=0;tier<4;tier++)
                for(int kind=0;kind<11;kind++)
                    renderer.queue(35+kind*39,10+pilot*48+tier*12,0,7,kind|(tier<<4)|(pilot<<6));
            batch.begin();
            renderer.draw(batch,viewport,java.util.List.of(),35,35,0,0,null);
            batch.end();
            if(batch.renderCalls!=1) throw new AssertionError("Projectile atlas batch split");
            var grid=Pixmap.createFromFrameBuffer(0,0,width,height);
            try {
                var trails=new java.util.HashSet<Integer>();
                for(int p=0;p<4;p++) {
                    int y=height-1-4*(45+p*48);
                    trails.add(grid.getPixel(30*4,y));
                    for(int kind=0;kind<11;kind++) {
                        int x=(35+kind*39)*4;
                        if((grid.getPixel(x,y)>>>8)==0 || (grid.getPixel(x-34,y-144)>>>8)==0)
                            throw new AssertionError("Missing projectile or upgraded trail "+kind);
                    }
                }
                if(trails.size()!=4) throw new AssertionError("Indistinguishable pilot trails");
                com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local("projectile-grid.png"),grid,4,true);
            } finally { grid.dispose(); }
            checkShips(batch, viewport, renderer, width, height);
        } finally {
            batch.dispose();
            renderer.dispose();
        }
    }

    /** Асимметричная метка выявляет переворот текстуры и неверный знак поворота. */
    private static void checkShips(SpriteBatch batch, FitViewport viewport, ProjectileRenderer renderer,
                                   int width, int height) {
        var atlas = new ShipAtlas();
        try {
            var marker = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB_PRE);
            var second = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB_PRE);
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 32; x++) marker.setRGB(x, y, 0xffff4000);
            atlas.beginFrame();
            for (int i = 0; i < 1000; i++) {
                if (!atlas.submit(i < 4 || i % 2 == 0 ? marker : second, i < 4 ? 50 + 50*i : 330,
                        i == 3 ? 0 : 50, 16, i == 1 ? 90 : 0, i == 2 ? .32f : 1f))
                    throw new AssertionError("Атлас не переиспользует области");
            }
            ScreenUtils.clear(0, 0, 0, 1);
            batch.begin();
            renderer.draw(batch, viewport, java.util.List.of(), 35, 35, 2, 1, atlas);
            batch.end();
            if (batch.renderCalls != 1) throw new AssertionError("1000 кораблей требуют больше одного вызова");
            var pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
            try {
                color(pixels, 52, 78, 0xff4000);
                color(pixels, 52, 94, 0);
                color(pixels, 110, 86, 0xff4000);
                color(pixels, 94, 86, 0);
                color(pixels, 152, 78, 0x521400);
                color(pixels, 202, 30, 0);
            } finally { pixels.dispose(); }
            var large = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB_PRE);
            for (int i = 0; i < 12; i++) {
                if (!atlas.submit(new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB_PRE), 0, 0, 1, 0, 1)) break;
            }
            if (atlas.submit(large, 0, 0, 1, 0, 1)) throw new AssertionError("Переполнение атласа");
            atlas.beginFrame();
            if (!atlas.submit(large, 0, 0, 1, 0, 1)) throw new AssertionError("Сброс атласа");
        } finally { atlas.dispose(); }
    }

    private static void color(Pixmap pixels, double x, double y, int rgb) {
        int value = pixels.getPixel((int)(x * pixels.getWidth()/480),
                pixels.getHeight()-1-(int)(y*pixels.getHeight()/270)) >>> 8;
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((value >> shift) & 255) - ((rgb >> shift) & 255)) > 6)
                throw new AssertionError(x + "," + y + " RGB " + Integer.toHexString(value));
        }
    }
}
