package com.mrtgames.core.rendering;

import com.mrtgames.core.main.GamePanel;

/** Кэшируем только видимые значения. Таймеры, анимации и наведение обновляются независимо. */
final class HudReadouts {
    String heat, thermal;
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
        boolean reset = hull == null || this.wide != wide || this.limited != limited;
        thermal = player.overheated() ? "HOT" : player.venting() ? "VENT" : "HEAT";
        if (reset || temperature != player.heatPercent()) {
            temperature = player.heatPercent();
            heat = temperature + "%";
        }
        if (reset || hp != percent || this.leak != leak) {
            hp = percent;
            this.leak = leak;
            hull = (wide ? "" : leak ? "LEAK  " : "HULL  ") + hp + "%";
        }
        if (reset || plates != player.getArmor() || capacity != ship.maxArmor()) {
            plates = player.getArmor();
            capacity = ship.maxArmor();
            armor = (wide ? "" : "ARMOR  ") + plates + " / " + capacity;
        }
        if (reset || number != waveNumber) {
            number = waveNumber;
            wave = Integer.toString(number);
        }
        if (reset || points != player.getScore()) {
            points = player.getScore();
            score = (wide ? "" : "SCORE  ") + points;
        }
        if (reset || generation != ship.evolution().mark() || rank != ship.level()) {
            generation = ship.evolution().mark();
            rank = ship.level();
            mark = ship.evolution().label();
            level = (wide ? "" : mark + "   ") + "LV " + rank;
        }
        if (reset || bullets != player.getAmmo() || rockets != player.missiles) {
            bullets = player.getAmmo();
            rockets = player.missiles;
            ammo = Integer.toString(bullets);
            missiles = wide ? Integer.toString(rockets) : (limited ? "AMMO " + ammo + "  " : "") + "MSL " + rockets;
        }
        long load = Math.round(player.payloadKg());
        if (reset || kg != load) {
            kg = load;
            weight = (wide ? "" : "LOAD ") + kg + " KG";
        }
        this.wide = wide;
        this.limited = limited;
    }
}
