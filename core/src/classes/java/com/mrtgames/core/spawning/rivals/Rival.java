package com.mrtgames.core.spawning.rivals;

import com.mrtgames.core.spawning.ShipSpec;

/** Личность и звание одного корабля в списке соперников. После четвёртого возвращения он сражается до конца. */
public record Rival(int type, int rank, int level, long shipSeed, Title title) {
    // В профиль записываем имена констант, чтобы порядок в списке не менял историю.
    public enum Title {
        BREAKER("rival.plate_breaker"), RAIDER("rival.hull_raider"), UNTOUCHED("rival.the_untouched"),
        ELUSIVE("rival.the_elusive"), UNDYING("rival.the_undying"), VETERAN("rival.the_veteran");

        public final String label;
        Title(String label) { this.label = label; }
    }

    /** У старых профилей известны только число отступлений и позывной. */
    public Rival(int type, int rank, int level, long shipSeed) {
        this(type, rank, level, shipSeed, level >= 3 ? Title.ELUSIVE : Title.VETERAN);
    }

    public static final int MAX_LEVEL = 4;
    private static final String[] LEGACY_NAMES = {"ASH", "FANG", "NOVA", "VEX", "ONYX", "ECHO", "VOID", "ARK", "WISP", "AEGIS", "MIRROR", "RAGE"};

    private static final int ROLE_COUNT = ShipSpec.Role.values().length;
    // Порядок частей важен для сохранённых соперников. Длина позывного ограничена размером HUD.
    private static final String[] START = {
            "V", "KR", "Z", "DR", "M", "N", "R", "T", "K", "S",
            "D", "L", "F", "B", "X", "GR", "SK", "TR", "BR", "ST"
    };
    private static final String VOWELS = "AEIOU";
    private static final String[] END = {
            "RAX", "TEN", "RIN", "KON", "TAR", "VEX", "ZAR", "NIX", "LON", "RIS",
            "DOR", "KAR", "VEN", "NOR", "RON", "SIL", "TH", "X", "R", "S"
    };

    public Rival {
        if (title == null || type < 1 || type > ROLE_COUNT || rank < 1 || rank > 3 || level < 1 || level > MAX_LEVEL)
            throw new IllegalArgumentException("Некорректные параметры соперника");
    }

    public String name() {
        // В старых профилях без ключа корабля оставляем привычное имя.
        if (shipSeed == 0 && type <= LEGACY_NAMES.length) return LEGACY_NAMES[type - 1] + "-" + rank;
        // Ключ принадлежит кораблю и не меняется при повышении уровня или переходе на новую волну.
        long key = shipSeed ^ (shipSeed >>> 33);
        key *= 0xff51afd7ed558ccdL;
        key ^= key >>> 33;
        int code = Math.floorMod(key, START.length * VOWELS.length() * END.length * 100);
        int number = code % 100;
        code /= 100;
        String end = END[code % END.length];
        code /= END.length;
        return START[code / VOWELS.length()] + VOWELS.charAt(code % VOWELS.length()) + end
                + "-" + (number < 10 ? "0" : "") + number;
    }
}
