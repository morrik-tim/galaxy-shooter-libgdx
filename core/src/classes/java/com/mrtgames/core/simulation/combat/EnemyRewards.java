package com.mrtgames.core.simulation.combat;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;

import java.util.SplittableRandom;

/** Награды за уничтожение и эффекты распада. Порядок бросков и начисления опыта сохранён. */
final class EnemyRewards {
    private EnemyRewards() {}

    // Относительные веса бонусов; недоступные для текущего игрока типы исключаются из выбора.
    private static final double ENEMY_POWER_UP_DROP_CHANCE = 0.22;
    private static final int EXTRA_LIFE_WEIGHT = 20;
    private static final int DOUBLE_POWER_WEIGHT = 25;
    private static final int POWER_WEIGHT = 15;
    private static final int SLOW_DOWN_WEIGHT = 12;
    private static final int SCORE_WEIGHT = 8;
    private static final int DOUBLE_DAMAGE_WEIGHT = 6;
    private static final int TRIPLE_DAMAGE_WEIGHT = 5;
    private static final int SPEED_WEIGHT = 9;
    private static final int CRITICAL_AMMO = 187;
    private static final int LOW_AMMO = 375;
    private static final int AMMO_WEIGHT = 28;
    private static final int LOW_AMMO_WEIGHT = 44;
    private static final int CRITICAL_AMMO_WEIGHT = 64;
    private static final int ARMOR_WEIGHT = 12;

