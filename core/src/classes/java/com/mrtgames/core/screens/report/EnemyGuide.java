package com.mrtgames.core.screens.report;

import com.mrtgames.core.ui.Lang;
import static com.mrtgames.core.ui.Lang.tr;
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
        UiTheme.drawTitle(g, tr("field_guide"), 200, 76, UiTheme.CYAN);
        line(g, (regular ? tr("enemy") : tr("boss")) + "    " + (page + 1) + " / " + models.size(), 109);
        g.preview(model,200,210,144,brush -> EnemySprites.drawPreview(brush,model,72,72,144));
        String name = regular ? Lang.name(role) : model.boss() == Boss.MINI ? tr("mini_boss") : Lang.name(model.boss());
        UiTheme.drawCenteredText(g, name, 200, 318, UiTheme.VALUE_FONT, UiTheme.GOLD);
        if (regular) {
            line(g, tr("first_available_wave") + " " + role.unlock, 352);
            line(g, behavior(role), 389);
            var fault = ShipFault.from(role);
            line(g, fault == null ? tr("contact_hull_hit") : tr("contact") + "   " + tr(fault.label), 427);
        } else {
            var boss = model.boss();
            line(g, switch (boss) {
                case MINI -> tr("first_scheduled_encounter_wave_10");
                case DREADNOUGHT -> tr("first_scheduled_encounter_wave_25");
                case FLAGSHIP -> tr("first_scheduled_encounter_wave_100");
                default -> throw new IllegalStateException();
            }, 352);
            line(g, switch (boss) {
                case MINI -> tr("opens_with_a_targeted_rush");
                case DREADNOUGHT -> tr("opens_with_a_short_range_nova");
                case FLAGSHIP -> tr("opens_by_launching_drones");
                default -> throw new IllegalStateException();
            }, 389);
            line(g, tr("target_the_engine_and_reactor_separately"), 427);
        }
        ShipReport.PREV.draw(g, tr("prev"));
        ShipReport.NEXT.draw(g, tr("next"));
    }

    void update() {
        if (ShipReport.PREV.clicked()) page = Math.floorMod(page - 1, models.size());
        if (ShipReport.NEXT.clicked()) page = (page + 1) % models.size();
    }

    private static String behavior(Role role) {
        return switch (role) {
            case SCOUT -> tr("small_fast_hull_with_little_health");
            case FIGHTER -> tr("weaves_across_its_flight_path");
            case HUNTER -> tr("turns_to_follow_your_ship");
            case INTERCEPTOR -> tr("pairs_flank_you_before_the_dash");
            case SPLITTER -> tr("breaks_into_fragments_when_destroyed");
            case TANK -> tr("heavy_hull_leave_room_to_pass");
            case SUPPORT -> tr("follows_wounded_allies_to_repair_them");
            case CARRIER -> tr("launches_drones_during_the_fight");
            case PHANTOM -> tr("periodically_cloaks_while_weaving");
            case GUARDIAN -> tr("screens_snipers_carriers_and_leaders");
            case MIMIC -> tr("changes_course_when_you_move");
            case ENGINEER -> tr("seeks_allies_without_armor");
            case SNIPER -> tr("move_out_of_its_red_targeting_circle");
            case SUPPRESSOR -> tr("leave_the_violet_field_to_restore_fire_rat");
            case BERSERKER -> tr("speeds_up_as_its_hull_takes_damage");
        };
    }

    private static void line(UiCanvas g, String text, int y) {
        UiTheme.drawCenteredText(g, text, 200, y, UiTheme.BODY_FONT, UiTheme.TEXT);
    }
}
