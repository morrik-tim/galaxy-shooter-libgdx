package com.mrtgames.core.screens.report;

import com.mrtgames.core.ui.Lang;
import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.ui.UiTheme;

import java.awt.Color;
import java.util.Locale;
import static com.mrtgames.core.entities.player.progression.RunStats.Key.*;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.PlayerDesign;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.*;

/** Одна и та же сводка доступна во время паузы и после поражения. */
public final class ShipReport {
    private static final int CENTER = GamePanel.WIDTH / 2;
    private static final int PAGE_SIZE = 3;
    private GamePanel.STATES source;
    private int page;
    private int refitPage;
    private static final int REFITS_PER_PAGE = 6;
    private enum Page { REFITS, LINKS, BUILD, STATS, MODULES, REPORT, DOSSIER, GUIDE }
    private Page section = Page.REPORT;
    private final EnemyGuide guide = new EnemyGuide();
    private int officer;
    private final BuildView build = new BuildView();
    private Page buildSource;
    private static final MenuButton MAP = new MenuButton(201, 485, 66, 32);
    private static final MenuButton LINKS = new MenuButton(CENTER, 495, 270, 32);

    private void openBuild() {
        buildSource = section;
        build.reset(GamePanel.player.progress().loadout());
        section = Page.BUILD;
    }

