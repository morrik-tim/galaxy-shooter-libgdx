package com.mrtgames.core.screens.report;

import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.enemy.EnemySprites;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.*;
import com.mrtgames.core.ui.UiTheme;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Статичный справочник: просмотр моделей не создаёт врагов и не меняет забег. */
final class EnemyGuide {
    private final List<ShipSpec> models = new ArrayList<>();
    private int page;

    EnemyGuide() {
        for (Role role : Role.values()) {
            models.add(new ShipSpec(role, 1, Rarity.COMMON, Set.of(), Boss.NONE, 0, role.ordinal()));
        }
        for (Boss boss : Boss.values()) {
            if (boss != Boss.NONE) models.add(new ShipSpec(Role.TANK, 3, Rarity.COMMON, Set.of(), boss, 0, 0));
        }
    }

    void reset() { page = 0; }

    void draw(UiCanvas g) {
        var model = models.get(page);
        var role = model.role();
        boolean regular = model.boss() == Boss.NONE;
        UiTheme.drawPanel(g, 200, 300, 360, 554);
        UiTheme.drawTitle(g, "FIELD GUIDE", 200, 76, UiTheme.CYAN);
        line(g, (regular ? "ENEMY" : "BOSS") + "    " + (page + 1) + " / " + models.size(), 109);
        g.preview(model,200,210,144,brush -> EnemySprites.drawPreview(brush,model,72,72,144));
        String name = regular ? role.name() : model.boss() == Boss.MINI ? "MINI-BOSS" : model.boss().name();
        UiTheme.drawCenteredText(g, name, 200, 318, UiTheme.VALUE_FONT, UiTheme.GOLD);
        if (regular) {
            line(g, "FIRST AVAILABLE   /   WAVE " + role.unlock, 352);
            line(g, behavior(role), 389);
            var fault = ShipFault.from(role);
            line(g, fault == null ? "CONTACT   /   HULL HIT" : "CONTACT   /   " + fault.label, 427);
        } else {
            var boss = model.boss();
            line(g, switch (boss) {
                case MINI -> "First scheduled encounter: wave 10";
                case DREADNOUGHT -> "First scheduled encounter: wave 25";
                case FLAGSHIP -> "First scheduled encounter: wave 100";
                default -> throw new IllegalStateException();
            }, 352);
            line(g, switch (boss) {
                case MINI -> "Opens with a targeted rush.";
                case DREADNOUGHT -> "Opens with a short-range nova.";
                case FLAGSHIP -> "Opens by launching drones.";
                default -> throw new IllegalStateException();
            }, 389);
            line(g, "Target the engine and reactor separately.", 427);
        }
        ShipReport.PREV.draw(g, "PREV");
        ShipReport.NEXT.draw(g, "NEXT");
    }

    void update() {
        if (ShipReport.PREV.clicked()) page = Math.floorMod(page - 1, models.size());
        if (ShipReport.NEXT.clicked()) page = (page + 1) % models.size();
    }

    private static String behavior(Role role) {
        return switch (role) {
            case SCOUT -> "Small, fast hull with little health.";
            case FIGHTER -> "Weaves across its flight path.";
            case HUNTER -> "Turns to follow your ship.";
            case INTERCEPTOR -> "Watch for the ring before its dash.";
            case SPLITTER -> "Breaks into fragments when destroyed.";
            case TANK -> "Heavy hull. Leave room to pass.";
            case SUPPORT -> "Repairs nearby damaged allies.";
            case CARRIER -> "Launches drones during the fight.";
            case PHANTOM -> "Periodically cloaks while weaving.";
            case GUARDIAN -> "Protects nearby allies from hits.";
            case MIMIC -> "Changes course when you move.";
            case ENGINEER -> "Restores one ally's armor. Break formation.";
            case SNIPER -> "Move out of its red targeting circle.";
            case SUPPRESSOR -> "Leave the violet field to restore fire rate.";
            case BERSERKER -> "Speeds up as its hull takes damage.";
        };
    }

    private static void line(UiCanvas g, String text, int y) {
        UiTheme.drawCenteredText(g, text, 200, y, UiTheme.BODY_FONT, UiTheme.TEXT);
    }
}
