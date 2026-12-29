package com.mrtgames.core.rendering;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.coop.GamePanel;

/** Кэшируем только видимые значения. Таймеры, анимации и наведение обновляются независимо. */
final class HudReadouts {
    String heat, thermal, buffs;
    private int focus, airflow, retaliation, emergency;

    private static void timer(StringBuilder text, String key, int seconds) {
        if (seconds == 0) return;
        if (!text.isEmpty()) text.append("  ");
        text.append(tr(key)).append(' ').append(seconds);
    }
    private String language;
    private int temperature;
    String hull, armor, wave, score, mark, level, ammo, missiles, weight;
    private int hp, plates, capacity, number, points, generation, rank, bullets, rockets;
    private long kg;
    private boolean wide, limited, leak;

    void update(boolean wide, int waveNumber, int percent) {
        var player = GamePanel.player;
        var ship = player.progress();
        boolean limited = GamePanel.getGameMode().hasLimitedAmmo();
        boolean leak = ship.breachThroughWave() > 0;
        boolean reset = !com.mrtgames.core.ui.Lang.code().equals(language) || hull == null || this.wide != wide || this.limited != limited;
        language = com.mrtgames.core.ui.Lang.code();
        var effects = player.buffs();
        if (reset || focus != effects.focusSeconds() || airflow != effects.airflowSeconds()
                || retaliation != effects.retaliationSeconds() || emergency != effects.emergencySeconds()) {
            var line = new StringBuilder();
            timer(line, "buff.focus", focus = effects.focusSeconds());
            timer(line, "buff.cool", airflow = effects.airflowSeconds());
            timer(line, "buff.rate", retaliation = effects.retaliationSeconds());
            timer(line, "buff.surge", emergency = effects.emergencySeconds());
            buffs = line.toString();
        }
        thermal = player.overheated() ? tr("hot") : player.venting() ? tr("vent") : tr("heat");
        if (reset || temperature != player.heatPercent()) {
            temperature = player.heatPercent();
            heat = temperature + "%";
        }
        if (reset || hp != percent || this.leak != leak) {
            hp = percent;
            this.leak = leak;
            hull = (wide ? "" : leak ? tr("leak") + "  " : tr("hull") + "  ") + hp + "%";
        }
        if (reset || plates != player.getArmor() || capacity != ship.maxArmor()) {
            plates = player.getArmor();
            capacity = ship.maxArmor();
            armor = (wide ? "" : tr("armor") + "  ") + plates + " / " + capacity;
        }
        if (reset || number != waveNumber) {
            number = waveNumber;
            wave = Integer.toString(number);
        }
        if (reset || points != player.getScore()) {
            points = player.getScore();
            score = (wide ? "" : tr("score") + "  ") + points;
        }
        if (reset || generation != ship.evolution().mark() || rank != ship.level()) {
            generation = ship.evolution().mark();
            rank = ship.level();
            mark = ship.evolution().label();
            level = (wide ? "" : mark + "   ") + tr("lv_alt_alt") + " " + rank;
        }
        if (reset || bullets != player.getAmmo() || rockets != player.missiles) {
            bullets = player.getAmmo();
            rockets = player.missiles;
            ammo = Integer.toString(bullets);
            missiles = wide ? Integer.toString(rockets) : (limited ? tr("ammo") + " " + ammo + "  " : "") + tr("msl") + " " + rockets;
        }
        long load = Math.round(player.payloadKg());
        if (reset || kg != load) {
            kg = load;
            weight = (wide ? "" : tr("load") + " ") + kg + " " + tr("kg");
        }
        this.wide = wide;
        this.limited = limited;
    }
}
