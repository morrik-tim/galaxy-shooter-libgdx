package com.mrtgames.core.screens.report;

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
    private enum Page { REFITS, BUILD, STATS, MODULES, REPORT, DOSSIER, GUIDE }
    private Page section = Page.REPORT;
    private final EnemyGuide guide = new EnemyGuide();
    private int officer;

    private static boolean hover(int x, int y, int width) {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, 32);
    }

    public void drawOpenButton(UiCanvas g, int y) {
        UiTheme.drawButton(g, "SHIP REPORT", CENTER, y, 270, 32, hover(CENTER, y, 270), false);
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
        if (section == Page.BUILD || section == Page.REFITS) section = Page.STATS;
        else if (section != Page.REPORT) section = Page.REPORT;
        else GamePanel.states = source;
    }

    static final MenuButton PREV = new MenuButton(118, 485, 96, 32);
    static final MenuButton NEXT = new MenuButton(282, 485, 96, 32);
    private static final MenuButton BUILD = new MenuButton(126, 504, 140, 26);
    private static final MenuButton REFITS = new MenuButton(274, 504, 140, 26);
    private static final MenuButton MODULES = new MenuButton(244, 485, 80, 32);
    private static final MenuButton STATS = new MenuButton(156, 485, 80, 32);
    private static final MenuButton OLDER = new MenuButton(74, 485, 64, 32);
    private static final MenuButton NEWER = new MenuButton(326, 485, 64, 32);
    private static final MenuButton NOSE = new MenuButton(CENTER, 250, 280, 38);
    private static final MenuButton STERN = new MenuButton(CENTER, 300, 280, 38);
    private static final MenuButton APPLY = new MenuButton(CENTER, 470, 240, 38);
    private Loadout candidate;

    private boolean workshop() {
        return source == GamePanel.STATES.MENU && Boolean.getBoolean("galaxy.experimental");
    }

    private static final Part[] NOSES = {Part.STOCK, Part.CANNON, Part.AP, Part.INCENDIARY, Part.ENERGY, Part.CRYO, Part.EXPLOSIVE};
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
                else if (BUILD.clicked()) section = Page.BUILD;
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
            case BUILD -> { if (RETURN.clicked()) section = Page.STATS; }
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
        if (section == Page.BUILD) { drawBuild(g); return; }
        if (section == Page.STATS) { drawStats(g); return; }
        if (section == Page.MODULES) { drawModules(g); return; }
        if (section == Page.DOSSIER) { drawDossier(g); return; }
        if (section == Page.GUIDE) {
            guide.draw(g);
            RETURN.draw(g, "BACK");
            return;
        }
        var player = GamePanel.player;
        var ship = player.progress();
        var history = ship.evolution().history();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, "SHIP REPORT", CENTER, 71, UiTheme.CYAN);
        line(g, "WAVE " + GamePanel.getWaveNumber() + "    LV " + ship.level() + "    " + ship.evolution().label(), 102);
        line(g, "KILLS " + ship.kills() + "    BOSSES " + ship.bosses() + "    SCORE " + player.getScore(), 126);
        line(g, "HULL " + ship.hp() + "/" + ship.maxHp() + "    ARMOR " + player.getArmor() + "/" + ship.maxArmor(), 150);
        line(g, "DAMAGE " + player.damagePercent() + "%    VOLLEY " + player.volleySize(), 177);
        line(g, String.format(Locale.ROOT, "%.1f VOLLEYS/S    SPEED %.0f UNITS/S", player.volleysPerSecond(), player.cruiseSpeed()), 201);
        line(g, String.format(Locale.ROOT, "LOAD %.1f KG    THRUST %+.1f%%",
                player.payloadKg(), (player.thrustFactor() - 1) * 100), 222);
        for (var system : ShipProgress.SYSTEMS) {
            int index = system.ordinal();
            UiTheme.drawCenteredText(g, system.label + "  " + ship.rank(system) + "/" + system.limit,
                    120 + 160 * (index % 2), 246 + 22 * (index / 2), UiTheme.BODY_FONT, UiTheme.CYAN);
        }
        for (var perk : Perk.ALL) {
            int index = perk.ordinal();
            UiTheme.drawCenteredText(g, perk.name() + "  " + ship.perk(perk) + "/" + Perk.LIMIT + (ship.effectivePerk(perk) > ship.perk(perk) ? " +" + (ship.effectivePerk(perk)-ship.perk(perk)) : ""),
                    120 + 160 * (index % 2), 318 + 22 * (index / 2), UiTheme.BODY_FONT, perk.color);
        }
        if (ship.breachThroughWave() > 0) line(g, "HULL LEAK THROUGH WAVE " + ship.breachThroughWave(), 361);
        var ability = ship.evolution().ability();
        if (ability == null) line(g, "EVOLUTION HISTORY", 384);
        else UiTheme.drawCenteredText(g, ability.name() + "   /   " + ability.description(), CENTER, 384, UiTheme.LABEL_FONT, ability.color);
        if (history.isEmpty()) line(g, "MK I   ·   ORIGINAL HULL", 416);
        int start = page * PAGE_SIZE;
        for (int i = start; i < Math.min(start + PAGE_SIZE, history.size()); i++) {
            line(g, "MK " + (i + 2) + "   ·   " + history.get(i).name(), 407 + 21 * (i - start));
        }
        STATS.draw(g, "STATS");
        if (page > 0) OLDER.draw(g, "<");
        if (start + PAGE_SIZE < history.size()) NEWER.draw(g, ">");
        if (workshop()) MODULES.draw(g, "PARTS");
        RIVALS.draw(g, "RIVALS");
        GUIDE.draw(g, "FIELD GUIDE");
        BACK.draw(g, "BACK");
    }

    /** Журнал открывается из сводки как во время забега, так и после поражения. */
    private void drawDossier(UiCanvas g) {
        var fleet = GamePanel.rivalFleet();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, "RIVAL DOSSIER", CENTER, 74, UiTheme.CYAN);
        if (fleet.entries().isEmpty()) {
            line(g, "NO KNOWN RIVALS", 245);
            line(g, "Survivors of a collision can return.", 275);
        } else {
            var entry = fleet.entries().get(officer);
            var rival = entry.rival();
            line(g, (officer+1) + " / " + fleet.entries().size(), 104);
            UiTheme.drawCenteredText(g, rival.name(), CENTER, 146, UiTheme.VALUE_FONT, UiTheme.GOLD);
            line(g, rival.title().label, 171);
            line(g, entry.grade() + "   /   " + (entry.dead() ? "DESTROYED" :
                    officer == 0 ? "FLEET LEADER" : "ACTIVE"), 203);
            UiTheme.drawCenteredText(g, entry.counter(), CENTER, 228, UiTheme.BODY_FONT, UiTheme.GOLD);
            String weapon = officer == 0 && !entry.dead() ? entry.weapon()
                    : rival.level() == 4 ? "BOSS" : rival.level() >= 2 ? "DASH" : "RAM";
            String backup = officer == 0 && !entry.dead() && rival.level() >= 3 ? "  /  RESERVE +4S" : "";
            UiTheme.drawCenteredText(g, weapon + backup, CENTER, 249, UiTheme.LABEL_FONT, UiTheme.CYAN);
            line(g, "ENCOUNTERS", 278);
            if (entry.history().isEmpty()) line(g, "Earlier encounters were not recorded.", 310);
            for (int i = 0; i < entry.history().size(); i++) {
                var m = entry.history().get(i);
                String result = switch (m.outcome()) {
                    case RAM -> "RAM / ESCAPED";
                    case GUNFIRE -> "UNDER FIRE / ESCAPED";
                    case DESTROYED -> "DESTROYED";
                    default -> m.outcome() + " / ESCAPED";
                };
                int rank = rival.level() - entry.history().size() + i + 1 + (entry.dead() ? 1 : 0);
                String grade = m.outcome() == com.mrtgames.core.spawning.rivals.RivalFleet.Outcome.DESTROYED
                        ? "" : "  /  L" + Math.max(1, rank);
                UiTheme.drawCenteredText(g, "W" + m.wave() + grade + "   " + result + (m.scar() ? "  / SCAR" : ""),
                        CENTER, 306 + 26*i, UiTheme.LABEL_FONT, UiTheme.TEXT);
            }
            if (officer > 0) PREV.draw(g, "PREV");
            if (officer+1 < fleet.entries().size()) NEXT.draw(g, "NEXT");
        }
        RETURN.draw(g, "BACK");
    }

    /** Показываем фактическую сборку и повреждения, не меняя выбранные детали. */
    private void drawBuild(UiCanvas g) {
        var player = GamePanel.player;
        var ship = player.progress();
        var gear = ship.loadout();
        UiTheme.drawPanel(g, CENTER, 300, 372, 560);
        UiTheme.drawTitle(g, "LOADOUT", CENTER, 65, UiTheme.CYAN);
        var design = PlayerDesign.preview(player, gear);
        g.preview(new Preview(design,100), CENTER, 128, 100, brush -> {
            brush.translate(50,50);
            brush.scale(3.1,3.1);
            PlayerArt.drawPreview(brush,design);
        });
        int y = 194;
        for (Slot slot : Slot.values()) {
            var module = gear.at(slot);
            Color tint = module.broken() ? UiTheme.DANGER : UiTheme.TEXT;
            UiTheme.drawCenteredText(g, slot.name().replace('_',' '), 91, y, UiTheme.LABEL_FONT, UiTheme.MUTED);
            UiTheme.drawCenteredText(g, module.label() + (module.broken() ? " / OFF" : ""),
                    260, y, UiTheme.LABEL_FONT, tint);
            y += 22;
        }
        UiTheme.drawCenteredText(g, gear.bonuses(), CENTER, 380, UiTheme.LABEL_FONT, UiTheme.GOLD);
        int x=114;
        y=400;
        for (var set : SetName.values()) {
            if (set==SetName.NONE) continue;
            int n=gear.count(set);
            if (n==0) continue;
            String next = n>=5 ? "MAX" : "NEXT " + Math.max(2,n+1);
            UiTheme.drawCenteredText(g, set + " " + n + " / " + next, x, y, UiTheme.LABEL_FONT,
                    n>=2 ? UiTheme.CYAN : UiTheme.MUTED);
            if (x==286) y+=16;
            x=400-x;
        }
        UiTheme.drawCenteredText(g, String.format(Locale.ROOT,"DMG %d%%   x%d    %.2f VOLLEYS/S",
                player.damagePercent(),player.volleySize(),player.volleysPerSecond()),CENTER,473,UiTheme.BODY_FONT,UiTheme.TEXT);
        UiTheme.drawCenteredText(g, String.format(Locale.ROOT,"LOAD %.1f KG   /   THRUST %.1f%%",
                player.payloadKg(),player.thrustFactor()*100),CENTER,492,UiTheme.LABEL_FONT,UiTheme.TEXT);
        RETURN.draw(g,"BACK TO STATS");
    }

    private void drawRefits(UiCanvas g) {
        var stats = GamePanel.player.progress().stats();
        int start = refitPage * REFITS_PER_PAGE;
        int total = stats.refits();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, "REFIT LOG", CENTER, 74, UiTheme.CYAN);
        if (total == 0) {
            line(g, stats.get(SWAPS) == 0 ? "NO REFITS YET" : "NO RECORDED DETAILS", 260);
            line(g, "NEW CHANGES WILL APPEAR HERE", 290);
        }
        for (int i = start; i < Math.min(total, start + REFITS_PER_PAGE); i++) {
            var entry = stats.refit(i);
            int y = 116 + 56 * (i - start);
            UiTheme.drawCenteredText(g, "WAVE " + entry.wave() + "   /   LV " + entry.level() + "   /   "
                    + entry.slot().name().replace('_', ' '), CENTER, y, UiTheme.LABEL_FONT, UiTheme.GOLD);
            UiTheme.drawCenteredText(g, entry.before().label() + (entry.before().broken() ? " OFF" : "")
                    + "  >  " + entry.after().label() + (entry.after().broken() ? " OFF" : ""),
                    CENTER, y + 22, UiTheme.LABEL_FONT, UiTheme.TEXT);
        }
        if (total > 0) line(g, (start + 1) + " - " + Math.min(total, start + REFITS_PER_PAGE) + " / " + total, 451);
        if (start > 0) PREV.draw(g, "NEWER");
        if (start + REFITS_PER_PAGE < total) NEXT.draw(g, "OLDER");
        RETURN.draw(g, "BACK TO STATS");
    }

    private void drawStats(UiCanvas g) {
        var ship = GamePanel.player.progress();
        var stats = ship.stats();
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, "RUN STATS", CENTER, 74, UiTheme.CYAN);
        line(g, "SHOTS  " + stats.get(FIRED) + "     HITS  " + stats.get(HITS), 114);
        line(g, String.format(Locale.ROOT, "ACCURACY   %.1f%%", stats.accuracy()), 141);
        int y = 181;
        for (var key : DAMAGE_ROWS) {
            line(g, String.format(Locale.ROOT, "%s    %.2f", key, stats.get(key) / 100.0), y);
            y += 26;
        }
        line(g, "HULL LOST  " + stats.get(TAKEN) + "     REPAIRED  " + stats.get(REPAIRED), 383);
        line(g, "BLOCKED  " + stats.get(BLOCKED) + "     REFITS  " + stats.get(SWAPS), 411);
        line(g, "KILLS  " + ship.kills() + "     BOSSES  " + ship.bosses(), 439);
        if (!stats.cause().equals("-")) line(g, "DESTROYED BY  " + stats.cause(), 470);
        BUILD.draw(g, "LOADOUT");
        REFITS.draw(g, "HISTORY");
        RETURN.draw(g, "BACK");
    }

    private static final java.util.List<com.mrtgames.core.entities.player.progression.RunStats.Key> DAMAGE_ROWS =
            java.util.List.of(GUN, MISSILE, RAM, FIRE, BLAST, ENGINE, REACTOR);

    private record Preview(PlayerDesign design, int size) {}

    private void drawModules(UiCanvas g) {
        var player = GamePanel.player;
        var design = PlayerDesign.preview(player, candidate);
        UiTheme.drawPanel(g, CENTER, 300, 360, 554);
        UiTheme.drawTitle(g, "SHIP PARTS", CENTER, 76, UiTheme.CYAN);
        g.preview(new Preview(design,112), CENTER, 146, 112, brush -> {
            brush.translate(56, 56);
            brush.scale(3.5, 3.5);
            PlayerArt.drawPreview(brush, design);
        });
        line(g, "CLICK A PART TO SWAP", 214);
        NOSE.draw(g, "NOSE   /   " + candidate.at(Slot.NOSE).label());
        STERN.draw(g, "STERN   /   " + candidate.at(Slot.STERN).label());
        line(g, "DAMAGE    " + player.damagePercent() + "%   >   " + player.damagePercent(candidate) + "%", 354);
        line(g, String.format(Locale.ROOT, "LOAD    %.1f   >   %.1f KG", player.payloadKg(), player.payloadKg(candidate)), 382);
        line(g, String.format(Locale.ROOT, "THRUST    %.1f%%   >   %.1f%%",
                100 * player.thrustFactor(), 100 * player.thrustFactor(candidate)), 410);
        APPLY.draw(g, "APPLY");
        UiTheme.drawCenteredText(g, candidate.bonuses(), CENTER, 509, UiTheme.LABEL_FONT, UiTheme.GOLD);
        RETURN.draw(g, "CANCEL");
    }

    private void line(UiCanvas g, String text, int y) {
        UiTheme.drawCenteredText(g, text, CENTER, y, UiTheme.BODY_FONT, UiTheme.TEXT);
    }
}
