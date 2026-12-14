package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.Role;
import com.mrtgames.core.ui.UiTheme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Общий атлас вариантов корпуса. Геометрию создаём один раз, без генерации изображений в кадре. */
public final class EnemySprites {
    private EnemySprites() {}

    // Половины силуэтов от носа к корме. Второй борт строится зеркально.
    private static final int[][] HULLS = {
        {0,-29, 22,14, 12,22, 0,13},
        {0,-29, 8,-9, 25,-15, 20,16, 8,23, 0,15},
        {0,-28, 16,-15, 26,7, 18,21, 0,17},
        {0,-20, 17,-23, 25,-8, 24,12, 12,22, 0,13},
        {0,-25, 10,-12, 25,-18, 19,5, 25,15, 8,22, 0,16},
        {0,-29, 9,-7, 26,-9, 19,17, 7,25, 0,10},
        {0,-27, 15,-20, 24,-9, 20,-1, 27,9, 14,23, 0,18},
        {0,-21, 11,-18, 24,-27, 28,19, 17,25, 12,11, 0,18},
        {0,-30, 8,-4, 26,10, 10,8, 6,27, 0,16},
        {0,-24, 23,-12, 28,6, 18,18, 0,29},
        {0,-19, 17,-27, 12,-6, 28,18, 6,10, 0,24},
        {0,-12, 23,-28, 15,-4, 26,21, 6,13, 0,26}
    };
    private static final int[] PAINT = {0xfb693c,0xffac37,0xf5df86,0x68ddcf,0xda8ffc,0x76b8ff,0x55efa0,0xe8aa6f,0xe5eaff,0x9868ff,0xff71bf,0xf53a55};
    private static final int VARIANTS = 3;
    private static final BufferedImage[][][][][] SPRITES = new BufferedImage[VARIANTS][HULLS.length][3][2][5];

    /** Справочник и бой используют одну геометрию, но разные уровни детализации. */
    public static void drawPreview(Graphics2D g, ShipSpec spec, int x, int y, int size) {
        var sprite = spec.boss() == ShipSpec.Boss.NONE ? image(g, spec, false, size) : BossArt.layer(spec.boss(), 3);
        g.drawImage(sprite, x - size / 2, y - size / 2, size, size, null);
    }

    static BufferedImage image(Graphics2D g, ShipSpec spec, boolean hit, int diameter) {
        var transform = g.getTransform();
        double pixels = diameter * Math.hypot(transform.getScaleX(), transform.getShearY());
        int variant = Math.floorMod(spec.seed(), VARIANTS);
        int type = spec.role().ordinal();
        int rank = spec.rank() - 1;
        var levels = SPRITES[variant][type][rank][hit ? 1 : 0];
        int level = 0;
        while (level < levels.length - 1 && (32 << level) < pixels) level++;
        if (levels[level] == null) levels[level] = rasterize(variant, type, rank, hit, 32 << level);
        return levels[level];
    }

    private static BufferedImage rasterize(int variant, int type, int rank, boolean hit, int size) {
        int[] edge = HULLS[type].clone();
        // Оставляем нос и кабину узнаваемыми. Варьируем размах и стреловидность крыльев.
        for (int i = 2; i < edge.length - 2; i += 2) {
            if (edge[i] < 12) continue;
            if (variant == 1) {
                edge[i] = Math.min(30, edge[i] + 4);
                edge[i + 1] = Math.max(-29, edge[i + 1] - 6);
            } else if (variant == 2) {
                edge[i] = Math.max(11, edge[i] - 4);
                edge[i + 1] = Math.min(28, edge[i + 1] + 6);
            }
        }
        var hull = new java.awt.Polygon();
        for (int i = 0; i < edge.length; i += 2) hull.addPoint(edge[i], edge[i + 1]);
        for (int i = edge.length - 4; i > 0; i -= 2) hull.addPoint(-edge[i], edge[i + 1]);
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(size / 2, size / 2);
        g.scale(size / 64.0, size / 64.0);
        Color metal = hit ? UiTheme.DANGER : new Color(PAINT[type]);
        g.setPaint(new java.awt.GradientPaint(-19,-18,metal,18,20,metal.darker().darker()));
        g.fill(hull);
        g.setColor(metal.brighter());
        g.setStroke(new BasicStroke(2));
        g.draw(hull);
        g.setClip(hull);
        g.setColor(new Color(255, 255, 255, 48));
        g.fillPolygon(new int[]{0,-30,-10,0}, new int[]{-30,20,18,10}, 4);
        g.setColor(new Color(5, 13, 34, 100));
        g.fillPolygon(new int[]{0,30,12,0}, new int[]{-30,22,14,8}, 4);
        g.setColor(new Color(0x182940));
        g.fillOval(-8,-11,16,21);
        g.setColor(variant == 1 ? UiTheme.GOLD : variant == 2 ? UiTheme.CYAN : UiTheme.TEXT);
        g.fillOval(-4,-7,7,9);
        for (int stripe = 0; stripe <= rank; stripe++) {
            int y = 6 + stripe * 4;
            g.drawLine(-14,y,-9,y+2);
            g.drawLine(14,y,9,y+2);
        }
        // Знаки на корпусе различимы даже без ореола редкости.
        g.setColor(metal.brighter());
        switch (Role.values()[type]) {
            case SUPPORT -> {
                g.fillRect(-8,-4,16,5);
                g.fillRect(-2,-10,5,17);
            }
            case CARRIER -> {
                for (int y = -12; y <= 12; y += 8) {
                    g.fillRect(-24,y,7,4);
                    g.fillRect(17,y,7,4);
                }
            }
            case GUARDIAN -> g.drawOval(-15,-16,30,30);
            case TANK -> {
                g.fillRoundRect(-22,-5,9,19,4,4);
                g.fillRoundRect(13,-5,9,19,4,4);
            }
            default -> { }
        }
        g.dispose();
        return image;
    }
}
