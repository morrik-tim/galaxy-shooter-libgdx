package com.mrtgames.core.main;

import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.mrtgames.core.spawning.ShipSpec;
import static com.mrtgames.core.main.GamePanel.*;

public final class ArenaCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void corners() {
        for (int sx : new int[]{0, 1}) for (int sy : new int[]{0, 1}) {
            resizeArena(400, 768);
            var box = new PowerUp(PowerUp.TYPE_AMMO, sx * fieldWidth(), sy * HEIGHT);
            for (int width : new int[]{400, 1920, 2560, 960, 400}) {
                int old = fieldWidth();
                resizeArena(width, 1080);
                if (old != fieldWidth()) box.resizeField((double) fieldWidth() / old);
                int edge = Player.pickupMargin();
                for (int i = 0; i < 180; i++) {
                    box.update();
                    double x = Math.max(edge, Math.min(fieldWidth() - edge, box.getX()));
                    double y = Math.max(edge, Math.min(HEIGHT - edge, box.getY()));
                    check(Math.hypot(x - box.getX(), y - box.getY()) < 4,
                            "Ящик за границей доступной области " + sx + "/" + sy + " " + width);
                }
            }
        }
    }

    public static void run() {
        int base = 0, wide = 0;
        try {
            corners();
            for (int wave = 1; wave <= 200; wave++) {
                for (long seed = 0; seed < 10; seed++) {
                    resizeArena(400, 768);
                    var original = CreateNewEnemies.planFleet(wave, RivalFleet.EMPTY, seed);
                    base += original.size();
                    int previous = original.size();
                    for (int width : new int[]{1024, 1920, 2560, 3840}) {
                        resizeArena(width, 1080);
                        var plan = CreateNewEnemies.planFleet(wave, RivalFleet.EMPTY, seed);
                        if (width == 1920) wide += plan.size();
                        check(plan.size() >= previous && plan.size() <= 17, "Размер флота");
                        check(plan.subList(0, original.size()).equals(original), "Базовый состав изменился");
                        check(wave > 4 || plan.equals(original), "Стартовые волны");
                        check(wave % 10 != 0 && wave % 25 != 0 || plan.size() <= original.size()+2, "Охрана босса");
                        for (var ship : plan.subList(original.size(), plan.size())) {
                            check(ship.rank() == 1 && ship.mods().isEmpty() && ship.boss() == ShipSpec.Boss.NONE,
                                    "У сопровождения нет усилений");
                        }
                        previous = plan.size();
                    }
                }
            }
            check(wide > base, "На широком поле добавляется сопровождение");
            System.out.println("Arena 200 x 10: narrow=" + base + ", fullHD=" + wide);
        } finally {
            resizeArena(400, 768);
        }
    }
}
