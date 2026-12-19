package com.mrtgames.core.rendering.sprites;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/** Маски создаются один раз. В кадре меняются только координаты, размеры и оттенки. */
public final class CombatFx {
    private static final BufferedImage DOT = bake(64, g -> g.fillOval(-30,-30,60,60));
    private static final BufferedImage HALO = bake(64,g->{
        g.setPaint(new RadialGradientPaint(0,0,32,new float[]{0,.35f,1},
                new Color[]{Color.WHITE,new Color(255,255,255,97),new Color(255,255,255,0)}));
        g.fillRect(-32,-32,64,64);
    });
    private static final BufferedImage BOX = bake(16, g -> g.fillRect(-8,-8,16,16));
    private static final BufferedImage FIRE = bake(64, g ->
            g.fillPolygon(new int[]{-26,-28,-18,0,18,28,26}, new int[]{-31,-10,10,31,10,-10,-31},7));
    private static final BufferedImage[] RINGS = new BufferedImage[16];
    private final ShipAtlas atlas;
    private double x,y,scale,degrees,c,s;
    private float alpha;

    public Detail detail() { return atlas.detail(); }

    CombatFx(ShipAtlas atlas) { this.atlas = atlas; }

    public static BufferedImage bake(int size, Consumer<Graphics2D> paint) {
        var image = new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.translate(size/2, size/2);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setColor(Color.WHITE);
            paint.accept(g);
        } finally { g.dispose(); }
        return image;
    }

    /** Локальные координаты поворачиваются вокруг центра корабля вместе с его корпусом. */
    public CombatFx at(double x, double y, double scale, double degrees, float alpha) {
        this.x=x;
        this.y=y;
        this.scale=scale;
        this.degrees=degrees;
        this.alpha=alpha;
        c=scale*Math.cos(Math.toRadians(degrees));
        s=scale*Math.sin(Math.toRadians(degrees));
        return this;
    }

    public void image(BufferedImage image, double dx, double dy, double w, double h, double angle, Color tint, double opacity) {
        atlas.sprite(image,x+c*dx-s*dy,y+s*dx+c*dy,w*scale,h*scale,degrees+angle,tint,
                (float)(alpha*Math.max(0, Math.min(1, opacity))));
    }

    public void glow(double dx,double dy,double diameter,Color tint,double opacity) {
        image(HALO,dx,dy,diameter,diameter,0,tint,opacity);
    }

    public void dot(double dx,double dy,double diameter,Color tint,double opacity) {
        image(DOT,dx,dy,diameter*64/60,diameter*64/60,0,tint,opacity);
    }

    public void line(double dx,double dy,double length,double thickness,double angle,Color tint,double opacity) {
        image(BOX,dx,dy,length,thickness,angle,tint,opacity);
    }

    public void fire(double dx,double dy,double width,double length,Color tint,double opacity) {
        image(FIRE,dx,dy+length/2,width,length,0,tint,opacity);
    }

    public void ring(double radius,double stroke,Color tint,double opacity) {
        int i = Math.max(0,Math.min(RINGS.length-1,(int)Math.round(3*Math.log(50*stroke/radius)/Math.log(2))));
        image(RINGS[i],0,0,radius*2.56,radius*2.56,0,tint,opacity);
    }

    public void arc(double radius,double start,double sweep,double stroke,Color tint) {
        int steps=(int)Math.ceil(Math.abs(sweep)*radius/6);
        for (int i=0; i<steps; i++) {
            double a=start+sweep*(i+.5)/steps;
            line(radius*Math.cos(a),radius*Math.sin(a),radius*Math.abs(sweep)/steps+.6,stroke,
                    Math.toDegrees(a)+90,tint,1);
        }
    }

    // Гарантируем место для частиц даже в кадре переполнения атласа.
    void reserve() {
        for (int i=0; i<RINGS.length; i++) {
            if (RINGS[i]!=null) continue;
            float weight=(float)Math.pow(2,i/3.0);
            RINGS[i]=bake(128,g -> {
                g.setStroke(new BasicStroke(weight));
                g.drawOval(-50,-50,100,100);
            });
        }
        for (var ring : RINGS) atlas.reserve(ring);
        atlas.reserve(HALO);
        atlas.reserve(BOX);
        atlas.reserve(DOT);
        atlas.reserve(FIRE);
    }
}
