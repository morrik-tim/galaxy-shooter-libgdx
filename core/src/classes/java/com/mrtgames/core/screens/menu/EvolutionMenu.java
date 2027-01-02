package com.mrtgames.core.screens.menu;

import com.mrtgames.core.ui.Lang;
import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.PlayerDesign;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.ui.UiLayout;
import com.mrtgames.core.ui.ChoiceLayout;

import java.awt.*;
import java.util.List;

/** На экране выбора меняется только предпросмотр. Забег продолжается после подтверждения. */
public final class EvolutionMenu {
    private static final int[] CARD_ROWS = UiLayout.stack(101, 415, 3, 98, 10);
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
            if (GamePanel.leftMouse && UiTheme.contains(mx, my, ChoiceLayout.x(i), ChoiceLayout.y(CARD_ROWS[i]), ChoiceLayout.width(338), UiLayout.wide()?270:98)) select(i);
        }
        return GamePanel.leftMouse && UiTheme.contains(mx, my, 200, 534, 306, 52);
    }

    public void draw(UiCanvas g) {
        var player = GamePanel.player;
        var ship = player.progress();
        var model = ship.evolution();
        int mx = GamePanel.mouseX, my = GamePanel.mouseY;
        UiTheme.drawPanel(g, 200, 300, ChoiceLayout.panelWidth(376), 574);
        UiTheme.drawFitted(g, tr("ship_evolution"), 200, 60, UiTheme.TITLE_FONT, UiTheme.TEXT,350);
        UiTheme.drawCenteredText(g, model.label() + "   >   " + previews.get(selected).label()
                + "     " + tr("level") + " " + (ship.level() + 1), 200, 86, UiTheme.BODY_FONT, UiTheme.CYAN);
        for (int i = 0; i < options.size(); i++) {
            int y = ChoiceLayout.y(CARD_ROWS[i]), cx=ChoiceLayout.x(i), width=ChoiceLayout.width(338), height=UiLayout.wide()?270:98;
            int textX=UiLayout.wide()?cx:247, textY=UiLayout.wide()?315:y-17, textWidth=UiLayout.wide()?width-24:210;
            var hull = options.get(i);
            boolean hover = UiTheme.contains(mx, my, cx, y, width, height);
            var card = g;
            var oldStroke = g.getStroke();
            card.setColor(i == selected ? new Color(0x113350) : new Color(0x091929));
            card.fillRoundRect(cx-width/2, y-height/2, width, height, 18, 18);
            card.setColor(i == selected ? hull.color : hover ? UiTheme.TEXT : new Color(0x285171));
            card.setStroke(new BasicStroke(i == selected ? 2f : 1f));
            card.drawRoundRect(cx-width/2, y-height/2, width, height, 18, 18);
            card.setStroke(oldStroke);
            var preview = previews.get(i);
            double zoom = 2.45 * ship.previewSize(preview);
            var design = designs.get(i);
            card.preview(design,UiLayout.wide()?cx:87,UiLayout.wide()?210:y,32*zoom,brush -> {
                brush.translate(16*zoom,16*zoom);
                brush.scale(zoom,zoom);
                PlayerArt.drawPreview(brush,design);
            });
            UiTheme.drawFitted(g, (i + 1) + "   " + Lang.name(hull) + " x" + preview.count(hull), textX, textY, UiTheme.BUTTON_FONT, hull.color, textWidth);
            UiTheme.drawFitted(g, tr("bonus." + hull.name()), textX, textY+24, UiTheme.BODY_FONT, UiTheme.TEXT,textWidth);
            UiTheme.drawFitted(g, tr("cost." + hull.name()), textX, textY+45, UiTheme.LABEL_FONT, UiTheme.DANGER,textWidth);
        }
        var next = previews.get(selected);
        int hp = ship.previewHp(next);
        int armor = ship.previewArmor(next);
        UiTheme.drawCenteredText(g, tr("max_hp") + "  " + ship.maxHp() + " > " + hp + "     " + tr("armor") + "  "
                + ship.maxArmor() + " > " + armor + "     " + tr("size") + "  " + Math.round(ship.previewSize(next) * 100) + "%",
                200, 432, UiTheme.LABEL_FONT, UiTheme.GOLD);
        var perk = choice().affinity();
        int mastery = previews.get(selected).mastery(perk);
        String effect = mastery >= 3 ? tr("innate_i_2_on_pickup") : mastery == 2 ? tr("2_when_unlocked") : tr("1_when_unlocked");
        UiTheme.drawFitted(g, Lang.name(perk) + " " + tr("link") + "  " + effect, 200, 451, UiTheme.LABEL_FONT, UiTheme.CYAN,350);
        if (next.ability() != null) {
            UiTheme.drawCenteredText(g, next.mastered(choice()) ? "III  /  " + tr("master." + choice().name()) : tr("mk_iv") + "   " + tr("ability." + choice().name()), 200, 470, UiTheme.LABEL_FONT, choice().color);
        }
        UiTheme.drawCenteredText(g, tr("1_2_3_select_enter_confirm"), 200, 492, UiTheme.LABEL_FONT, UiTheme.MUTED);
        boolean apply = UiTheme.contains(mx, my, 200, 534, 306, 52);
        UiTheme.drawButton(g, tr("install") + " " + Lang.name(choice()), 200, 534, 306, 52, apply, true);
    }
}
