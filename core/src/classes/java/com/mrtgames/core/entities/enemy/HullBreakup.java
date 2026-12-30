package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.spawning.ShipSpec;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/** Осколки исходного корпуса. Не участвуют в столкновениях и не дают дополнительных наград. */
public final class HullBreakup extends Explosion {
    private final ShipSpec spec;
    private final int mask, radius, duration;
    private final double heading;
    private final Fragment[] parts;
    private int age;
    private final int source;
    @Override public int sourceId() { return source; }

    // Три ранга и босс, по 256 вариантов поворота. Кэш заполняется по мере игры.
    // Общая геометрия не держит ссылки на врагов, текстуры или состояние конкретного взрыва.
    private static final Fragment[][][] SHAPES = new Fragment[4][256][];
    private record Fragment(double[] sector, double x, double y, double spin, double speed) {}

    HullBreakup(Enemy enemy, double heading) {
        this(enemy.getX(),enemy.getY(),enemy.getR(),heading,enemy.spec(),
                enemy.boss()==null?0:BossArt.moduleMask(enemy.boss()),System.identityHashCode(enemy));
    }

    private HullBreakup(double x,double y,int size,double heading,ShipSpec model,int mask,int source) {
        super(x,y,size,size+30);
        this.source=source;
        spec=model;
        radius=size;
        this.heading=heading;
        this.mask=mask;
        duration=spec.boss()==ShipSpec.Boss.NONE?32:53;
        int variant = spec.boss() == ShipSpec.Boss.NONE ? spec.rank() - 1 : 3;
        int rotation = (int) (spec.seed() & 255);
        parts = shape(variant, rotation);
    }

    // Полный рецепт нужен даже клиенту, который пропустил последний кадр живого врага.
    public static final int VIEW_BYTES=24;

    public void writeView(java.io.DataOutput out) throws java.io.IOException {
        out.writeLong(spec.seed());
        out.writeDouble(heading);
        out.writeByte(spec.role().ordinal());
        out.writeByte(spec.rank());
        out.writeByte(spec.boss().ordinal());
        out.writeByte(spec.rivalLevel());
        int bits=0;
        for (var mod:spec.mods()) bits|=1<<mod.ordinal();
        out.writeByte(bits);
        out.writeShort(mask);
        out.writeByte(radius);
    }

    public static HullBreakup readView(java.nio.ByteBuffer in,double x,double y,int id) {
        long seed=in.getLong();
        double angle=in.getDouble();
        int role=in.get()&255, rank=in.get()&255, boss=in.get()&255, level=in.get()&255;
        int bits=in.get()&255, mask=in.getShort()&65535, size=in.get()&255;
        var mods=java.util.EnumSet.noneOf(ShipSpec.Mod.class);
        for (var mod:ShipSpec.Mod.values()) if ((bits&(1<<mod.ordinal()))!=0) mods.add(mod);
        if (role>=ShipSpec.Role.values().length || boss>=ShipSpec.Boss.values().length ||
                rank<1 || rank>3 || mods.size()>=ShipSpec.Rarity.values().length || !Double.isFinite(angle)) return null;
        var model=new ShipSpec(ShipSpec.Role.values()[role],rank,ShipSpec.Rarity.values()[mods.size()],mods,
                ShipSpec.Boss.values()[boss],level,seed);
        return new HullBreakup(x,y,size,angle,model,mask,id);
    }

    private static synchronized Fragment[] shape(int variant, int rotation) {
        Fragment[] cached = SHAPES[variant][rotation];
        if (cached != null) return cached;
        var fragments = new Fragment[variant == 3 ? 10 : 5 + variant];
        double step = 2 * Math.PI / fragments.length;
        double start = rotation * .023;
        for (int i = 0; i < fragments.length; i++) {
            double a = start + i * step, mid = a + step/2;
            fragments[i] = new Fragment(sector(a, a + step), Math.cos(mid), Math.sin(mid),
                    (i % 2 == 0 ? 1 : -1) * (2.5 + i*.27), 1 + .26*Math.sin(mid*3 + i));
        }
        SHAPES[variant][rotation] = fragments;
        return fragments;
    }

