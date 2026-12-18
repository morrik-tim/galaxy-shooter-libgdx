package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.spawning.ShipSpec;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/** Осколки исходного корпуса. Не участвуют в столкновениях и не дают дополнительных наград. */
final class HullBreakup extends Explosion {
    private final ShipSpec spec;
    private final int mask, radius, duration;
    private final double heading;
    private final Fragment[] parts;
    private int age;

    private record Fragment(Path2D cut, double x, double y, double spin, double speed) {}

    HullBreakup(Enemy enemy, double heading) {
        super(enemy.getX(), enemy.getY(), enemy.getR(), enemy.getR() + 30);
        spec = enemy.spec();
        radius = enemy.getR();
        this.heading = heading;
        mask = enemy.boss() == null ? 0 : BossArt.moduleMask(enemy.boss());
        duration = enemy.boss() == null ? 32 : 53;
        parts = new Fragment[enemy.boss() == null ? 4 + spec.rank() : 10];
        double step = 2 * Math.PI / parts.length;
        double start = (spec.seed() & 255) * .023;
        for (int i = 0; i < parts.length; i++) {
            double a = start + i * step, b = a + step, mid = a + step/2;
            var cut = new Path2D.Double();
            cut.moveTo(0, 0);
            cut.lineTo(2*radius*Math.cos(a), 2*radius*Math.sin(a));
            cut.lineTo(2*radius*Math.cos(b), 2*radius*Math.sin(b));
            cut.closePath();
            parts[i] = new Fragment(cut, Math.cos(mid), Math.sin(mid),
                    (i % 2 == 0 ? 1 : -1) * (2.5 + i*.27), 1 + .26*Math.sin(mid*3 + i));
        }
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
        for (var part : parts) {
            var piece = (Graphics2D) origin.create();
            piece.translate(part.x * distance * part.speed, part.y * distance * part.speed);
            piece.rotate(part.spin*t, part.x*radius*.4, part.y*radius*.4);
            piece.clip(part.cut);
            piece.drawImage(wreck, -radius, -radius, 2*radius, 2*radius, null);
            piece.dispose();
        }
        origin.dispose();
        if (age < 15) super.draw(g);
    }
}
