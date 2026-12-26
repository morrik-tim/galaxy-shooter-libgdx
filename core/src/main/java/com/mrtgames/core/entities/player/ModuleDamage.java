package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.rendering.sprites.CombatFx;
import com.mrtgames.core.ui.UiTheme;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/** Следы запекаются вместе с корпусом. В бою анимируются только короткие разряды. */
final class ModuleDamage {
    private static final Slot[] SLOTS = Slot.values();
    private static final Color CHAR = new Color(0x160f20);
    private static final Color EMBER = new Color(0xff4421);
    private static final Color EDGE = new Color(0xffda73);
    private static final Color[] SOOT = {CHAR, new Color(24,12,22,203), new Color(20,12,18,0)};
    private static final float[] STOPS = {0, .48f, 1};

    private ModuleDamage() {}

    static void paint(Graphics2D target, PlayerDesign design) {
        for (Slot slot : SLOTS) {
            var module = design.loadout().at(slot);
            if (!module.worn() && !module.broken()) continue;
            var point = design.mount(slot);
            var g = (Graphics2D) target.create();
            try {
                g.translate(point.x(), point.y());
                // Маска силуэта не даёт копоти и трещинам висеть в пустоте.
                g.setComposite(AlphaComposite.SrcAtop);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (point.x() < 0) g.scale(-1,1);
                g.rotate(switch (slot) {
                    case COCKPIT, STERN -> -.6;
                    case LEFT_WING, RIGHT_WING -> -.95;
                    case LEFT_SIDE, RIGHT_SIDE -> .9;
                    default -> .25;
                });
                scar(g,module.broken());
            } finally { g.dispose(); }
        }
    }

    private static void scar(Graphics2D g, boolean broken) {
        float radius = broken ? 3.8f : 2.6f;
        g.setPaint(new RadialGradientPaint(0,0,radius,STOPS,SOOT));
        g.fill(new Ellipse2D.Float(-radius,-radius,2*radius,2*radius));
        var split = new Path2D.Float();
        split.moveTo(-2.2,-1.5);
        split.lineTo(-.45,-.35);
        split.lineTo(-.9,.45);
        split.lineTo(.65,.2);
        split.lineTo(1.95,1.6);
        if (broken) {
            split.moveTo(-.25,.25);
            split.lineTo(.65,-.95);
            split.lineTo(.5,-2.5);
            split.moveTo(-.6,.4);
            split.lineTo(-1.6,2.4);
        }
        g.setStroke(new BasicStroke(broken ? 1.65f : 1.12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(CHAR);
        g.draw(split);
        g.setStroke(new BasicStroke(broken ? .68f : .45f));
        g.setColor(broken ? EMBER : EDGE);
        g.draw(split);
        if (broken) {
            g.setColor(CHAR);
            g.fill(new Ellipse2D.Double(-1.1,-.95,2.1,2));
            g.setColor(EDGE);
            g.fill(new Ellipse2D.Double(.48,-.85,.65,.65));
        }
    }

    static void sparks(CombatFx fx, PlayerDesign design, long nanos) {
        // Разные фазы у отсеков. Время симуляции останавливается вместе с паузой.
        for (Slot slot : SLOTS) {
            if (!design.loadout().at(slot).broken()) continue;
            int age = (int)((nanos / 20_000_000L + slot.ordinal()*13) % 43);
            if (age >= 10) continue;
            var p = design.mount(slot);
            double intensity = 1 - age * .1;
            double direction = p.x() == 0 ? (slot == Slot.NOSE ? -1 : 1) : Math.signum(p.x());
            fx.glow(p.x(),p.y(),6,EMBER,.7*intensity);
            fx.line(p.x()+direction*age*.44,p.y()+age*.52,1.8,.65,
                    direction > 0 ? 50 : 130,UiTheme.GOLD,intensity);
        }
    }
}