    /** Пересекаем границы сектора с квадратом текстуры, сохраняя углы между лучами. */
    private static double[] sector(double a, double b) {
        double corner = Math.PI/4 + (Math.floor((a-Math.PI/4)/(Math.PI/2))+1)*Math.PI/2;
        double[] points = new double[corner < b ? 6 : 4];
        for (int i=0; i<points.length/2; i++) {
            double angle = i == 0 ? a : i == 1 && points.length == 6 ? corner : b;
            double u=Math.cos(angle), v=Math.sin(angle), norm=Math.max(Math.abs(u),Math.abs(v));
            points[2*i]=u/norm;
            points[2*i+1]=v/norm;
        }
        return points;
    }

    @Override public boolean submit(ShipAtlas atlas, Graphics2D g) {
        var image = spec.boss() == ShipSpec.Boss.NONE
                ? EnemySprites.image(g, spec, false, 2 * radius) : BossArt.layer(spec.boss(), mask);
        var wreck = HullDamage.sprite(image,4);
        double t=(double)age/duration, distance=(radius+34)*t*(2-t);
        double c=Math.cos(heading), s=Math.sin(heading);
        // Равномерно выбираем видимые сектора, не меняя срок жизни и траектории обломков.
        int stride=atlas.detail().fragmentStride;
        int visible=(parts.length+stride-1)/stride;
        for (int i=0; i<visible; i++) {
            var part=parts[i*parts.length/visible];
            double angle=part.spin*t, pivot=.4*radius;
            double along=distance*part.speed+pivot*(1-Math.cos(angle)), across=-pivot*Math.sin(angle);
            double dx=part.x*along-part.y*across, dy=part.y*along+part.x*across;
            if (!atlas.fragment(wreck,x+c*dx-s*dy,y+s*dx+c*dy,radius,Math.toDegrees(heading+angle),
                    (float)(1-t*t),part.sector)) return false;
        }
        if (age < 15) super.submit(atlas,g);
        return true;
    }

    @Override public boolean update() {
        super.update();
        return ++age >= duration;
    }

    @Override public void draw(Graphics2D g) {
        var image = spec.boss() == ShipSpec.Boss.NONE
                ? EnemySprites.image(g, spec, false, 2 * radius) : BossArt.layer(spec.boss(), mask);
        var wreck = HullDamage.sprite(image, 4);
        double t = (double) age / duration;
        double distance = (radius + 34) * t * (2 - t);
        var origin = (Graphics2D) g.create();
        origin.translate(x, y);
        origin.rotate(heading);
        origin.setComposite(AlphaComposite.SrcOver.derive((float) (1 - t*t)));
        // Контур нужен только резервному пути Java2D. clip копирует его в область отсечения.
        var cut = new Path2D.Double(Path2D.WIND_NON_ZERO, 4);
        double step = 2 * Math.PI / parts.length;
        double start = (spec.seed() & 255) * .023;
        for (int i = 0; i < parts.length; i++) {
            var part = parts[i];
            double a = start + i * step, b = a + step;
            cut.reset();
            cut.moveTo(0, 0);
            cut.lineTo(2*radius*Math.cos(a), 2*radius*Math.sin(a));
            cut.lineTo(2*radius*Math.cos(b), 2*radius*Math.sin(b));
            cut.closePath();
            var piece = (Graphics2D) origin.create();
            piece.translate(part.x * distance * part.speed, part.y * distance * part.speed);
            piece.rotate(part.spin*t, part.x*radius*.4, part.y*radius*.4);
            piece.clip(cut);
            piece.drawImage(wreck, -radius, -radius, 2*radius, 2*radius, null);
            piece.dispose();
        }
        origin.dispose();
        if (age < 15) super.draw(g);
    }
}
