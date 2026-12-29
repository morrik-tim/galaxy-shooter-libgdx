package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.entities.player.progression.Loadout.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

import static com.mrtgames.core.rendering.sprites.ShipAssembly.Module.*;
import static com.mrtgames.core.rendering.sprites.ShipAssembly.mount;

/** Крепления игрока в локальных координатах 32×32. Порядок слоёв определяет перекрытие деталей. */
final class PlayerModules {
    private PlayerModules() {}

    /** Превью и боевой спрайт собираются из одних и тех же деталей. */
    static void draw(Graphics2D g, PlayerDesign model, BufferedImage sprite, boolean hit) {
        assemble(g,model,sprite,hit);
        if (model.loadout().needsRepair()) ModuleDamage.paint(g,model);
    }

    private static void assemble(Graphics2D g, PlayerDesign model, BufferedImage sprite, boolean hit) {
        var hull = model.hull();
        Color accent = hit ? UiTheme.DANGER : hull == null ? UiTheme.CYAN : hull.color;
        if (hull != null) wings(g,hull,accent);
        weapons(g,model,accent);
        if (sprite != null) g.drawImage(sprite,-11,-Player.SPRITE_HEIGHT/2,23,Player.SPRITE_HEIGHT,null);
        equipment(g,model,accent);
        for (int side : new int[]{-1, 1}) {
            Slot wing = side < 0 ? Slot.LEFT_WING : Slot.RIGHT_WING;
            Slot pod = side < 0 ? Slot.LEFT_SIDE : Slot.RIGHT_SIDE;
            if (model.marks() >= 1 && model.loadout().installed(wing)) mount(g,GUN,9*side,-4,3.3,9,0,tint(model,wing));
            if (model.marks() >= 2 && model.loadout().installed(pod)) mount(g,PLATE,12*side,3,4,9,0,tint(model,pod));
        }
        if (hull == null) {
            com.mrtgames.core.rendering.sprites.ShipAssembly.glass(g,0,-3.3,6.3,7.1);
            return;
        }
        mount(g,CANOPY,0,-3.3,6.3,7.1,0,accent);
        g.setColor(accent);
        for (int i=0; i<model.marks(); i++) g.fillRect(-1,1+i*2,2,1);
        if (hull == Evolution.Hull.GUARDIAN || hull == Evolution.Hull.SINGULARITY) {
            g.setStroke(new java.awt.BasicStroke(.5f));
            g.drawOval(-13,-13,26,26);
        }
    }

    private static Color tint(PlayerDesign model, Slot slot) {
        return switch (model.loadout().at(slot).part().set) {
            case INFERNO -> new Color(0xff7241);
            case PLASMA -> new Color(0xe989ff);
            case RICOCHET -> new Color(0xffaa52);
            case REAPER -> new Color(0x7aff8d);
            case CRYO -> new Color(0x9fe5ff);
            case VELOCITY -> new Color(0x46ffe1);
            case DEMOLITION -> new Color(0xff5264);
            case BASTION -> UiTheme.CYAN;
            case DEADEYE -> UiTheme.GOLD;
            default -> new Color(0xb68aff);
        };
    }