    static int grant(Enemy e, long runSeed, SplittableRandom random) {
        int bonus = e.boss() == null ? 0 : rewardBoss(e, runSeed,GamePanel.player);
        tryDropPowerUp(e, random);
        if (random.nextDouble() < .08) GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_MISSILE, e.getX(), e.getY()));
        GamePanel.player.addScore(e.reward());
        GamePanel.player.progress().onKill(e.boss() != null);
        GamePanel.player.progress().earn(e.experience(), runSeed);
        (e.boss()!=null ? Sfx.DETONATE : Sfx.DEAD).play();
        int firstFragment = GamePanel.enemies.size();
        e.explode();
        applyPerks(e, firstFragment, random);
        GamePanel.explosions.add(e.breakup());
        return bonus + e.experience();
    }

    /** Особый жетон выпадает дополнительно, сохраняя обычные шансы ремонта и боезапаса. */
    private static void applyPerks(Enemy enemy, int firstFragment, SplittableRandom random) {
        var ship = GamePanel.player.progress();
        double x = enemy.getX(), y = enemy.getY();
        double offset = x < GamePanel.fieldWidth() / 2.0 ? 30 : -30;
        if (enemy.boss() != null || random.nextDouble() < 0.05) {
            Perk chosen = null;
            int eligible = 0;
            for (var perk : Perk.ALL) {
                if (ship.perk(perk) < Perk.LIMIT && random.nextInt(++eligible) == 0) chosen = perk;
            }
            if (chosen != null) GamePanel.powerUps.add(PowerUp.drop(chosen.token, x + offset, y));
        }
        if (enemy.getRank() < 2 && enemy.spec().role().radius < 20 && enemy.boss() == null) return;
        if (ship.effectivePerk(Perk.SALVAGE) > 0 && ship.hp() < ship.maxHp()) {
            double scrapY = y < GamePanel.HEIGHT / 2.0 ? y + 30 : y - 30;
            GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_SCRAP, x, scrapY));
        }
        // Волна задевает только что отделившиеся фрагменты. Их гибель обработает следующий такт.
        int shock = ship.effectivePerk(Perk.SHOCK);
        if (shock > 0 && firstFragment < GamePanel.enemies.size()) {
            boolean dropped = false;
            for (int i = firstFragment; i < GamePanel.enemies.size(); i++) {
                Enemy fragment = GamePanel.enemies.get(i);
                int before = fragment.remainingHealth();
                fragment.hit(100 * shock);
                ship.stats().add(com.mrtgames.core.entities.player.progression.RunStats.Key.BLAST,
                        before - fragment.remainingHealth());
                if (fragment.isDead() && ship.hp() < ship.maxHp() && random.nextInt(100) < 10 * ship.synergy(Perk.SHOCK, Perk.SALVAGE)
                        && !dropped) {
                    GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_SCRAP, x - offset, y));
                    dropped = true;
                }
            }
            GamePanel.explosions.add(new Explosion(x, y, 2, enemy.getR() + 45));
        }
    }

    /** Гарантированная награда начисляется при удалении босса, отдельно от случайной добычи. */
    // Опыт и награды босса получают все живые пилоты. Предметы и очки создаются один раз.
    static void shareVictory(Enemy enemy,com.mrtgames.core.entities.player.Player pilot,long seed) {
        if (enemy.boss()!=null) rewardBoss(enemy,seed,pilot);
        pilot.progress().onKill(enemy.boss()!=null);
        pilot.progress().earn(enemy.experience(),seed);
    }

    private static int rewardBoss(Enemy enemy,long runSeed,com.mrtgames.core.entities.player.Player player) {
        int tier = enemy.spec().boss().ordinal();
        int bonus = tier * 30;
        int before = player.progress().hp();
        for (int i = 0; i < tier; i++) player.gainLife();
        int repaired = player.progress().hp() - before;
        int plates = player.gainArmor(tier - 1);
        int ammo = player.gainAmmo(20 * tier);
        player.progress().earn(bonus, runSeed);
        if (player!=GamePanel.player) return bonus;
        String text = tr("enemyrewards.boss") + bonus + " " + tr("enemyrewards.xp") + (repaired > 0 ? "  +" + repaired + " " + tr("enemyrewards.hp") : "")
                + (plates > 0 ? "  +" + plates + " " + tr("enemyrewards.arm") : "") + (ammo > 0 ? "  +" + ammo + " " + tr("enemyrewards.ammo") : "");
        GamePanel.texts.add(new Text(GamePanel.fieldWidth() / 2, 100, 2200, text, UiTheme.GOLD));
        return bonus;
    }

    /** С вероятностью 22% выбирает бонус по весам, исключая уже достигнутые пределы игрока. */
    private static void tryDropPowerUp(Enemy defeatedEnemy, SplittableRandom random) {
        // Последнее попадание может потратить весь запас; гарантируем патроны, чтобы забег не застрял.
        boolean limited = GamePanel.getGameMode().hasLimitedAmmo();
        if (limited && GamePanel.player.getAmmo() == 0) {
            GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_AMMO,
                    defeatedEnemy.getX(), defeatedEnemy.getY()));
            return;
        }
        // Отдельный бросок снабжения при низком запасе сохраняет шанс обычных бонусов.
        int ammo = GamePanel.player.getAmmo();
        double supplyChance = ammo <= CRITICAL_AMMO ? .35 : ammo <= LOW_AMMO ? .16 : 0;
        boolean supplied = limited && supplyChance > 0 && random.nextDouble() < supplyChance;
        if (supplied) GamePanel.powerUps.add(PowerUp.drop(PowerUp.TYPE_AMMO,
                defeatedEnemy.getX(), defeatedEnemy.getY()));
        if (random.nextDouble() >= ENEMY_POWER_UP_DROP_CHANCE) return;

        boolean canDropLife = GamePanel.player.needsSystemRepair() || GamePanel.player.progress().hp() < GamePanel.player.progress().maxHp();
        boolean canDropPower = !GamePanel.player.isPowerMaxed()
                && GamePanel.player.getPower() < GamePanel.player.getRequiredPower();
        boolean canDropDoubleDamage = defeatedEnemy.canDropDoubleDamage();
        boolean canDropTripleDamage = defeatedEnemy.canDropTripleDamage();
        boolean canDropSpeed = GamePanel.player.getSpeed() < 6;
        boolean canDropAmmo = limited && !supplied;
        int ammoWeight = canDropAmmo ? getAmmoDropWeight() : 0;
        boolean canDropArmor = GamePanel.player.getArmor() < GamePanel.player.progress().maxArmor();

        // Суммируем только доступные категории, чтобы выбранный интервал всегда соответствовал бонусу.
        int totalWeight = (canDropLife ? EXTRA_LIFE_WEIGHT : 0)
                + (canDropPower ? DOUBLE_POWER_WEIGHT + POWER_WEIGHT : 0)
                + SLOW_DOWN_WEIGHT
                + SCORE_WEIGHT
                + (canDropDoubleDamage ? DOUBLE_DAMAGE_WEIGHT : 0)
                + (canDropTripleDamage ? TRIPLE_DAMAGE_WEIGHT : 0)
                + (canDropSpeed ? SPEED_WEIGHT : 0)
                + ammoWeight
                + (canDropArmor ? ARMOR_WEIGHT : 0);
        int selection = random.nextInt(totalWeight);
        int type = 0;

        if (canDropLife) {
            if (selection < EXTRA_LIFE_WEIGHT) type = 1;
            else selection -= EXTRA_LIFE_WEIGHT;
        }
        if (type == 0 && canDropPower) {
            if (selection < DOUBLE_POWER_WEIGHT) type = 3;
            else selection -= DOUBLE_POWER_WEIGHT;
        }
        if (type == 0 && canDropPower) {
            if (selection < POWER_WEIGHT) type = 2;
            else selection -= POWER_WEIGHT;
        }
        if (type == 0) {
            if (selection < SLOW_DOWN_WEIGHT) type = 4;
            else selection -= SLOW_DOWN_WEIGHT;
        }
        if (type == 0) {
            if (selection < SCORE_WEIGHT) type = 5;
            else selection -= SCORE_WEIGHT;
        }
        if (type == 0 && canDropDoubleDamage) {
            if (selection < DOUBLE_DAMAGE_WEIGHT) type = 6;
            else selection -= DOUBLE_DAMAGE_WEIGHT;
        }
        if (type == 0 && canDropTripleDamage) {
            if (selection < TRIPLE_DAMAGE_WEIGHT) type = 8;
            else selection -= TRIPLE_DAMAGE_WEIGHT;
        }
        if (type == 0 && canDropSpeed) {
            if (selection < SPEED_WEIGHT) type = 7;
            else selection -= SPEED_WEIGHT;
        }
        if (type == 0 && canDropAmmo) {
            if (selection < ammoWeight) type = PowerUp.TYPE_AMMO;
            else selection -= ammoWeight;
        }
        if (type == 0 && canDropArmor && selection < ARMOR_WEIGHT) type = PowerUp.TYPE_ARMOR;

        if (type != 0) GamePanel.powerUps.add(PowerUp.drop(type, defeatedEnemy.getX(), defeatedEnemy.getY()));
    }

    /** Чаще выбирает патроны по мере опустошения запаса, сохраняя общую частоту выпадения бонусов. */
    private static int getAmmoDropWeight() {
        int ammo = GamePanel.player.getAmmo();
        if (ammo <= CRITICAL_AMMO) return CRITICAL_AMMO_WEIGHT;
        if (ammo <= LOW_AMMO) return LOW_AMMO_WEIGHT;
        return AMMO_WEIGHT;
    }
}
