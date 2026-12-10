package com.mrtgames.core.screens;

import com.mrtgames.core.entities.Perk;
import com.mrtgames.core.entities.ShipProgress;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Graphics2D;
import java.util.Locale;

/** Одна и та же сводка доступна во время паузы и после поражения. */
public final class ShipReport {
    private static final int CENTER = GamePanel.WIDTH / 2;
    private static final int PAGE_SIZE = 3;
    private GamePanel.STATES source;
    private int page;

    private boolean hover(int x, int y, int width) {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, 32);
    }

    public void drawOpenButton(Graphics2D g, int y) {
        UiTheme.drawButton(g, "SHIP REPORT", CENTER, y, 270, 32, hover(CENTER, y, 270), false);
    }

    public boolean openIfClicked(int y) {
        if (!GamePanel.leftMouse || !hover(CENTER, y, 270)) return false;
        source = GamePanel.states;
        page = Math.max(0, (GamePanel.player.progress().evolution().history().size() - 1) / PAGE_SIZE);
        GamePanel.states = GamePanel.STATES.REPORT;
        return true;
    }

    public void close() {
        GamePanel.states = source;
    }

    public void draw(Graphics2D g) {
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
        for (var system : ShipProgress.SYSTEMS) {
            int index = system.ordinal();
            UiTheme.drawCenteredText(g, system.label + "  " + ship.rank(system) + "/" + system.limit,
                    120 + 160 * (index % 2), 239 + 22 * (index / 2), UiTheme.BODY_FONT, UiTheme.CYAN);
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
        if (page > 0 && button(g, "PREV", 118, 485, 96)) page--;
        if (start + PAGE_SIZE < history.size() && button(g, "NEXT", 282, 485, 96)) page++;
        if (button(g, "BACK", CENTER, 540, 240)) close();
    }

    private boolean button(Graphics2D g, String title, int x, int y, int width) {
        boolean hovered = hover(x, y, width);
        UiTheme.drawButton(g, title, x, y, width, 32, hovered, false);
        return hovered && GamePanel.leftMouse;
    }

    private void line(Graphics2D g, String text, int y) {
        UiTheme.drawCenteredText(g, text, CENTER, y, UiTheme.BODY_FONT, UiTheme.TEXT);
    }
}
