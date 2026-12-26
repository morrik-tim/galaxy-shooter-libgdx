package com.mrtgames.core.screens.report;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.PlayerDesign;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.SetName;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.player.progression.MissileSpec;
import com.mrtgames.core.entities.player.progression.RunStats;
import com.mrtgames.core.ui.UiTheme;

import java.awt.Color;
import java.util.Locale;

import static com.mrtgames.core.entities.player.progression.Loadout.Slot.*;
import static com.mrtgames.core.ui.UiTheme.*;

/** Интерактивная схема текущей сборки. Выбор зоны только меняет подпись под кораблём. */
final class BuildView {
    private record Node(Slot slot, int x, int y) {
        boolean hovered() { return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, 108, 40); }
    }

    private static final Node[] NODES = {
            new Node(NOSE, 81, 102), new Node(COCKPIT, 319, 102),
            new Node(LEFT_WING, 81, 149), new Node(RIGHT_WING, 319, 149),
            new Node(LEFT_SIDE, 81, 196), new Node(RIGHT_SIDE, 319, 196),
            new Node(STERN, 81, 243), new Node(HULL, 319, 243)
    };
    private Slot selected;

    void reset(Loadout gear) {
        selected = NOSE;
        for (var n : NODES) {
            if (gear.at(n.slot).broken()) { selected = n.slot; break; }
            if (gear.at(n.slot).worn()) selected = n.slot;
        }
    }

    void select() {
        for (var node : NODES) if (node.hovered()) selected = node.slot;
    }

    private static void label(UiCanvas g, int x, int y, Color color, String text) {
        drawCenteredText(g, text, x, y, LABEL_FONT, color);
    }

    void draw(UiCanvas g, Player player) {
        var gear = player.progress().loadout();
        drawPanel(g, 200, 300, 372, 560);
        drawTitle(g, "SHIP MAP", 200, 64, CYAN);
        var design = PlayerDesign.preview(player, gear);
        g.preview(design, 200, 175, 118, brush -> {
            brush.translate(59, 59);
            brush.scale(3.6, 3.6);
            PlayerArt.drawPreview(brush, design);
        });
        for (var n : NODES) {
            var module = gear.at(n.slot);
            boolean focus = selected == n.slot;
            Color accent = module.broken() ? DANGER : module.worn() ? GOLD : focus || n.hovered() ? CYAN : MUTED;
            int edge = n.x < 200 ? n.x + 54 : n.x - 54;
            g.setColor(accent);
            var point = design.mount(n.slot);
            int endX = 200 + (int)Math.round(point.x()*3.6);
            int endY = 175 + (int)Math.round(point.y()*3.6);
            g.drawLine(edge, n.y, endX, endY);
            if (module.integrity() == 2) g.fillRect(endX - 2, endY - 2, 4, 4);
            g.drawRoundRect(n.x - 54, n.y - 20, 108, 40, 10, 10);
            label(g, n.x, n.y - 3, focus ? CYAN : TEXT, n.slot.name().replace('_', ' '));
            String state = module.broken() ? "OFFLINE" : gear.installed(n.slot) ? "R" + module.rank() + "  HP " + module.integrity() + "/2" : "STOCK";
            label(g, n.x, n.y + 13, accent, state);
        }
        var module = gear.at(selected);
        var set = module.part().set;
        label(g, 200, 287, module.broken() ? DANGER : GOLD, module.label() + module.status() + "   /   " + module.part().rarity);
        label(g, 200, 307, TEXT, module.broken() ? "OFFLINE   /   REPAIR TO RESTORE " + set :
                set == SetName.NONE ? "STANDARD PART   /   NO SET" : set + "   /   " + gear.count(set) + " ONLINE   /   "
                        + Loadout.effect(set, gear.tier(set)));
        var fault = player.fault();
        label(g, 200, 329, fault == null ? MUTED : DANGER, fault != null ?
                fault.label + "   /   " + (int)Math.ceil(player.faultTicks() / (double) GamePanel.UPDATE_RATE) + "S" :
                gear.needsRepair() ? "DAMAGED PARTS   /   REPAIR REQUIRED" : "ALL MODULES ONLINE");
        g.setColor(MUTED);
        g.drawLine(41, 343, 359, 343);
        if (selected == LEFT_SIDE || selected == RIGHT_SIDE) {
            var spec = MissileSpec.forShip(player.progress(), selected);
            var active = player.progress().active();
            String title = spec.level() == 0 ? "STANDARD   /   SPECIALIZE AT MK III"
                    : spec.head() + "   /   MISSILE LV " + spec.level();
            label(g, 200, 367, CYAN, title);
            label(g, 200, 393, TEXT, String.format(Locale.ROOT, "SPEED %.0f U/S   /   TURN %.0f DEG/S",
                    spec.speed() * GamePanel.UPDATE_RATE, Math.toDegrees(spec.turn()) * GamePanel.UPDATE_RATE));
            label(g, 200, 419, TEXT, "DIRECT " + player.damagePercent() * active.missileFactor() + "%   /   " +
                    (spec.head() == MissileSpec.Head.STANDARD && active.blastPercent()==0 ? "NO BLAST" : "RADIUS " + spec.radius()));
            long xp = player.progress().stats().get(RunStats.Key.MISSILE);
            String next = spec.level() >= 3 ? "MAX" : Long.toString(spec.level() < 2 ? MissileSpec.SECOND : MissileSpec.THIRD);
            label(g, 200, 437, GOLD, "MISSILE XP " + xp + " / " + next);
        } else {
            drawFlight(g, player);
        }
        label(g, 200, 454, player.reservePower() ? DANGER : CYAN, String.format(Locale.ROOT,
                "ENERGY %d%%   /   FULL CHARGE %.1f S", player.energyPercent(), player.rechargeSeconds()));
        String vent = player.ventCooldown() > 0 ? player.ventCooldown() + " S" :
                player.fault() == com.mrtgames.core.entities.player.progression.ShipFault.EMP
                        || player.energyPercent() < 60 || player.progress().breachThroughWave() > 0 ? "WAIT" : "READY";
        label(g, 200, 471, player.overheated() ? DANGER : TEXT, String.format(Locale.ROOT,
                "HEAT %d%%  /  COOL %d%%/S  /  VENT %s", player.heatPercent(), player.coolingRate(), vent));
    }

    private static void drawFlight(UiCanvas g, Player player) {
        var gear = player.progress().active();
        label(g, 112, 367, CYAN, "DAMAGE " + player.damagePercent() + "%   x" + player.volleySize());
        label(g, 285, 367, CYAN, String.format(Locale.ROOT, "%.2f VOLLEYS/S", player.volleysPerSecond()));
        label(g, 112, 393, TEXT, String.format(Locale.ROOT, "LOAD %.1f KG", player.payloadKg()));
        label(g, 285, 393, TEXT, String.format(Locale.ROOT, "THRUST %.1f%%", player.thrustFactor() * 100));
        label(g, 112, 419, TEXT, String.format(Locale.ROOT, "FORWARD %.1f U/S/S", player.forwardAcceleration()));
        label(g, 285, 419, TEXT, String.format(Locale.ROOT, "STRAFE %.1f U/S/S", player.lateralAcceleration()));
        label(g, 200, 437, GOLD, String.format(Locale.ROOT, "CRUISE %.1f U/S    /    MISSILES x%d",
                player.cruiseSpeed(), gear.missileFactor()));
    }

    void drawLinks(UiCanvas g, ShipProgress ship) {
        var gear = ship.loadout();
        drawPanel(g, 200, 300, 372, 560);
        drawTitle(g, "SET BONUSES", 200, 64, CYAN);
        label(g, 90, 92, MUTED, "SET / ONLINE");
        label(g, 202, 92, MUTED, "ACTIVE");
        label(g, 311, 92, MUTED, "NEXT");
        int y = 115;
        for (var set : SetName.values()) {
            int n = gear.count(set);
            if (set == SetName.NONE || n == 0) continue;
            int tier = gear.tier(set);
            label(g, 90, y, TEXT, set + " " + n);
            label(g, 202, y, tier > 0 ? CYAN : MUTED, Loadout.effect(set, tier));
            label(g, 311, y, GOLD, n >= 5 ? "MAX" : (n + 1) + ": " + Loadout.effect(set, tier + 1));
            y += 20;
        }
        if (y == 115) label(g, 200, 158, TEXT, "INSTALL TWO WORKING PARTS OF ONE SET");
        label(g, 200, 283, CYAN, "SYNERGIES   /   PERK RANK II OR HIGHER");
        int row = 0;
        for (var a : Perk.ALL) for (var b : Perk.ALL) {
            if (a.ordinal() >= b.ordinal()) continue;
            int level = ship.synergy(a, b);
            if (level > 0) label(g, 200, 307 + 20 * row++, TEXT, a + " + " + b + "   /   LV " + level);
            for (var c : Perk.ALL) {
                if (c.ordinal() <= b.ordinal()) continue;
                int triple = ship.synergy(a, b, c);
                if (triple > 0) label(g, 200, 307 + 20 * row++, GOLD, a + " + " + b + " + " + c + "   /   LV " + triple);
            }
        }
        if (row == 0) label(g, 200, 337, MUTED, "NO ACTIVE COMBINATIONS");
    }
}
