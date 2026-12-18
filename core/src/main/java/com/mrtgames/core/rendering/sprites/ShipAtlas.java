package com.mrtgames.core.rendering.sprites;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.IdentityHashMap;

/** Динамический атлас боя. Ключ — готовое неизменяемое изображение с учётом повреждений. */
public final class ShipAtlas implements Disposable {
    private static final int SIZE = 2048;
    private static final int GL_BGRA = 0x80E1;
    private final Texture texture = new Texture(SIZE, SIZE, Pixmap.Format.RGBA8888);
    private final java.nio.IntBuffer upload = BufferUtils.newIntBuffer(514 * 514);
    private final IdentityHashMap<BufferedImage, TextureRegion> regions = new IdentityHashMap<>();
    private final ArrayList<Ship> ships = new ArrayList<>();
    private int count, left, top, rowHeight;
    private boolean full;
    private int resets, insertions, fallbacks;

    public int resets() { return resets; }
    public int insertions() { return insertions; }
    public int fallbacks() { return fallbacks; }

    private static final class Ship {
        TextureRegion region;
        float x, y, radius, angle, alpha;
    }

    public ShipAtlas() {
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
    }

    public void beginFrame() {
        count = 0;
        // Не перезаписываем области, пока на них ссылаются команды текущего кадра.
        if (full) {
            resets++;
            regions.clear();
            top = left = rowHeight = 0;
            full = false;
        }
    }

    /** Если места нет, вызывающий код дорисует корпус в слое Java2D. */
    public boolean submit(BufferedImage image, double x, double y, double radius, double angle, float alpha) {
        TextureRegion region = regions.get(image);
        if (region == null) {
            region = insert(image);
            if (region == null) {
                fallbacks++;
                return false;
            }
            insertions++;
            regions.put(image, region);
        }
        if (count == ships.size()) ships.add(new Ship());
        Ship ship = ships.get(count++);
        ship.region = region;
        ship.x = (float)x;
        ship.y = (float)y;
        ship.radius = (float)radius;
        ship.angle = (float)angle;
        ship.alpha = alpha;
        return true;
    }

    private TextureRegion insert(BufferedImage image) {
        int n = image.getWidth();
        if (image.getHeight() != n || n > 512 || image.getType() != BufferedImage.TYPE_INT_ARGB_PRE
                || image.getRaster().getParent() != null) return null;
        int cell = n + 2;
        if (left + cell > SIZE) {
            top += rowHeight;
            left = rowHeight = 0;
        }
        if (top + cell > SIZE) {
            full = true;
            return null;
        }
        // Прозрачная рамка в один пиксель изолирует соседей при линейной фильтрации.
        int[] pixels = ((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        upload.clear();
        for (int i = 0; i < cell; i++) upload.put(0);
        for (int y = 0; y < n; y++) upload.put(0).put(pixels, y * n, n).put(0);
        for (int i = 0; i < cell; i++) upload.put(0);
        upload.flip();
        texture.bind();
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, left, top, cell, cell,
                GL_BGRA, GL20.GL_UNSIGNED_BYTE, upload);
        var region = new TextureRegion(texture, left + 1, top + 1, n, n);
        region.flip(false, true);
        left += cell;
        rowHeight = Math.max(rowHeight, cell);
        return region;
    }

    public void draw(SpriteBatch batch, float offsetX, float offsetY) {
        for (int i = 0; i < count; i++) {
            Ship ship = ships.get(i);
            float a = ship.alpha, r = ship.radius;
            batch.setColor(a, a, a, a);
            batch.draw(ship.region, offsetX + ship.x - r, offsetY + ship.y - r,
                    r, r, 2*r, 2*r, 1, 1, ship.angle);
        }
        batch.setColor(1, 1, 1, 1);
    }

    @Override public void dispose() {
        texture.dispose();
        regions.clear();
        ships.clear();
    }

    public int texturePixels() { return texture.getWidth() * texture.getHeight(); }
}
