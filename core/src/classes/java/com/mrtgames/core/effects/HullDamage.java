package com.mrtgames.core.effects;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.rendering.sprites.CombatFx;
import com.mrtgames.core.simulation.CombatClock;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;

/** Повреждения вычисляются по оставшейся доле корпуса. Броня и щиты в расчёт не входят. */
public final class HullDamage {
    private static final Color CHAR = new Color(0x291e27);
    private static final Color HOT = new Color(0xff6026);
    private static final Color LIGHT = new Color(0xffec94);
    private static final Color[] SMOKE = new Color[151];
    static {
        for (int i = 0; i < SMOKE.length; i++) SMOKE[i] = new Color(88, 98, 117, i);
    }
    private static final Color GLOW = new Color(255, 93, 24, 108);
    private static final int LIMIT = 96;
    private static final LinkedHashMap<BufferedImage, BufferedImage[]> CACHE = new LinkedHashMap<>(32, .75f, true);

    private HullDamage() {}

    public static int stage(double ratio) {
        return ratio > .75 ? 0 : ratio > .50 ? 1 : ratio > .25 ? 2 : ratio > .10 ? 3 : 4;
    }

    /** Рисуем только по непрозрачным пикселям исходного корпуса, сохраняя маску модулей босса. */
    public static BufferedImage sprite(BufferedImage source, int stage) {
        if (stage == 0 || source == null) return source;
        var levels = CACHE.computeIfAbsent(source, key -> new BufferedImage[4]);
        if (CACHE.size() > LIMIT) CACHE.remove(CACHE.keySet().iterator().next());
        if (levels[stage - 1] != null) return levels[stage - 1];
        int size = Math.min(256, Math.max(source.getWidth(), source.getHeight()));
        var result = com.mrtgames.core.rendering.sprites.ShipAssembly.damageLayer(source,size);
        var g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, 0, 0, size, size, null);
        g.setComposite(AlphaComposite.SrcAtop);
        g.translate(size / 2.0, size / 2.0);
        g.scale(size / 100.0, size / 100.0);
        fracture(g, new int[]{-32,-21,-24,-15}, new int[]{20,14,9,5});
        fracture(g, new int[]{11,17,16,24}, new int[]{-6,-10,-6,-12});
        if (stage >= 2) {
            breach(g, 14, 11, 12);
            fracture(g, new int[]{40,27,21,14,9}, new int[]{24,18,21,11,26});
            fracture(g, new int[]{-24,-15,-19,-10}, new int[]{-25,-18,-13,-6});
        }
        if (stage >= 3) {
            breach(g, -12, 9, 15);
            fracture(g, new int[]{-42,-30,-24,-12,-6}, new int[]{-9,-3,9,9,21});
            g.setColor(HOT);
            g.fillOval(-16, 5, 9, 8);
        }
        if (stage == 4) {
            breach(g, -3, 21, 10);
            g.setColor(HOT);
            g.setStroke(new BasicStroke(3));
            g.drawPolyline(new int[]{-11,-3,1,13}, new int[]{8,4,10,12}, 4);
            g.setColor(LIGHT);
            g.fillOval(9, 7, 8, 7);
        }
        g.dispose();
        return levels[stage - 1] = result;
    }

    private static void fracture(Graphics2D g, int[] x, int[] y) {
        g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(CHAR);
        g.drawPolyline(x, y, x.length);
        g.translate(0, 1.2);
        g.setColor(new Color(255, 226, 178, 215));
        g.setStroke(new BasicStroke(1.3f));
        g.drawPolyline(x, y, x.length);
        g.translate(0, -1.2);
    }

    private static void breach(Graphics2D g, int x, int y, int radius) {
        g.setPaint(new RadialGradientPaint(x, y, radius * 1.6f, new float[]{0,.48f,1},
                new Color[]{Color.BLACK, CHAR, new Color(42,22,22,0)}));
        g.fillOval(x-2*radius, y-2*radius, 4*radius, 4*radius);
        g.setColor(new Color(0x111525));
        g.fillPolygon(new int[]{x-radius,x-3,x+radius,x+5,x-6}, new int[]{y,y-radius,y-3,y+radius,y+5}, 5);
        g.setColor(new Color(0x8293a5));
        for (int i = -4; i <= 4; i += 4) g.fillRect(x-5, y+i, 10, 2);
    }

    /** Дым, искры и огонь живут по часам боя. Рисование не создаёт игровых объектов. */
    public static void plume(CombatFx fx, int stage, long seed) {
        if (stage < 3) return;
        double time=CombatClock.nanos()/1e9+(seed & 255)*.013;
        for (int i=0; i<fx.detail().smoke; i++) {
            double t=(time*1.65+i/(double)fx.detail().smoke)%1;
            fx.dot(-12+6*Math.sin(7*t+time*3)-13*t,9+62*t,8+16*t,SMOKE[150],.59*(1-t));
        }
        for (int i=0; i<fx.detail().sparks; i++) {
            double t=(time*3+i/(double)fx.detail().sparks)%1;
            fx.line(-12+(i-1)*27*t,9+40*t,5,3,90,LIGHT,1);
        }
        if (stage == 4) {
            for (int i=0; i<2; i++) {
                double phase=time+i*.19, length=29+7*Math.sin(phase*29)+4*Math.sin(phase*47);
                double x=-12+25*i+3*Math.sin(phase*17), y=9+2*i;
                if (fx.detail()==Detail.HIGH) fx.dot(x,y+9,32,GLOW,.42);
                fx.fire(x,y-4,19,length,HOT,1);
                fx.fire(x,y-2,9,length*.55,LIGHT,1);
            }
        }
    }

    public static void drawPlume(Graphics2D target, int stage, double radius, long seed) {
        if (stage < 3) return;
        var g = (Graphics2D) target.create();
        g.scale(radius / 50, radius / 50);
        double time = CombatClock.nanos() / 1e9 + (seed & 255) * .013;
        g.translate(-12, 9);
        for (int i = 0; i < 4; i++) {
            double t = (time * 1.65 + i * .25) % 1;
            int r = (int) (4 + 8*t);
            int x = (int) (6*Math.sin(7*t+time*3) - 13*t);
            int y = (int) (62*t);
            int alpha = (int) (150*(1-t));
            g.setColor(SMOKE[alpha]);
            g.fillOval(x-r,y-r,2*r,2*r);
        }
        g.setColor(LIGHT);
        for (int i = 0; i < 3; i++) {
            double t = (time * 3 + i / 3.0) % 1;
            int x = (int) ((i-1)*27*t), y = (int) (40*t);
            g.fillRect(x,y,3,5);
        }
        if (stage == 4) {
            flame(g, time);
            g.translate(25, 2);
            flame(g, time + .19);
        }
        g.dispose();
    }

    private static void flame(Graphics2D g, double time) {
        int length = (int) (29 + 7*Math.sin(time*29) + 4*Math.sin(time*47));
        int drift = (int) (6*Math.sin(time*17));
        g.setColor(GLOW);
        g.fillOval(-14,-10,28,40);
        g.setColor(HOT);
        g.fillPolygon(new int[]{-8,-4,4,9,6,drift+4,drift-1,-9,-5}, new int[]{4,-5,-3,15,12,length,18,24,11}, 9);
        g.setColor(LIGHT);
        g.fillPolygon(new int[]{-4,0,4,drift/2}, new int[]{4,-2,4,length/2}, 4);
    }
}
