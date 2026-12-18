package com.mrtgames.core.screens.report;

import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.ui.UiTheme;

import java.util.Locale;

/** Одна и та же сводка доступна во время паузы и после поражения. */
public final class ShipReport {
    private static final int CENTER = GamePanel.WIDTH / 2;
    private static final int PAGE_SIZE = 3;
    private GamePanel.STATES source;
    private int page;
    private enum Page { REPORT, DOSSIER, GUIDE }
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
        if (section != Page.REPORT) section = Page.REPORT;
        else GamePanel.states = source;
    }

    static final MenuButton PREV = new MenuButton(118, 485, 96, 32);
    static final MenuButton NEXT = new MenuButton(282, 485, 96, 32);
    private static final MenuButton RIVALS = new MenuButton(87, 540, 100, 32);
    private static final MenuButton GUIDE = new MenuButton(CENTER, 540, 116, 32);
    private static final MenuButton BACK = new MenuButton(313, 540, 100, 32);
    private static final MenuButton RETURN = new MenuButton(CENTER, 540, 240, 32);

    public void update() {
        if (!GamePanel.leftMouse) return;
        switch (section) {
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
                if (PREV.clicked() && page > 0) page--;
                else if (NEXT.clicked() && (page + 1) * PAGE_SIZE < GamePanel.player.progress().evolution().history().size()) page++;
                else if (RIVALS.clicked()) section = Page.DOSSIER;
                else if (GUIDE.clicked()) section = Page.GUIDE;
                else if (BACK.clicked()) close();
            }
        }
    }

    public void draw(UiCanvas g) {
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
            UiTheme.drawCenteredText(g, perk.name() + "  " + ship.perk(perk) + "/" + Perk.LIMIT + (ship.effectivePerk(perk) > ship.perk(perk) ? " +1" : ""),
                    120 + 160 * (index % 2), 318 + 22 * (index / 2), UiTheme.BODY_FONT, perk.color);
        }
        if (ship.breachThroughWave() > 0) line(g, "HULL LEAK THROUGH WAVE " + ship.breachThroughWave(), 361);
        line(g, "EVOLUTION HISTORY", 384);
        if (history.isEmpty()) line(g, "MK I   ·   ORIGINAL HULL", 416);
        int start = page * PAGE_SIZE;
        for (int i = start; i < Math.min(start + PAGE_SIZE, history.size()); i++) {
            line(g, "MK " + (i + 2) + "   ·   " + history.get(i).name(), 407 + 21 * (i - start));
        }
        if (page > 0) PREV.draw(g, "PREV");
        if (start + PAGE_SIZE < history.size()) NEXT.draw(g, "NEXT");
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
            line(g, "ADAPTATION   /   " + entry.trait().name(), 231);
            line(g, "ENCOUNTERS", 274);
            if (entry.history().isEmpty()) line(g, "Earlier encounters were not recorded.", 310);
            for (int i = 0; i < entry.history().size(); i++) {
                var m = entry.history().get(i);
                String result = switch (m.outcome()) {
                    case RAM -> "RAM / ESCAPED";
                    case GUNFIRE -> "UNDER FIRE / ESCAPED";
                    case DESTROYED -> "DESTROYED";
                };
                line(g, "W" + m.wave() + "   " + result + (m.scar() ? "   / SCAR" : ""), 306 + 26*i);
            }
            if (officer > 0) PREV.draw(g, "PREV");
            if (officer+1 < fleet.entries().size()) NEXT.draw(g, "NEXT");
        }
        RETURN.draw(g, "BACK");
    }

    private void line(UiCanvas g, String text, int y) {
        UiTheme.drawCenteredText(g, text, CENTER, y, UiTheme.BODY_FONT, UiTheme.TEXT);
    }
}
