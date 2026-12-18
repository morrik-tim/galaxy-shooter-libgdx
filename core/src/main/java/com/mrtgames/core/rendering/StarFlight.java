package com.mrtgames.core.rendering;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;
import java.util.Random;

/** Звёзды расходятся из центра. У каждой своя скорость и свой момент появления. */
public final class StarFlight implements Disposable {
    private static final int[] COLORS = {0xd4efff, 0x66cbff, 0x64ffda, 0xffe6a3, 0xffffff, 0xa2baff};
    public static final int STAR_COUNT = 4200;
    private final Star[] stars = new Star[STAR_COUNT];
    private final Texture light;
    private double seconds;
    private float visible = -1;
    // Четыре вершины на звезду. Повторно используем буфер и уже рассчитанное направление полёта.
    private final float[] vertices = new float[stars.length * 20];

    private record Star(float dx, float dy, double phase, float rate,
                        float start, float size, float brightness, int color) {}

    public StarFlight() {
        Random random = new Random(0x47414c415859L);
        for (int i = 0; i < stars.length; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            float depth = random.nextFloat();
            stars[i] = new Star((float) Math.cos(angle), (float) Math.sin(angle),
                    random.nextDouble(), .045f + depth * depth * .14f,
                    .015f + random.nextFloat() * .28f, .65f + depth * depth * 1.65f,
                    .3f + random.nextFloat() * .7f, COLORS[random.nextInt(COLORS.length)]);
        }

        // Светлое ядро и мягкий ореол помещаются в одну маленькую текстуру.
        Pixmap glow = new Pixmap(64, 64, Pixmap.Format.RGBA8888);
        glow.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                double dx = (x - 31.5) / 32;
                double dy = (y - 31.5) / 32;
                double r2 = dx * dx + dy * dy;
                int value = (int) Math.min(255, 255 * (Math.exp(-23 * r2) + .17 * Math.exp(-5 * r2)));
                glow.drawPixel(x, y, value * 0x01010101);
            }
        }
        light = new Texture(glow);
        light.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        glow.dispose();
    }

    public void draw(SpriteBatch batch, int width, int height, float delta, Detail detail) {
        seconds += Math.min(delta, .05f);
        float radius = (float) Math.hypot(width, height) * .5f;
        float scale = Math.max(.75f, Math.min(width, height) / 1080f);
        int offset = 0;
        // Общие звёзды сохраняют положение. Остальные плавно появляются или исчезают.
        int target = STAR_COUNT * detail.starsPercent / 100;
        float step = STAR_COUNT * Math.min(delta, .05f) * 2;
        visible = visible < 0 ? target : visible + Math.max(-step, Math.min(step, target-visible));
        int count = Math.min(STAR_COUNT, Math.round(visible));
        for (int i=0; i<count; i++) {
            Star star = stars[i];
            double age = star.phase + seconds * star.rate;
            float t = (float) (age - Math.floor(age));
            float distance = radius * (star.start + (1.07f - star.start) * t * t);
            float x = width * .5f + distance * star.dx;
            float y = height * .5f + distance * star.dy;
            if (x < -40 || y < -40 || x > width + 40 || y > height + 40) continue;

            // В начале траектории звезда проявляется, у края ускоряется и вытягивается.
            float fade = Math.min(1, t * 5);
            float alpha = star.brightness * fade * fade * (3 - 2 * fade) * (.44f + .56f * t);
            float diameter = scale * (3.4f + star.size * (1 + 3 * t));
            float length = diameter + scale * 115 * star.rate * t * t;
            float tint = alpha / 255f;
            float color = com.badlogic.gdx.graphics.Color.toFloatBits((star.color >> 16) * tint,
                    ((star.color >> 8) & 255) * tint, (star.color & 255) * tint, alpha);
            float ax = star.dx * length * .5f, ay = star.dy * length * .5f;
            float bx = -star.dy * diameter * .5f, by = star.dx * diameter * .5f;
            offset = vertex(offset, x-ax-bx, y-ay-by, color, 0, 1);
            offset = vertex(offset, x-ax+bx, y-ay+by, color, 0, 0);
            offset = vertex(offset, x+ax+bx, y+ay+by, color, 1, 0);
            offset = vertex(offset, x+ax-bx, y+ay-by, color, 1, 1);
        }
        if (offset > 0) batch.draw(light, vertices, 0, offset);
    }

    private int vertex(int i, float x, float y, float color, float u, float v) {
        vertices[i++] = x;
        vertices[i++] = y;
        vertices[i++] = color;
        vertices[i++] = u;
        vertices[i++] = v;
        return i;
    }

    @Override
    public void dispose() {
        light.dispose();
    }

    public int texturePixels() { return light.getWidth() * light.getHeight(); }
}
