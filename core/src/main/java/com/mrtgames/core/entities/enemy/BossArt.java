package com.mrtgames.core.entities.enemy;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.rendering.sprites.CombatFx;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.ShipSpec.Boss;
import com.mrtgames.core.rendering.sprites.ShipAssembly;
import static com.mrtgames.core.rendering.sprites.ShipAssembly.Module.*;
import static com.mrtgames.core.rendering.sprites.ShipAssembly.mount;
import com.mrtgames.core.ui.UiTheme;

import java.awt.*;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

import static com.mrtgames.core.entities.enemy.BossEncounter.Move.*;

/** Слои корабля отрисовываются один раз. Борта, индикаторы и предупреждения независимы. */
final class BossArt {
    private static final Color NIGHT = new Color(0x071324);
    private static final Color STEEL = new Color(0x607da1);
    private static final Color[] ACCENTS = {Color.WHITE, new Color(0xff6650), new Color(0xffbf47), new Color(0xb692ff)};
    private static final BufferedImage[][] ATLAS = new BufferedImage[4][4];

    private BossArt() {}

    private static void plate(Graphics2D g, Color base, Color rim, int... points) {
        var p = new Path2D.Double();
        p.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) p.lineTo(points[i], points[i + 1]);
        p.closePath();
        g.setPaint(new GradientPaint(0, -48, base.brighter(), 0, 52, base.darker()));
        g.fill(p);
        g.setColor(rim);
        g.draw(p);
    }

    static BufferedImage layer(Boss type, int mask) {
        int id = type.ordinal();
        if (ATLAS[id][mask] != null) return ATLAS[id][mask];
        return ATLAS[id][mask] = ShipAssembly.bake(512,200,g -> assemble(g,type,mask));
    }

    private static void assemble(Graphics2D g, Boss type, int mask) {
        int id = type.ordinal();
        g.setStroke(new BasicStroke(2));
        Color tint = ACCENTS[id];
        for (int side = -1; side <= 1; side += 2) {
            var h = (Graphics2D) g.create();
            h.scale(side, 1);
            boolean intact = (mask & (side < 0 ? 1 : 2)) != 0;
            if (intact) {
                plate(h, STEEL, NIGHT, 22,-16, 66,-19, 67,22, 26,18);
                switch (type) {
                    case MINI -> plate(h, tint.darker(), tint, 37,-12, 98,-42, 87,6, 57,30, 44,13);
                    case DREADNOUGHT -> plate(h, STEEL, tint, 43,-23, 64,-38, 95,-25, 99,12, 78,37, 51,24);
                    case FLAGSHIP -> {
                        plate(h, tint.darker(), tint, 39,-28, 67,-47, 94,-31, 95,19, 71,46, 57,25);
                        plate(h, STEEL, Color.WHITE, 88,-31, 99,-18, 98,19, 87,29);
                        for (int i = -1; i <= 1; i++) {
                            h.setColor(NIGHT);
                            h.fillRect(80, i * 12 - 4, 13, 8);
                            h.setColor(UiTheme.CYAN);
                            h.fillRect(83, i * 12 - 2, 8, 3);
                        }
                    }
                    default -> throw new IllegalArgumentException();
                }
                plate(h, NIGHT, tint, 50,-8, 67,-24, 86,-10, 86,10, 67,24, 50,8);
                if (side < 0) {
                    h.setColor(UiTheme.CYAN);
                    for (int y = -9; y <= 9; y += 9) h.fillRoundRect(59, y - 2, 19, 5, 3, 3);
                } else {
                    plate(h, tint, Color.WHITE, 68,-14, 79,0, 68,14, 57,0);
                }
            } else {
                plate(h, NIGHT, UiTheme.DANGER, 30,-15, 49,-14, 42,0, 53,11, 31,13);
            }
            switch (type) {
                case MINI -> plate(h, tint.darker(), tint, 0,-51, 39,-55, 47,-6, 0,83);
                case DREADNOUGHT -> plate(h, STEEL, tint, 0,-80, 34,-60, 50,-16, 41,42, 20,68, 0,74);
                case FLAGSHIP -> plate(h, tint.darker(), tint, 0,-84, 23,-64, 49,-20, 38,41, 17,78, 0,58);
                default -> throw new IllegalArgumentException();
            }
            plate(h, NIGHT, STEEL, 0,-60, 26,-30, 32,14, 0,60);
            plate(h, tint, Color.WHITE, 22,-26, 38,-15, 33,12, 20,35, 25,0);
            h.setColor(UiTheme.CYAN);
            h.fillRoundRect(8, -57, 9, 18, 5, 5);
            if (type == Boss.DREADNOUGHT) {
                for (int z = 0; z < 3; z++) plate(h, STEEL, NIGHT, 4,27+z*11, 34-z*5,20+z*11, 28-z*5,32+z*11, 4,37+z*11);
            }
            // Бортовое оборудование исчезает вместе с разрушенным модулем.
            if (intact) {
                mount(h,ENGINE,62,20,14+id*2,17,-12,side<0 ? UiTheme.CYAN : tint);
                if (type != Boss.MINI) mount(h,PLATE,80,-19,16,19,24,tint);
                if (type == Boss.FLAGSHIP) mount(h,JET,86,24,13,16,-32,tint);
            }
            mount(h,ENGINE,13, type == Boss.MINI ? 54 : 62,14+id*3,22,0,tint);
            h.dispose();
        }
        g.setColor(NIGHT);
        g.fillOval(-26,-26,52,52);
        g.setColor(tint);
        g.setStroke(new BasicStroke(4));
        g.drawOval(-23,-23,46,46);
        g.setPaint(new RadialGradientPaint(0, 0, 18, new float[]{0,.45f,1}, new Color[]{Color.WHITE,tint,NIGHT}));
        g.fillOval(-18,-18,36,36);
        ShipAssembly.glass(g,0,0,46,46);

    }

    static int moduleMask(BossEncounter fight) {
        return (fight.engine() > 0 ? 1 : 0) | (fight.reactor() > 0 ? 2 : 0);
    }

    static void draw(Graphics2D source, ShipAtlas ships, Boss type, BossEncounter fight, double x, double y, int r,
                     double hp, boolean hit, boolean shield, int rival) {
        var g = (Graphics2D) source.create();
        g.clipRect(0, 0, GamePanel.fieldWidth(), GamePanel.HEIGHT);
        g.translate(x, y);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        boolean warning = fight.warning();
        if (warning || fight.active()) {
            if (ships==null) signal(g,fight,r);
            else signal(ships.effects().at(x,y,1,0,1),fight,r);
        }
        int stage = HullDamage.stage(hp);
        var hull = HullDamage.sprite(layer(type, moduleMask(fight)), stage);
        if (ships == null || !ships.hull(hull, x, y, r, 0, 1,stage,false)) {
            g.drawImage(hull, -r, -r, r * 2, r * 2, null);
        }
        // Контуры в тех же координатах, что и зоны прицеливания в BossEncounter.
        if (fight.projector()>0) node(g,ships,x,y,r,-1,UiTheme.CYAN,fight.projector());
        if (fight.turret()>0) node(g,ships,x,y,r,1,UiTheme.DANGER,fight.turret());
        if (fight.hangar()>0) node(g,ships,x,y,r,1,UiTheme.GOLD,fight.hangar());
        var weak = fight.weakPoint();
        if (weak != BossEncounter.Part.MISS) {
            int wx = (int)Math.round(weak.x*r), wy = (int)Math.round(weak.y*r);
            int size = Math.max(5, (int)Math.round(weak.radius*r));
            Color mark = fight.criticalFlash() ? Color.WHITE : UiTheme.GOLD;
            if (ships != null) {
                var target = ships.effects().at(x+wx,y+wy,1,0,1);
                target.ring(size+1, 4, NIGHT, .95);
                target.ring(size, 2, mark, 1);
                target.dot(0,0,4,mark,1);
            } else {
                g.setColor(NIGHT);
                g.setStroke(new BasicStroke(4));
                g.drawOval(wx-size,wy-size,size*2,size*2);
                g.setColor(mark);
                g.setStroke(new BasicStroke(2));
                g.drawOval(wx-size,wy-size,size*2,size*2);
                g.fillOval(wx-2,wy-2,4,4);
            }
        }
        if (ships != null) {
            var fx=ships.effects();
            if (stage>=3) HullDamage.plume(fx.at(x,y,r/50.0,0,1),stage,type.ordinal());
            fx.at(x,y,1,0,1);
            for (var part : BossEncounter.MODULES) {
                int ticks=fight.burst(part);
                if (ticks==0) continue;
                for (int i=0; i<11; i++) {
                    double a=i*2*Math.PI/11;
                    fx.line(part.x*r+Math.cos(a)*(29-ticks),part.y*r+Math.sin(a)*(29-ticks),6,1,
                            Math.toDegrees(a),UiTheme.GOLD,ticks*11/255.0);
                }
            }
            if (hit) fx.dot(0,0,r*.5,Color.WHITE,.67);
        } else {
            HullDamage.drawPlume(g, stage, r, type.ordinal());
            for (var part : BossEncounter.MODULES) {
                burst(g, fight.burst(part), part.x * r, part.y * r);
            }
            if (hit) {
                g.setColor(new Color(255,255,255,170));
                g.fillOval(-r/4, -r/4, r/2, r/2);
            }
            if (shield) {
                g.setColor(UiTheme.CYAN);
                g.drawOval(-r, -r, 2*r, 2*r);
            }
        }
        g.dispose();
    }

    static void labels(UiCanvas g, Boss type, BossEncounter fight, double x,double y,int r,double hp,int rival) {
        g.translate(x,y);
        var oldFont = g.getFont();
        var oldColor = g.getColor();
        if (fight.engine() > 0) meter(g, -r, r/2, r/2, fight.engine(), UiTheme.CYAN);
        if (fight.reactor() > 0) meter(g, r/2, r/2, r/2, fight.reactor(), ACCENTS[type.ordinal()]);
        int bar = y < r + 26 ? r + 3 : -r - 5;
        meter(g, -r, bar, 2*r, hp, fight.enraged() ? UiTheme.DANGER : UiTheme.GOLD);
        g.setColor(NIGHT);
        for (var phase : fight.phases()) {
            if (phase.startPercent() < 100) g.fillRect(-r + 2*r*phase.startPercent()/100, bar, 2, 4);
        }
        String label = (rival > 0 ? tr("bossart.rival") + " " : "") + (fight.phase()+1) + "/" + fight.phases().size()
                + "  " + (fight.exposed() ? tr("bossart.open") : fight.enabled() ? Lang.name(fight.move()) : tr("bossart.offline"));
        if (fight.comboStep() != 0) label += " · " + tr("bossart.combo") + " " + fight.comboStep() + "/2";
        if (fight.enraged()) label = tr("bossart.rage") + " · " + label;
        var part = fight.recentHit();
        if (part != null) {
            int percent = (int) Math.ceil(fight.integrity(part) * 100);
            label += (fight.criticalFlash() ? " · " + tr("bossart.crit") + " " : " · ") + tr("bossart." + part.name()) + " " + (percent == 0 ? tr("bossart.offline") : percent + "%");
        }
        int baseline = bar < 0 ? bar-5 : bar+18;
        g.setFont(UiTheme.LABEL_FONT);
        int width = g.getFontMetrics(UiTheme.face(UiTheme.LABEL_FONT,label)).stringWidth(label) + 12;
        width = Math.min(width, GamePanel.fieldWidth() - 6);
        int margin = (width + 1) / 2 + 2;
        int cx = (int) Math.max(margin-x, Math.min(GamePanel.fieldWidth()-margin-x, 0));
        g.setColor(NIGHT);
        g.fillRoundRect(cx-width/2, baseline-13, width, 17, 8, 8);
        UiTheme.drawFitted(g, label, cx, baseline, UiTheme.LABEL_FONT, fight.warning() ? UiTheme.DANGER : UiTheme.TEXT, width - 12);
        g.setFont(oldFont);
        g.setColor(oldColor);
        g.translate(-x,-y);
    }

    private static void burst(Graphics2D g, int ticks, double center, double cy) {
        if (ticks == 0) return;
        int radius = 26 - ticks;
        g.setColor(new Color(255, 190, 68, ticks * 11));
        for (int i = 0; i < 11; i++) {
            double angle = i * Math.PI * 2 / 11;
            double dx = Math.cos(angle), dy = Math.sin(angle);
            g.drawLine((int)(center + dx * radius), (int)(cy + dy * radius),
                    (int)(center + dx * (radius + 6)), (int)(cy + dy * (radius + 6)));
        }
    }

    private static void node(Graphics2D g, ShipAtlas ships, double x, double y, int r, int side, Color color, double hp) {
        double dy=side*.55*r;
        int radius=Math.max(2,(int)(.16*r));
        if (ships!=null) {
            var fx=ships.effects().at(x,y+dy,1,0,1);
            fx.dot(0,0,radius*2,NIGHT,1);
            fx.arc(radius,-Math.PI/2,Math.PI*2*hp,2,color);
        } else {
            g.setColor(NIGHT);
            g.fillOval(-radius,(int)dy-radius,2*radius,2*radius);
            g.setColor(color);
            g.drawArc(-radius,(int)dy-radius,2*radius,2*radius,90,(int)(-360*hp));
        }
    }

    private static void meter(UiCanvas g, int x, int y, int width, double ratio, Color color) {
        g.setColor(NIGHT);
        g.fillRoundRect(x-1, y-1, width+2, 6, 4, 4);
        g.setColor(color);
        g.fillRoundRect(x, y, (int) Math.ceil(width * Math.max(0, ratio)), 4, 3, 3);
    }

    private static void signal(CombatFx fx, BossEncounter fight, int r) {
        var move=fight.move();
        int range=move==NOVA ? BossEncounter.NOVA_RADIUS : move==GRAVITY ? BossEncounter.GRAVITY_RADIUS : r+6;
        var tint = warningColor(fight);
        fx.dot(0,0,2*range,tint,(fight.warning() ? 32 : 62)/255.0);
        fx.ring(range,1.5,tint,1);
        if (!fight.warning()) return;
        fx.arc(range,-Math.PI/2,Math.PI*2*fight.clock()/BossEncounter.WARNING,3,tint);
        if (move==RUSH || move==OVERDRIVE) {
            double angle=fight.angle();
            for (int d=3; d<175; d+=11) fx.line(d*Math.cos(angle),d*Math.sin(angle),5,2,Math.toDegrees(angle),tint,1);
        }
    }

    private static Color warningColor(BossEncounter fight) {
        if (fight.comboStep() == 2) return UiTheme.GOLD;
        if (fight.enraged()) return UiTheme.DANGER;
        return fight.move() == GRAVITY || fight.move() == BARRIER ? UiTheme.CYAN : UiTheme.DANGER;
    }

    private static void signal(Graphics2D g, BossEncounter fight, int r) {
        var move = fight.move();
        int range = move == NOVA ? BossEncounter.NOVA_RADIUS : move == GRAVITY ? BossEncounter.GRAVITY_RADIUS : r+6;
        var color = warningColor(fight);
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), fight.warning() ? 32 : 62));
        g.fillOval(-range,-range,range*2,range*2);
        g.setColor(color);
        g.setStroke(new BasicStroke(1.5f));
        g.drawOval(-range,-range,range*2,range*2);
        if (!fight.warning()) return;
        g.setStroke(new BasicStroke(3));
        g.drawArc(-range,-range,range*2,range*2,90,-360 * fight.clock() / BossEncounter.WARNING);
        if (move == RUSH || move == OVERDRIVE) {
            g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{5,6}, 0));
            g.drawLine(0,0,(int)(175*Math.cos(fight.angle())),(int)(175*Math.sin(fight.angle())));
        }
    }
}
