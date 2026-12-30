package com.mrtgames.core.simulation;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.coop.GamePanel;

import java.util.function.Predicate;
import java.util.SplittableRandom;

/** Жизненный цикл бонусов, аварийное снабжение и действие замедления. */
final class PickupSystem {
    private static final Predicate<PowerUp> REMOVED_POWER_UP = PowerUp::shouldRemove;
    private long slowDownTimer;
    private long slowDownTimerDiff;
    static final int SLOW_DOWN_LENGTH = 6000;
    private final int[] supplyTicks=new int[4];
    private SplittableRandom scores = new SplittableRandom(0);

    void seedScores(long seed) {
        scores = new SplittableRandom(seed);
    }

    void reset() {
        java.util.Arrays.fill(supplyTicks,0);
        slowDownTimer = 0;
        slowDownTimerDiff = 0;
    }

    boolean slowActive() { return slowDownTimer != 0L; }
    long slowElapsed() { return slowDownTimerDiff; }

    void checkSupply() { checkSupply(0); }

    void checkSupply(int slot) {
        // Если боец остался без патронов против крепкого врага, через 6 секунд появится один запас.
        if (GamePanel.getGameMode().hasLimitedAmmo() && GamePanel.player.getAmmo() == 0 && !GamePanel.enemies.isEmpty()) {
            if (++supplyTicks[slot] >= 360) {
                supplyTicks[slot] = 0;
                // На широкой арене далёкий ящик не должен блокировать помощь у другого края.
                double pilotX = GamePanel.player.getX();
                double pilotY = GamePanel.player.getY();
                double reach = GamePanel.WIDTH / 2.0;
                if (GamePanel.powerUps.stream().noneMatch(p -> p.getType() == PowerUp.TYPE_AMMO
                        && !p.shouldRemove() && Math.hypot(p.getX() - pilotX, p.getY() - pilotY) <= GamePanel.WIDTH)) {
                    double center = GamePanel.fieldWidth() / 2.0;
                    double supplyX = Math.max(pilotX - reach, Math.min(center, pilotX + reach));
                    GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_AMMO, supplyX, GamePanel.HEIGHT / 2.0));
                }
            }
        } else {
            supplyTicks[slot] = 0;
        }
    }

    void move() { move(null); }

    void move(com.mrtgames.core.entities.player.Player[] team) {
        if (GamePanel.powerUps.isEmpty()) return;
        var evolution = GamePanel.player.progress().evolution();
        int strength = evolution.count(Evolution.Hull.SINGULARITY);
        int px = GamePanel.player.getX(), py = GamePanel.player.getY();
        for (int powerUpIndex = 0; powerUpIndex < GamePanel.powerUps.size(); powerUpIndex++) {
            var pickup = GamePanel.powerUps.get(powerUpIndex);
            if (team==null) pickup.attract(px, py, strength, evolution.hasAbility(Evolution.Hull.SINGULARITY), evolution.mastered(Evolution.Hull.SINGULARITY));
            else {
                // Каждый жетон двигается один раз, даже если его притягивают несколько магнитов.
                double best=Double.POSITIVE_INFINITY;
                com.mrtgames.core.entities.player.Player nearest=null;
                for (var pilot:team) if (pilot!=null && !pilot.isDead() && pilot.progress().evolution().count(Evolution.Hull.SINGULARITY)>0) {
                    double distance=Math.hypot(pilot.getX()-pickup.getX(),pilot.getY()-pickup.getY());
                    if (distance<best) { best=distance; nearest=pilot; }
                }
                if (nearest!=null) {
                    var e=nearest.progress().evolution();
                    pickup.attract(nearest.getX(),nearest.getY(),e.count(Evolution.Hull.SINGULARITY),
                            e.hasAbility(Evolution.Hull.SINGULARITY),e.mastered(Evolution.Hull.SINGULARITY));
                }
            }
            pickup.update();
        }
    }

    void collect() {
        int px = GamePanel.player.getX();
        int py = GamePanel.player.getY();
        int pr = GamePanel.player.getR();
        // Проверяем подбор плавающих бонусов; собранные и уничтоженные удалятся после прохода.
        for (int i = 0; i < GamePanel.powerUps.size(); ++i) {
            PowerUp p = GamePanel.powerUps.get(i);
            if (p.isDestroyed() || p.isCollected()) continue;
            double x = p.getX();
            double y = p.getY();
            double r = p.getR();
            double dx = (double)px - x;
            double dy = (double)py - y;
            double radii = (double) pr + r;
            double distanceSquared = dx * dx + dy * dy;
            if (!(distanceSquared < radii * radii)) continue;
            apply(p);
            p.markCollected();
        }
        GamePanel.powerUps.removeIf(REMOVED_POWER_UP);
    }

    private void apply(PowerUp p) {
        var player = GamePanel.player;
        String message;
        boolean powerSound = false;
        switch (p.getType()) {
            case 1 -> {
                message = player.needsSystemRepair() ? tr("pickupsystem.systems_repaired") : tr("pickupsystem.hull_repair");
                player.gainLife();
            }
            case 2, 3 -> {
                player.increasePower(p.getType() - 1);
                message = p.getType() == 2 ? tr("pickupsystem.power_up") : tr("pickupsystem.double_power");
                powerSound = true;
            }
            case 4 -> {
                slowDownTimer = CombatClock.nanos();
                message = tr("pickupsystem.slow_time");
            }
            case 5 -> {
                int bonus = scores.nextInt(1, 6);
                player.addScore(bonus);
                message = "+" + bonus + " " + tr("pickupsystem.score");
            }
            case 6 -> {
                GamePanel.enemies.forEach(Enemy::setDoubDamage);
                message = tr("pickupsystem.double_damage");
            }
            case 7 -> {
                player.gainSpeed();
                message = tr("pickupsystem.speed_boost");
            }
            case 8 -> {
                GamePanel.enemies.forEach(Enemy::setTripleDamage);
                message = tr("pickupsystem.triple_damage");
            }
            case PowerUp.TYPE_MISSILE -> {
                if (player.missiles == Integer.MAX_VALUE) return;
                player.missiles++;
                message = tr("pickupsystem.1_missile");
            }
            case PowerUp.TYPE_AMMO -> message = tr("pickupsystem.ammo") + player.collectAmmo();
            case PowerUp.TYPE_ARMOR -> {
                message = tr("pickupsystem.armor") + player.gainArmor(1);
                powerSound = true;
            }
            case PowerUp.TYPE_SCRAP -> {
                int restored = player.progress().repairFromScrap();
                message = restored == 0 ? tr("pickupsystem.hull_full") : tr("pickupsystem.repair") + restored;
            }
            default -> {
                var perk = Perk.fromToken(p.getType());
                if (perk == null) return;
                var ship = player.progress();
                message = Lang.name(perk) + (ship.upgrade(perk) ? " " + tr("pickupsystem.lv") + " " + ship.perk(perk) : " " + tr("pickupsystem.max"));
                powerSound = true;
            }
        }
        showPickupFeedback(p, message);
        (powerSound ? Sfx.POWERUP : Sfx.PICKUP).play();
    }

    // Применяем эффект и к врагам, появившимся после подбора бонуса.
    void updateSlowDown() {
        if (!slowActive()) return;
        slowDownTimerDiff = (CombatClock.nanos() - slowDownTimer) / 1_000_000L;
        if (slowDownTimerDiff >= SLOW_DOWN_LENGTH) slowDownTimer = 0L;
        for (int i = 0; i < GamePanel.enemies.size(); i++) {
            GamePanel.enemies.get(i).setSlow(slowActive());
        }
    }

    /** Создаёт частицы и всплывающую подпись в цвет квадрата подобранного бонуса. */
    private static void showPickupFeedback(PowerUp powerUp, String message) {
        GamePanel.pickupEffects.add(new PickupEffect(powerUp.getX(), powerUp.getY(), powerUp.getColor()));
        GamePanel.texts.add(new Text(GamePanel.player.getX(), GamePanel.player.getY(),
                1_700L, message, powerUp.getColor()));
    }

}