    private static void wings(Graphics2D g, Evolution.Hull hull, Color accent) {
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        for (int side : new int[]{-1, 1}) {
            var wing = (Graphics2D) g.create();
            wing.scale(side, 1);
            // Контур правой консоли зеркально повторяется слева.
            var outline = switch (hull) {
                case INTERCEPTOR -> new int[]{3,5, 9,-12, 10,3, 7,10};
                case DESTROYER -> new int[]{4,5, 8,-8, 10,-8, 10,-3, 13,-3, 12,8, 6,10};
                case FORTRESS -> new int[]{3,1, 6,-6, 10,-5, 13,1, 12,8, 5,10};
                case PHANTOM -> new int[]{4,3, 12,-8, 9,1, 13,10, 6,7};
                case VANGUARD -> new int[]{3,0, 11,-7, 10,0, 13,5, 8,10};
                case TITAN -> new int[]{4,2, 9,-2, 14,-2, 14,8, 11,11, 5,10};
                case REAPER -> new int[]{4,3, 11,-2, 13,-9, 14,2, 10,9, 5,9};
                case OVERDRIVE -> new int[]{4,3, 9,-3, 12,1, 12,10, 6,10};
                case GUARDIAN -> new int[]{3,1, 8,-5, 12,0, 13,6, 7,10};
                case SINGULARITY -> new int[]{4,2, 11,-4, 13,4, 9,10, 5,6};
            };
            var path = new Path2D.Double();
            path.moveTo(outline[0], outline[1]);
            for (int i = 2; i < outline.length; i += 2) path.lineTo(outline[i], outline[i + 1]);
            path.closePath();
            wing.setPaint(new java.awt.GradientPaint(6, -3, new Color(0xffc334), 11, 9, new Color(0xac3106)));
            wing.fill(path);
            wing.setColor(accent);
            wing.setStroke(new java.awt.BasicStroke(.65f));
            wing.draw(path);
            var clip = wing.getClip();
            wing.clip(path);
            wing.setColor(new Color(0x142b46));
            wing.fillPolygon(new int[]{7, 10, 13, 9}, new int[]{7, -5, 7, 10}, 4);
            wing.setColor(accent);
            wing.drawLine(9, 6, 10, -1);
            wing.setClip(clip);
            if (hull == Evolution.Hull.OVERDRIVE || hull == Evolution.Hull.TITAN) {
                mount(wing,ENGINE,9.5,9.2,4.4,hull == Evolution.Hull.OVERDRIVE ? 7 : 4,0,accent);
            }
            wing.dispose();
        }
    }

    private static void weapons(Graphics2D g, PlayerDesign model, Color accent) {
        // Пилоны и стволы за корпусом. Шаг совпадает с точками появления снарядов.
        boolean heavy = model.loadout().at(Slot.NOSE).part() == Part.CANNON;
        for (int i=0; i<model.barrels(); i++) {
            double x=(i-(model.barrels()-1)*.5)*Player.BARREL_SPACING;
            double length=5+model.power()*.18;
            double nose=-11.4-Math.min(2,model.power()*.18)+.36*Math.abs(x);
            if (heavy) {
                nose = Math.max(-15, nose - 2.4);
                length += 2.4;
            }
            if (Math.abs(x)>=2) {
                double inward = Math.copySign(2.4,x);
                double edge = Math.copySign(1.1,x);
                var strut = new Path2D.Double();
                strut.moveTo(x-edge,nose+3);
                strut.lineTo(x+edge,nose+3);
                strut.lineTo(x+edge,6);
                strut.lineTo(x-inward*2,6);
                strut.lineTo(x-inward,-1);
                strut.closePath();
                g.setPaint(new java.awt.GradientPaint((float)x,-6,accent.darker(),(float)x,4,new Color(0x12223b)));
                g.fill(strut);
                mount(g,PLATE,x-inward*.35,-1.3,3.8,8.5,Math.copySign(14,x),accent);
            }
            mount(g,GUN,x,nose+length/2,(heavy ? 3.2 : 2.1)+model.power()*.10,length,0,accent);
        }
    }

    private static void equipment(Graphics2D g, PlayerDesign model, Color accent) {
        for (int side : new int[]{-1,1}) {
            if (model.structure()>0) {
                mount(g,PLATE,side*4.3,3,2.7+.23*model.structure(),5+.55*model.structure(),
                        -side*16,accent);
            }
            if (model.agility()>0) {
                mount(g,JET,side*8.6,2.7,2.5+.38*model.agility(),3.4,-side*61,accent);
                if (model.agility()>=3) mount(g,JET,side*4,-7.2,2.3,3,side*151,accent);
            }
            // Пластины располагаются попарно на крыльях, исчезая по мере расхода брони.
            for (int i=0; i<model.plates(); i++) {
                int row=i/4, column=i%4;
                mount(g,PLATE,side*(3.25+column*2.15-row*.6),7.4-row*2.5,
                        2.45,2.4+.22*model.armorLevel(),side*9,accent);
            }
            if (model.armorLevel()>0) mount(g,PLATE,side*6.4,8.95,6.6,1+.32*model.armorLevel(),0,accent);
        }
        if (model.loadout().at(Slot.STERN).part() == Part.TURBINE) {
            for (int side : new int[]{-1, 1}) mount(g,ENGINE,side*3.4,10.8,3.8,6,0,accent);
        }
        mount(g,ENGINE,0,9.3,4.6+.7*model.thrust(),3.4+.35*model.thrust(),0,accent);
    }
}
