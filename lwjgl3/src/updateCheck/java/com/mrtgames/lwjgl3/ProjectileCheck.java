package com.mrtgames.lwjgl3;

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
            renderer.draw(batch, viewport, shots, 35, 35, 2, 1);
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
        } finally {
            batch.dispose();
            renderer.dispose();
        }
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
