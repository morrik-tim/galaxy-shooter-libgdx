package com.mrtgames.core.spawning;

import java.util.SplittableRandom;

/** Расписание восстанавливается по ключу забега без перебора пройденных волн. */
public enum WaveEvent {
    NONE("", "", 0),
    DEBRIS("waveevent.wreck_field", "waveevent.recover_scrap_armor_and_a_missile", 30),
    ELITE("waveevent.elite_wing", "waveevent.two_elite_escorts", 60),
    SOLAR("waveevent.solar_storm", "waveevent.fire_rate_20_for_1s_every_4s", 45);

    private static final WaveEvent[] EVENTS = {DEBRIS, ELITE, SOLAR};
    public static final int AMMO_REWARD = 30;
    public final String label;
    public final String hint;
    public final int score;

    WaveEvent(String label, String hint, int score) {
        this.label = label;
        this.hint = hint;
        this.score = score;
    }

    public static WaveEvent at(int wave, long seed) {
        if (wave < 5) return NONE;
        // Центры окон разделены пятью волнами. Сдвиг на ±1 даёт промежуток 3–7.
        int slot = (wave - 3) / 5;
        int offset = (wave - 3) % 5 - 2;
        if (Math.abs(offset) > 1) return NONE;
        var rng = new SplittableRandom(seed ^ (0xD1342543DE82EF95L * slot));
        // Первая карта в тройке фиксируется на забег, две другие тасуются.
        // На границах троек повторов тоже нет.
        boolean reverse = new SplittableRandom(~seed + slot / 3).nextBoolean();
        int index = slot % 3;
        int shift = slot == 0 ? rng.nextInt(2) : rng.nextInt(3) - 1;
        if (offset != shift) return NONE;
        return EVENTS[Math.floorMod((long) Long.hashCode(seed) + (reverse ? -index : index), 3)];
    }
}