    private static boolean hover(int x, int y, int width) {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, 32);
    }

    public void drawOpenButton(UiCanvas g, int y) {
        UiTheme.drawButton(g, tr("ship_report"), CENTER, y, 270, 32, hover(CENTER, y, 270), false);
    }

    public boolean openIfClicked(int y) {
        if (!GamePanel.leftMouse || !hover(CENTER, y, 270)) return false;
        source = GamePanel.states;
        section = Page.REPORT;
        guide.reset();
        officer = 0;
        page = Math.max(0, (GamePanel.player.progress().evolution().history().size() - 1) / PAGE_SIZE);
        GamePanel.states = GamePanel.STATES.REPORT;
        return true;
    }

    public void close() {
        if (section == Page.BUILD) section = buildSource;
        else if (section == Page.LINKS) section = Page.BUILD;
        else if (section == Page.REFITS) section = Page.STATS;
        else if (section != Page.REPORT) section = Page.REPORT;
        else GamePanel.states = source;
    }

    static final MenuButton PREV = new MenuButton(118, 485, 96, 32);
    static final MenuButton NEXT = new MenuButton(282, 485, 96, 32);
    private static final MenuButton BUILD = new MenuButton(126, 504, 140, 26);
    private static final MenuButton REFITS = new MenuButton(274, 504, 140, 26);
    private static final MenuButton MODULES = new MenuButton(277, 485, 78, 32);
    private static final MenuButton STATS = new MenuButton(124, 485, 80, 32);
    private static final MenuButton OLDER = new MenuButton(55, 485, 42, 32);
    private static final MenuButton NEWER = new MenuButton(345, 485, 42, 32);
    private static final MenuButton NOSE = new MenuButton(CENTER, 250, 280, 38);
    private static final MenuButton STERN = new MenuButton(CENTER, 300, 280, 38);
    private static final MenuButton APPLY = new MenuButton(CENTER, 470, 240, 38);
    private Loadout candidate;

    private boolean workshop() {
        return source == GamePanel.STATES.MENU && Boolean.getBoolean("galaxy.experimental");
    }

    private static final Part[] NOSES = {Part.STOCK, Part.CANNON, Part.AP, Part.INCENDIARY, Part.ENERGY, Part.CRYO, Part.EXPLOSIVE, Part.IMPULSE, Part.CORROSIVE};
    private void nextNose() {
        for (int i = 0; i < NOSES.length; i++) {
            if (candidate.at(Slot.NOSE).part() == NOSES[i]) {
                candidate = candidate.with(Slot.NOSE, NOSES[(i + 1) % NOSES.length]);
                return;
            }
        }
    }

    private void toggle(Part part) {
        candidate = candidate.with(part.slot, candidate.at(part.slot).part() == part ? Part.STOCK : part);
    }

    private static final MenuButton RIVALS = new MenuButton(87, 540, 100, 32);
    private static final MenuButton GUIDE = new MenuButton(CENTER, 540, 116, 32);
    private static final MenuButton BACK = new MenuButton(313, 540, 100, 32);
    private static final MenuButton RETURN = new MenuButton(CENTER, 540, 240, 32);

    public void update() {
        if (!GamePanel.leftMouse) return;
        Sfx.CLICK.play();
        switch (section) {
            case STATS -> {
                if (RETURN.clicked()) close();
                else if (BUILD.clicked()) openBuild();
                else if (REFITS.clicked()) {
                    refitPage = 0;
                    section = Page.REFITS;
                }
            }
            case REFITS -> {
                if (RETURN.clicked()) close();
                else if (PREV.clicked() && refitPage > 0) refitPage--;
                else if (NEXT.clicked() && (refitPage + 1) * REFITS_PER_PAGE < GamePanel.player.progress().stats().refits()) refitPage++;
            }
            case BUILD -> {
                if (RETURN.clicked()) close();
                else if (LINKS.clicked()) section = Page.LINKS;
                else build.select();
            }
            case LINKS -> { if (RETURN.clicked()) close(); }
            case MODULES -> {
                if (RETURN.clicked()) close();
                else if (NOSE.clicked()) nextNose();
                else if (STERN.clicked()) toggle(Part.TURBINE);
                else if (APPLY.clicked() && workshop()) {
                    GamePanel.player.progress().equip(candidate);
                    close();
                }
            }
            case GUIDE -> {
                if (RETURN.clicked()) close();
                else guide.update();
            }
            case DOSSIER -> {
                if (RETURN.clicked()) close();
                else if (PREV.clicked() && officer > 0) officer--;
                else if (NEXT.clicked() && officer + 1 < GamePanel.rivalFleet().entries().size()) officer++;
            }
            case REPORT -> {
                if (STATS.clicked()) section = Page.STATS;
                else if (MAP.clicked()) openBuild();
                else if (MODULES.clicked() && workshop()) {
                    candidate = GamePanel.player.progress().loadout();
                    section = Page.MODULES;
                } else if (OLDER.clicked() && page > 0) page--;
                else if (NEWER.clicked() && (page + 1) * PAGE_SIZE < GamePanel.player.progress().evolution().history().size()) page++;
                else if (RIVALS.clicked()) section = Page.DOSSIER;
                else if (GUIDE.clicked()) section = Page.GUIDE;
                else if (BACK.clicked()) close();
            }
        }
    }

    public void draw(UiCanvas g) {
        if (section == Page.REFITS) { drawRefits(g); return; }
        if (section == Page.BUILD || section == Page.LINKS) {
            if (section == Page.BUILD) {
                build.draw(g, GamePanel.player);
                LINKS.draw(g, tr("sets_synergies"));
            } else build.drawLinks(g, GamePanel.player.progress());
            RETURN.draw(g, tr("back"));
            return;
        }
        if (section == Page.STATS) { drawStats(g); return; }
        if (section == Page.MODULES) { drawModules(g); return; }
        if (section == Page.DOSSIER) { drawDossier(g); return; }
        if (section == Page.GUIDE) {
            guide.draw(g);
            RETURN.draw(g, tr("back"));
            return;
        }
        var player = GamePanel.player;
        var ship = player.progress();
        var history = ship.evolution().history();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, tr("ship_report"), CENTER, 71, UiTheme.CYAN);
        line(g, tr("wave") + " " + GamePanel.getWaveNumber() + "    " + tr("lv_alt_alt") + " " + ship.level() + "    " + ship.evolution().label(), 102);
        line(g, tr("kills") + " " + ship.kills() + "    " + tr("bosses_alt") + " " + ship.bosses() + "    " + tr("score") + " " + player.getScore(), 126);
        line(g, tr("hull") + " " + ship.hp() + "/" + ship.maxHp() + "    " + tr("armor") + " " + player.getArmor() + "/" + ship.maxArmor(), 150);
        line(g, tr("damage") + " " + player.damagePercent() + tr("volley") + " " + player.volleySize(), 177);
        line(g, String.format(Locale.ROOT, tr("2f_volleys_s_speed_0f_units_s"), player.volleysPerSecond(), player.cruiseSpeed()), 201);
        line(g, String.format(Locale.ROOT, tr("load_1f_kg_thrust_1f"),
                player.payloadKg(), (player.thrustFactor() - 1) * 100), 222);
        for (var system : ShipProgress.SYSTEMS) {
            int index = system.ordinal();
            UiTheme.drawCenteredText(g, tr(system.label) + "  " + ship.rank(system) + "/" + system.limit,
                    120 + 160 * (index % 2), 246 + 22 * (index / 2), UiTheme.BODY_FONT, UiTheme.CYAN);
        }
        for (var perk : Perk.ALL) {
            int index = perk.ordinal();
            UiTheme.drawCenteredText(g, Lang.name(perk) + "  " + ship.perk(perk) + "/" + Perk.LIMIT + (ship.effectivePerk(perk) > ship.perk(perk) ? " +" + (ship.effectivePerk(perk)-ship.perk(perk)) : ""),
                    120 + 160 * (index % 2), 318 + 22 * (index / 2), UiTheme.BODY_FONT, perk.color);
        }
        if (ship.breachThroughWave() > 0) line(g, tr("hull_leak_through_wave") + " " + ship.breachThroughWave(), 361);
        var ability = ship.evolution().ability();
        if (ability == null) line(g, tr("evolution_history"), 384);
        else UiTheme.drawCenteredText(g, Lang.name(ability) + " x" + ship.evolution().count(ability) + " / " + tr((ship.evolution().mastered(ability) ? "master." : "ability.") + ability.name()), CENTER, 384, UiTheme.LABEL_FONT, ability.color);
        if (history.isEmpty()) line(g, tr("mk_i_original_hull"), 416);
        int start = page * PAGE_SIZE;
        for (int i = start; i < Math.min(start + PAGE_SIZE, history.size()); i++) {
            line(g, tr("mk") + " " + (i + 2) + "   ·   " + Lang.name(history.get(i)), 407 + 21 * (i - start));
        }
        MAP.draw(g, tr("map"));
        STATS.draw(g, tr("stats"));
        if (page > 0) OLDER.draw(g, "<");
        if (start + PAGE_SIZE < history.size()) NEWER.draw(g, ">");
        if (workshop()) MODULES.draw(g, tr("parts"));
        RIVALS.draw(g, tr("rivals"));
        GUIDE.draw(g, tr("field_guide"));
        BACK.draw(g, tr("back"));
    }

    /** Журнал открывается из сводки как во время забега, так и после поражения. */
    private void drawDossier(UiCanvas g) {
        var fleet = GamePanel.rivalFleet();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, tr("rival_dossier"), CENTER, 74, UiTheme.CYAN);
        if (fleet.entries().isEmpty()) {
            line(g, tr("no_known_rivals"), 245);
            line(g, tr("survivors_of_a_collision_can_return"), 275);
        } else {
            var entry = fleet.entries().get(officer);
            var rival = entry.rival();
            line(g, (officer+1) + " / " + fleet.entries().size(), 104);
            UiTheme.drawCenteredText(g, rival.name(), CENTER, 146, UiTheme.VALUE_FONT, UiTheme.GOLD);
            line(g, tr(rival.title().label), 171);
            line(g, entry.grade() + "   /   " + (entry.dead() ? tr("destroyed") :
                    officer == 0 ? tr("fleet_leader") : tr("active")), 203);
            UiTheme.drawCenteredText(g, entry.counter(), CENTER, 228, UiTheme.BODY_FONT, UiTheme.GOLD);
            String weapon = officer == 0 && !entry.dead() ? entry.weapon()
                    : rival.level() == 4 ? tr("boss") : rival.level() >= 2 ? tr("dash") : tr("ram");
            String backup = officer == 0 && !entry.dead() && rival.level() >= 3 ? "  " + tr("reserve_4s") : "";
            UiTheme.drawCenteredText(g, weapon + backup, CENTER, 249, UiTheme.LABEL_FONT, UiTheme.CYAN);
            line(g, tr("encounters"), 278);
            if (entry.history().isEmpty()) line(g, tr("earlier_encounters_were_not_recorded"), 310);
            for (int i = 0; i < entry.history().size(); i++) {
                var m = entry.history().get(i);
                String result = switch (m.outcome()) {
                    case RAM -> tr("ram_escaped");
                    case GUNFIRE -> tr("under_fire_escaped");
                    case DESTROYED -> tr("destroyed");
                    default -> Lang.name(m.outcome()) + " " + tr("escaped");
                };
                int rank = rival.level() - entry.history().size() + i + 1 + (entry.dead() ? 1 : 0);
                String grade = m.outcome() == com.mrtgames.core.spawning.rivals.RivalFleet.Outcome.DESTROYED
                        ? "" : "  /  " + tr("shortLevel") + Math.max(1, rank);
                UiTheme.drawCenteredText(g, tr("shortWave") + m.wave() + grade + "   " + result + (m.scar() ? "  " + tr("scar") : ""),
                        CENTER, 306 + 26*i, UiTheme.LABEL_FONT, UiTheme.TEXT);
            }
            if (officer > 0) PREV.draw(g, tr("prev"));
            if (officer+1 < fleet.entries().size()) NEXT.draw(g, tr("next"));
        }
        RETURN.draw(g, tr("back"));
    }

    private void drawRefits(UiCanvas g) {
        var stats = GamePanel.player.progress().stats();
        int start = refitPage * REFITS_PER_PAGE;
        int total = stats.refits();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, tr("refit_log"), CENTER, 74, UiTheme.CYAN);
        if (total == 0) {
            line(g, stats.get(SWAPS) == 0 ? tr("no_refits_yet") : tr("no_recorded_details"), 260);
            line(g, tr("new_changes_will_appear_here"), 290);
        }
        for (int i = start; i < Math.min(total, start + REFITS_PER_PAGE); i++) {
            var entry = stats.refit(i);
            int y = 116 + 56 * (i - start);
            UiTheme.drawCenteredText(g, tr("wave") + " " + entry.wave() + "   " + tr("lv_alt") + " " + entry.level() + "   /   "
                    + tr("slot." + entry.slot().name()), CENTER, y, UiTheme.LABEL_FONT, UiTheme.GOLD);
            UiTheme.drawCenteredText(g, entry.before().label() + entry.before().status()
                    + "  >  " + entry.after().label() + entry.after().status(),
                    CENTER, y + 22, UiTheme.LABEL_FONT, UiTheme.TEXT);
        }
        if (total > 0) line(g, (start + 1) + " - " + Math.min(total, start + REFITS_PER_PAGE) + " / " + total, 451);
        if (start > 0) PREV.draw(g, tr("newer"));
        if (start + REFITS_PER_PAGE < total) NEXT.draw(g, tr("older"));
        RETURN.draw(g, tr("back_to_stats"));
    }

    private void drawStats(UiCanvas g) {
        var ship = GamePanel.player.progress();
        var stats = ship.stats();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, tr("run_stats"), CENTER, 74, UiTheme.CYAN);
        line(g, tr("shots") + "  " + stats.get(FIRED) + "     " + tr("hits") + "  " + stats.get(HITS), 114);
        line(g, String.format(Locale.ROOT, tr("accuracy_1f"), stats.accuracy()), 141);
        // Повреждение модулей босса уже входит в урон оружия.
        double total = 0;
        for (var key : DAMAGE_ROWS) total += stats.get(key);
        int y = 178;
        for (var key : DAMAGE_ROWS) {
            double share = total == 0 ? 0 : stats.get(key) / total;
            UiTheme.drawCenteredText(g, Lang.name(key), 79, y, UiTheme.LABEL_FONT, UiTheme.TEXT);
            UiTheme.drawProgressBar(g, 121, y - 9, 91, 8, share, UiTheme.CYAN);
            UiTheme.drawCenteredText(g, String.format(Locale.ROOT, "%.0f%%", share * 100), 239, y,
                    UiTheme.LABEL_FONT, UiTheme.CYAN);
            UiTheme.drawCenteredText(g, String.format(Locale.ROOT, "%.2f", stats.get(key) / 100.0),
                    312, y, UiTheme.LABEL_FONT, UiTheme.TEXT);
            y += 27;
        }
        UiTheme.drawCenteredText(g, String.format(Locale.ROOT, tr("total_damage_2f"), total / 100),
                CENTER, 322, UiTheme.BODY_FONT, UiTheme.GOLD);
        UiTheme.drawCenteredText(g, String.format(Locale.ROOT, tr("boss_parts_engine_2f_reactor_2f"),
                stats.get(ENGINE) / 100.0, stats.get(REACTOR) / 100.0), CENTER, 351, UiTheme.LABEL_FONT, UiTheme.MUTED);
        line(g, tr("hull_lost") + "  " + stats.get(TAKEN) + "     " + tr("repaired") + "  " + stats.get(REPAIRED), 383);
        line(g, tr("blocked") + "  " + stats.get(BLOCKED) + "     " + tr("refits") + "  " + stats.get(SWAPS), 411);
        line(g, tr("kills") + "  " + ship.kills() + "     " + tr("bosses_alt") + "  " + ship.bosses(), 439);
        if (!stats.cause().equals("-")) line(g, tr("destroyed_by") + "  " + Lang.cause(stats.cause()), 470);
        BUILD.draw(g, tr("loadout"));
        REFITS.draw(g, tr("history"));
        RETURN.draw(g, tr("back"));
    }

    private static final java.util.List<com.mrtgames.core.entities.player.progression.RunStats.Key> DAMAGE_ROWS =
            java.util.List.of(GUN, MISSILE, RAM, FIRE, BLAST);

    private record Preview(PlayerDesign design, int size) {}

    private void drawModules(UiCanvas g) {
        var player = GamePanel.player;
        var design = PlayerDesign.preview(player, candidate);
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, tr("ship_parts"), CENTER, 76, UiTheme.CYAN);
        g.preview(new Preview(design,112), CENTER, 146, 112, brush -> {
            brush.translate(56, 56);
            brush.scale(3.5, 3.5);
            PlayerArt.drawPreview(brush, design);
        });
        line(g, tr("click_a_part_to_swap"), 214);
        NOSE.draw(g, tr("nose") + "   " + candidate.at(Slot.NOSE).label());
        STERN.draw(g, tr("stern") + "   " + candidate.at(Slot.STERN).label());
        line(g, tr("damage") + "    " + player.damagePercent() + "%   >   " + player.damagePercent(candidate) + "%", 354);
        line(g, String.format(Locale.ROOT, tr("load_1f_1f_kg"), player.payloadKg(), player.payloadKg(candidate)), 382);
        line(g, String.format(Locale.ROOT, tr("thrust_1f_1f"),
                100 * player.thrustFactor(), 100 * player.thrustFactor(candidate)), 410);
        APPLY.draw(g, tr("apply"));
        UiTheme.drawCenteredText(g, candidate.bonuses(), CENTER, 509, UiTheme.LABEL_FONT, UiTheme.GOLD);
        RETURN.draw(g, tr("cancel"));
    }

    private void line(UiCanvas g, String text, int y) {
        UiTheme.drawCenteredText(g, text, CENTER, y, UiTheme.BODY_FONT, UiTheme.TEXT);
    }
}
