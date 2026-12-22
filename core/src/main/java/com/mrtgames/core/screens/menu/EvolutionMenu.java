package com.mrtgames.core.screens.menu;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.PlayerDesign;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.UiTheme;

import java.awt.*;
import java.util.List;

/** На экране выбора меняется только предпросмотр. Забег продолжается после подтверждения. */
public final class EvolutionMenu {
    private final List<Evolution.Hull> options;
    private int selected;
    private final List<Evolution> previews;
    private final List<PlayerDesign> designs;

    public EvolutionMenu(long seed) {
        var current = GamePanel.player.progress().evolution();
        options = current.choices(seed);
        previews = options.stream().map(current::with).toList();
        designs = options.stream().map(h -> PlayerDesign.preview(GamePanel.player,GamePanel.getGameMode(),h,seed)).toList();
    }

    public void select(int index) {
        int next=Math.floorMod(index,3);
        if (selected!=next) Sfx.CLICK.play();
        selected=next;
    }
    public void move(int step) { select(selected + step); }
    public Evolution.Hull choice() { return options.get(selected); }

    public boolean update() {
        int mx = GamePanel.mouseX, my = GamePanel.mouseY;
        for (int i = 0; i < options.size(); i++) {
            if (GamePanel.leftMouse && UiTheme.contains(mx, my, 200, 150 + 108 * i, 338, 98)) select(i);
        }
        return GamePanel.leftMouse && UiTheme.contains(mx, my, 200, 534, 306, 52);
    }

    public void draw(UiCanvas g) {
        var player = GamePanel.player;
        var ship = player.progress();
        var model = ship.evolution();
        int mx = GamePanel.mouseX, my = GamePanel.mouseY;
        UiTheme.drawPanel(g, 200, 300, 376, 574);
        UiTheme.drawCenteredText(g, "SHIP EVOLUTION", 200, 60, UiTheme.TITLE_FONT, UiTheme.TEXT);
        UiTheme.drawCenteredText(g, model.label() + "   >   " + previews.get(selected).label()
                + "     /     LEVEL " + (ship.level() + 1), 200, 86, UiTheme.BODY_FONT, UiTheme.CYAN);
        for (int i = 0; i < options.size(); i++) {
            int y = 150 + 108 * i;
            var hull = options.get(i);
            boolean hover = UiTheme.contains(mx, my, 200, y, 338, 98);
            var card = g;
            var oldStroke = g.getStroke();
            card.setColor(i == selected ? new Color(0x113350) : new Color(0x091929));
            card.fillRoundRect(31, y - 49, 338, 98, 18, 18);
            card.setColor(i == selected ? hull.color : hover ? UiTheme.TEXT : new Color(0x285171));
            card.setStroke(new BasicStroke(i == selected ? 2f : 1f));
            card.drawRoundRect(31, y - 49, 338, 98, 18, 18);
            card.setStroke(oldStroke);
            var preview = previews.get(i);
            double zoom = 2.45 * preview.size();
            var design = designs.get(i);
            card.preview(design,87,y,32*zoom,brush -> {
                brush.translate(16*zoom,16*zoom);
                brush.scale(zoom,zoom);
                PlayerArt.drawPreview(brush,design);
            });
            UiTheme.drawCenteredText(g, (i + 1) + "   " + hull.name(), 247, y - 17, UiTheme.BUTTON_FONT, hull.color);
            UiTheme.drawCenteredText(g, hull.bonus, 247, y + 7, UiTheme.BODY_FONT, UiTheme.TEXT);
            UiTheme.drawCenteredText(g, hull.penalty, 247, y + 28, UiTheme.LABEL_FONT, UiTheme.DANGER);
        }
        var next = previews.get(selected);
        int hp = ship.previewHp(next);
        int armor = ship.previewArmor(next);
        UiTheme.drawCenteredText(g, "MAX HP  " + ship.maxHp() + " > " + hp + "     ARMOR  "
                + ship.maxArmor() + " > " + armor + "     SIZE  " + Math.round(next.size() * 100) + "%",
                200, 432, UiTheme.LABEL_FONT, UiTheme.GOLD);
        var perk = choice().affinity();
        int mastery = previews.get(selected).mastery(perk);
        String effect = mastery >= 3 ? "INNATE I   /   +2 ON PICKUP" : mastery == 2 ? "+2 WHEN UNLOCKED" : "+1 WHEN UNLOCKED";
        UiTheme.drawCenteredText(g, perk.name() + " LINK  /  " + effect, 200, 451, UiTheme.LABEL_FONT, UiTheme.CYAN);
        if (next.ability() != null) {
            UiTheme.drawCenteredText(g, "MK IV   /   " + next.ability().description(), 200, 470, UiTheme.LABEL_FONT, choice().color);
        }
        UiTheme.drawCenteredText(g, "1 / 2 / 3   SELECT      ENTER   CONFIRM", 200, 492, UiTheme.LABEL_FONT, UiTheme.MUTED);
        boolean apply = UiTheme.contains(mx, my, 200, 534, 306, 52);
        UiTheme.drawButton(g, "INSTALL " + choice().name(), 200, 534, 306, 52, apply, true);
    }
}
