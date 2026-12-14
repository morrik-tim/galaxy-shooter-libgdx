package com.mrtgames.core.entities.player.progression;

import java.awt.Color;
import java.util.List;

/** Постоянные на время забега эффекты. Порядок соответствует полям в сохранении. */
public enum Perk {
    PIERCE(11, 0x62faff), BOUNCE(12, 0xffad55), SALVAGE(13, 0x6affaa), SHOCK(14, 0xd19bff);

    public static final List<Perk> ALL = List.of(values());
    public static final int LIMIT = 3;
    public final int token;
    public final Color color;

    Perk(int token, int rgb) {
        this.token = token;
        color = new Color(rgb);
    }

    public static Perk fromToken(int type) {
        for (var perk : ALL) if (perk.token == type) return perk;
        return null;
    }
}
