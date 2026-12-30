package com.mrtgames.core.rendering.sprites;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/** Сборка статичных частей в одной текстуре. У каждой модели своя система координат с центром в (0,0). */
public final class ShipAssembly {
    private static final Color DARK = new Color(0x09172d);
    private static final Color STEEL = new Color(0x526581);
    private static final Color EDGE = new Color(0xb9dbef);

    private ShipAssembly() {}

    // Копии Graphics2D наследуют список деталей, в том числе при зеркальном отражении крыла.
    private static final RenderingHints.Key PARTS = new RenderingHints.Key(81) {
        @Override public boolean isCompatibleValue(Object value) { return value instanceof java.util.List<?>; }
    };
    record Part(Module type, java.awt.geom.AffineTransform transform) {}
    static final class Skin extends BufferedImage {
        final java.util.List<Part> parts = new java.util.ArrayList<>();
        Skin(int size) { super(size,size,BufferedImage.TYPE_INT_ARGB_PRE); }
    }

    @SuppressWarnings("unchecked")
    private static void tag(Graphics2D g, Module type) {
        var parts = (java.util.List<Part>)g.getRenderingHint(PARTS);
        if (parts != null) parts.add(new Part(type,g.getTransform()));
    }

    /** Кабина базового спрайта и уже нарисованный реактор босса. */
    public static void glass(Graphics2D g, double x, double y, double w, double h) {
        var local = (Graphics2D)g.create();
        local.translate(x,y);
        local.scale(w/100,h/100);
        tag(local,Module.CANOPY);
        local.dispose();
    }

    public static BufferedImage damageLayer(BufferedImage source, int size) {
        if (!(source instanceof Skin skin)) return new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB_PRE);
        var copy = new Skin(size);
        double ratio = (double)size/source.getWidth();
        for (var part : skin.parts) {
            var t = java.awt.geom.AffineTransform.getScaleInstance(ratio,ratio);
            t.concatenate(part.transform);
            copy.parts.add(new Part(part.type,t));
        }
        return copy;
    }

    public static BufferedImage bake(int pixels, int units, Consumer<Graphics2D> build) {
        var image = new Skin(pixels);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(PARTS,image.parts);
            g.translate(pixels/2.0,pixels/2.0);
            g.scale((double)pixels/units,(double)pixels/units);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
            build.accept(g);
        } finally { g.dispose(); }
        return image;
    }

    /** Каждый модуль занимает квадрат от -50 до 50 и может устанавливаться под углом. */
    public enum Module { GUN, ENGINE, JET, PLATE, CANOPY }

    public static void mount(Graphics2D source, Module part, double x, double y, double w, double h,
                             double angle, Color accent) {
        var g = (Graphics2D) source.create();
        try {
            g.translate(x,y);
            g.rotate(Math.toRadians(angle));
            g.scale(w/100,h/100);
            tag(g,part);
            switch (part) {
                case GUN -> {
                    g.setColor(DARK);
                    g.fillRoundRect(-42,-50,84,100,16,12);
                    g.setPaint(new GradientPaint(-32,0,EDGE,32,0,STEEL));
                    g.fillRect(-28,-44,56,70);
                    g.setColor(DARK);
                    g.fillRect(-12,-44,24,52);
                    g.setColor(accent);
                    g.fillRect(-34,-43,68,12);
                    g.fillRoundRect(-32,16,64,23,14,12);
                }
                case ENGINE, JET -> {
                    polygon(g,DARK,-36,-50,36,-50,49,39,34,50,-34,50,-49,39);
                    polygon(g,STEEL,-27,-38,27,-38,35,7,-35,7);
                    g.setColor(EDGE);
                    g.fillRect(-32,-12,64,10);
                    g.setColor(accent);
                    g.fillRoundRect(-34,16,68,24,10,10);
                    if (part==Module.ENGINE) {
                        g.setColor(Color.WHITE);
                        g.fillRect(-22,24,44,8);
                    }
                }
                case PLATE -> {
                    polygon(g,DARK,-49,-20,10,-49,49,-18,39,34,-27,49);
                    polygon(g,new GradientPaint(0,-38,accent.brighter(),0,38,accent.darker()),
                            -38,-15,8,-36,38,-13,29,25,-20,36);
                    polygon(g,EDGE,-37,-16,8,-37,37,-13,8,-23);
                }
                case CANOPY -> {
                    g.setColor(DARK);
                    g.fillOval(-50,-50,100,100);
                    g.setPaint(new RadialGradientPaint(-13,-16,57,new float[]{0,.48f,1},
                            new Color[]{Color.WHITE,accent,DARK}));
                    g.fillOval(-37,-39,74,78);
                    g.setColor(Color.WHITE);
                    g.fillOval(-21,-26,20,16);
                }
            }
        } finally { g.dispose(); }
    }

    private static void polygon(Graphics2D g, Paint paint, int... xy) {
        var path = new Path2D.Float();
        path.moveTo(xy[0],xy[1]);
        for (int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
        path.closePath();
        g.setPaint(paint);
        g.fill(path);
    }
}
