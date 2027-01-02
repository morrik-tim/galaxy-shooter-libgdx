package com.mrtgames.core.screens.menu;

import com.mrtgames.core.ui.Lang;
import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.entities.player.progression.MissileSpec;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.ui.UiLayout;
import com.mrtgames.core.ui.ChoiceLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Состав предложений восстанавливается из ключа забега, уровня и очереди наград. */
public final class PartsMenu {
    private static final int[] CARD_ROWS = UiLayout.stack(94, 456, 3, 112, 13);
    private static final Color[] COLORS = {UiTheme.TEXT, new Color(0x70efa5), UiTheme.CYAN,
            new Color(0xc891ff), UiTheme.GOLD};
    private final List<Part> options;
    private final Loadout[] designs = new Loadout[3];
    private int selected;
    private final boolean elite;

    public PartsMenu(long seed, ShipProgress ship) {
        elite = ship.eliteChoice();
        var pool = new ArrayList<Part>();
        var upgrades = new ArrayList<Part>();
        var trophies = new ArrayList<Part>();
        var random = new Random(seed ^ (ship.level() * 0x9E3779B97F4A7C15L) ^ ship.pending());
        for (Part part : Part.values()) {
            if (elite && part.rarity.ordinal() < Loadout.Rarity.RARE.ordinal()) continue;
            if (part == Part.STOCK) continue;
            var current = ship.loadout().at(part.slot);
            if (part.trophy()) {
                if (elite && (current.part() != part || current.rank() < Loadout.MAX_RANK)) trophies.add(part);
                continue;
            }
            if (current.part() != part) pool.add(part);
            else if (current.rank() < Loadout.MAX_RANK) upgrades.add(part);
        }
        options = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            // Трофей занимает последнюю карточку, не вытесняя улучшение текущего комплекта.
            if (i == 2 && !trophies.isEmpty()) {
                Part pick = trophies.get(random.nextInt(trophies.size()));
                options.add(pick);
                designs[i] = ship.loadout().at(pick.slot).part() == pick
                        ? ship.loadout().upgrade(pick.slot) : ship.loadout().with(pick.slot, pick);
                continue;
            }
            if (i==0 && !upgrades.isEmpty()) {
                Part upgrade = upgrades.get(random.nextInt(upgrades.size()));
                options.add(upgrade);
                designs[i] = ship.loadout().upgrade(upgrade.slot);
                continue;
            }
            // Один вариант продолжает начатый комплект, если в пуле осталась подходящая деталь.
            boolean extend = i == (upgrades.isEmpty() ? 0 : 1)
                    && pool.stream().anyMatch(p -> extendsSet(ship.loadout(),p));
            int sum = 0;
            Part pick = null;
            for (Part part : pool) {
                if (extend && !extendsSet(ship.loadout(),part)) continue;
                int weight = 1 << (4 - part.rarity.ordinal());
                if (ship.loadout().count(part.set) > 0) weight *= 2;
                sum += weight;
                if (random.nextInt(sum) < weight) pick = part;
            }
            options.add(pick);
            designs[i] = ship.loadout().with(pick.slot, pick);
            pool.remove(pick);
        }
    }

    private static boolean extendsSet(Loadout gear, Part part) {
        int count = gear.count(part.set);
        return count > 0 && count < 5 && gear.at(part.slot).part().set != part.set;
    }

    public void select(int index) {
        int next=Math.floorMod(index,3);
        if (selected!=next) Sfx.CLICK.play();
        selected=next;
    }
    public void move(int step) { select(selected + step); }
    public Part option(int index) { return options.get(index); }
    public Loadout design(int index) { return designs[index]; }
    public Loadout choice() { return designs[selected]; }

    public boolean update() {
        int x = GamePanel.mouseX, y = GamePanel.mouseY;
        for (int i = 0; i < 3; i++) if (UiTheme.contains(x, y, ChoiceLayout.x(i), ChoiceLayout.y(CARD_ROWS[i]), ChoiceLayout.width(340), UiLayout.wide()?220:112)) select(i);
        return UiTheme.contains(x, y, 200, 525, 285, 42);
    }

    public void draw(UiCanvas g) {
        var player = GamePanel.player;
        UiTheme.drawPanel(g, 200, 300, ChoiceLayout.panelWidth(372), 560);
        UiTheme.drawTitle(g, elite ? tr("boss_reward") : tr("choose_part"), 200, 72, UiTheme.CYAN);
        for (int i = 0; i < 3; i++) {
            var part = options.get(i);
            var next = designs[i];
            int y = ChoiceLayout.y(CARD_ROWS[i]), x=ChoiceLayout.x(i), width=ChoiceLayout.width(340);
            if(UiLayout.wide()) UiTheme.drawPanel(g,x,y,width,220);
            UiTheme.drawButton(g, (i+1) + "   " + next.at(part.slot).label(), x, y-31, width-24, 34, i==selected, i==selected);
            boolean pod = part.slot == Loadout.Slot.LEFT_SIDE || part.slot == Loadout.Slot.RIGHT_SIDE;
            String detail = pod ? tr("mk_iii") + " " + Lang.name(MissileSpec.head(part)) : next.count(part.set) + " " + tr("pcs");
            if (part.slot == Loadout.Slot.LEFT_WING || part.slot == Loadout.Slot.RIGHT_WING) {
                int mark = player.progress().evolution().mark();
                if (mark < 2) detail += " / " + tr("wing.unlock");
                else detail += " / " + (mark < 3 ? tr("mk_iii") + " " : "") + tr("part." + next.ammo(part.slot).name());
            }
            if (part == Part.IMPULSE || part == Part.CORROSIVE) detail += " / " + tr("ammo." + part.name());
            UiTheme.drawFitted(g, (part.trophy() ? tr("bossart.trophy") + " / " : "") + Lang.name(part.rarity) + " / " + Lang.name(part.set) + " / " + detail,
                    x, y+5, UiTheme.LABEL_FONT, COLORS[part.rarity.ordinal()], width-16);
            var current = player.progress().loadout().at(part.slot);
            String change = current.part() == part ? (current.integrity() < 2 ? tr("repair_upgrade") : tr("upgrade"))
                    : tr("replaces") + " " + current.label();
            UiTheme.drawFitted(g, change + "   /   " + tr("slot." + part.slot.name()),
                    x, y+25, UiTheme.LABEL_FONT, UiTheme.MUTED,width-16);
            UiTheme.drawFitted(g, String.format(Locale.ROOT, tr("dmg_d_pp_load_1f_kg_thrust_1f_pp"),
                    player.damagePercent(next) - player.damagePercent(), player.payloadKg(next) - player.payloadKg(),
                    100 * (player.thrustFactor(next) - player.thrustFactor())),
                    x, y+46, UiTheme.LABEL_FONT, UiTheme.TEXT,width-16);
        }
        var gear = player.progress().loadout();
        var pick = options.get(selected);
        var previous = gear.at(pick.slot).part().set;
        var next = choice();
        String gain = Lang.name(pick.set) + "   /   " + (next.tier(pick.set) == 0 ? tr("1_more_to_activate") :
                Loadout.effect(pick.set, next.tier(pick.set)));
        UiTheme.drawFitted(g, gain, 200, 470, UiTheme.LABEL_FONT, UiTheme.GOLD,350);
        if (previous != pick.set && gear.tier(previous) > next.tier(previous)) {
            UiTheme.drawFitted(g, Lang.name(previous) + "   " + Loadout.effect(previous, gear.tier(previous)) +
                    "  >  " + Loadout.effect(previous, next.tier(previous)), 200, 490, UiTheme.LABEL_FONT, UiTheme.DANGER,350);
        } else {
            UiTheme.drawCenteredText(g, String.format(Locale.ROOT, tr("result_d_dmg_1f_kg_1f_thrust"),
                    player.damagePercent(next), player.payloadKg(next), 100 * player.thrustFactor(next)),
                    200, 490, UiTheme.LABEL_FONT, UiTheme.CYAN);
        }
        UiTheme.drawButton(g, tr("install"), 200, 525, 285, 42, false, true);
    }
}
