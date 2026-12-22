package com.mrtgames.core.spawning;

import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.ShipSpec.*;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

/** У каждой волны свой поток случайных чисел. Загрузка и NumPad не сдвигают последовательность. */
public final class CreateNewEnemies {
    private CreateNewEnemies() {}

    private static final Role[] ROLES = Role.values();
    private static final Rarity[] RARITIES = Rarity.values();

    public enum Group { PATROL, SWARM, ELITE, MINIBOSS, DREADNOUGHT, FLAGSHIP }

    public static Group group(int wave) {
        if (wave % 100 == 0) return Group.FLAGSHIP;
        if (wave % 25 == 0) return Group.DREADNOUGHT;
        if (wave % 10 == 0) return Group.MINIBOSS;
        if (wave % 5 == 0) return Group.ELITE;
        return wave % 5 == 4 ? Group.SWARM : Group.PATROL;
    }

    public static void spawnFleet(List<Enemy> enemies, int wave, RivalFleet fleet, long seed) {
        var plan = deployment(wave, fleet, seed);
        for (var spec : plan.ships()) {
            if (spec == plan.reserve()) continue;
            var enemy = new Enemy(spec, wave);
            if (spec.rivalLevel() > 0) {
                enemy.restoreRival(fleet.find(spec.seed()));
                if (spec.seed() == fleet.leader().shipSeed()) enemy.command(plan.reserve());
            }
            enemies.add(enemy);
        }
    }

    public static List<ShipSpec> planFleet(int wave, RivalFleet fleet, long seed) {
        return deployment(wave, fleet, seed).ships();
    }

    /** Резерв входит в бюджет волны. Если командир уничтожен или сбежал, вызов отменяется. */
    private record Deployment(List<ShipSpec> ships, ShipSpec reserve) {}

    private static Deployment deployment(int wave, RivalFleet fleet, long seed) {
        ShipSpec reserve = null;
        Random rng = new Random(seed ^ (0x9E3779B97F4A7C15L * wave));
        var ships = new ArrayList<ShipSpec>();
        Group group = group(wave);
        boolean swarm = group == Group.SWARM;
        int count = 3 + Math.min(6, wave / 4) + (swarm ? 3 : group == Group.PATROL ? 0 : -1);
        for (var officer : fleet.active()) {
            var rival = officer.rival();
            int level = rival.level();
            var mods = EnumSet.of(Mod.ARMOR);
            if (level >= 2) mods.add(Mod.RESIST);
            if (level >= 3) mods.add(Mod.AURA);
            if (level >= 4) mods.add(Mod.SHIELD);
            ships.add(new ShipSpec(ROLES[rival.type()-1], rival.rank(), RARITIES[level],
                    mods, level == 4 ? Boss.MINI : Boss.NONE, level, rival.shipSeed()));
        }
        Boss boss = switch (group) {
            case MINIBOSS -> Boss.MINI;
            case DREADNOUGHT -> Boss.DREADNOUGHT;
            case FLAGSHIP -> Boss.FLAGSHIP;
            default -> Boss.NONE;
        };
        if (boss != Boss.NONE) {
            Role hull = switch (boss) {
                case FLAGSHIP -> Role.CARRIER;
                case DREADNOUGHT -> Role.GUARDIAN;
                default -> wave >= 12 ? Role.TANK : Role.FIGHTER;
            };
            ships.add(roll(rng, hull, 3, boss == Boss.MINI ? Rarity.ELITE : Rarity.LEGENDARY, boss));
        }
        if (fleet.leader() != null && fleet.leader().level() >= 3) {
            // Состав охраны меняется вместе с тактикой командира, размер отряда прежний.
            var escort = switch (fleet.find(fleet.leader().shipSeed()).trait()) {
                case PLATED -> Role.ENGINEER;
                case EVASIVE, HEATED -> Role.INTERCEPTOR;
                case INSULATED -> Role.SUPPORT;
                case GROUNDED -> Role.SUPPRESSOR;
                case INTERCEPT -> Role.GUARDIAN;
                default -> Role.SCOUT;
            };
            ships.add(new ShipSpec(escort,1,Rarity.COMMON,java.util.Set.of(),Boss.NONE,0,rng.nextLong()));
            reserve = ShipSpec.drone(rng.nextLong());
            ships.add(reserve);
        }

        var pool = new ArrayList<Role>();
        Role debut = null;
        for (Role role : ROLES) {
            if (wave >= role.unlock) pool.add(role);
            if (wave == role.unlock) debut = role;
        }
        // Ограничиваем суммарное число усилений и тяжёлых корпусов в обычной группе.
        int budget = Math.min(14, wave / 3);
        // В Hardcore первый истребитель появляется отдельно, а в первом рое их максимум два.
        // Остальные места занимают разведчики. Соперники Nemesis приходят своим составом.
        int fighterLimit = GamePanel.isHardcoreRun() && wave <= 4 ? Math.max(0, wave - 2) : Integer.MAX_VALUE;
        int fighters = 0;
        int heavy = 0;
        int initial = ships.size();
        boolean eliteWing = WaveEvent.at(wave, seed) == WaveEvent.ELITE;
        int total = Math.max(count, initial + (eliteWing ? 2 : 1));
        for (int i = initial; i < total; i++) {
            Role role = i == initial && debut != null ? debut : pool.get(rng.nextInt(pool.size()));
            if (role == Role.FIGHTER && ++fighters == fighterLimit) pool.remove(Role.FIGHTER);
            if (role.radius >= 20 && (swarm || heavy >= 2) && role != debut) role = Role.SCOUT;
            if (role.radius >= 20) heavy++;
            if (role == Role.SUPPORT || role == Role.GUARDIAN || role == Role.CARRIER
                    || role == Role.ENGINEER || role == Role.SNIPER || role == Role.SUPPRESSOR) pool.remove(role);
            int rank = swarm || wave < 3 ? 1 : 1 + rng.nextInt(wave < 10 ? 2 : 3);
            int rarity = 0;
            if (eliteWing && i < initial + 2) rarity = 3;
            else if (i == initial && group == Group.ELITE) rarity = 3;
            else while (rarity < Math.min(budget, 4) && rng.nextDouble() < 0.28 + 0.28 * wave / (wave + 30.0)) rarity++;
            budget = Math.max(0, budget - rarity);
            ships.add(roll(rng, role, rank, RARITIES[rarity], Boss.NONE));
        }
        // Генерируем сопровождение последним, чтобы ширина не меняла уже выбранных боссов и пилотов.
        int extra = escortCount(wave, count, boss);
        for (int i = 0; i < extra; i++) {
            Role role = swarm || i % 2 == 0 ? Role.SCOUT : Role.FIGHTER;
            ships.add(new ShipSpec(role, 1, Rarity.COMMON, java.util.Set.of(), Boss.NONE, 0, rng.nextLong()));
        }
        return new Deployment(ships, reserve);
    }

    private static int escortCount(int wave, int count, Boss boss) {
        // Сохраняем учебные волны. На широком поле даём место для манёвра и появления дронов.
        double width = (double) GamePanel.fieldWidth() / GamePanel.WIDTH;
        double growth = Math.min(0.5, (width - 1) * 0.20);
        int limit = boss == Boss.NONE ? 5 : 2;
        return Math.min(Math.min(limit, Math.max(0, wave - 4)), (int) Math.round(count * growth));
    }

    private static ShipSpec roll(Random rng, Role role, int rank, Rarity rarity, Boss boss) {
        // Обычному кораблю не требуется список модификаторов. Число вызовов генератора не меняется.
        if (rarity == Rarity.COMMON) return new ShipSpec(role,rank,rarity,java.util.Set.of(),boss,0,rng.nextLong());
        var options = new ArrayList<>(EnumSet.allOf(Mod.class));
        if (role == Role.SPLITTER || role == Role.CARRIER || boss != Boss.NONE) options.remove(Mod.SPLIT);
        if (role == Role.INTERCEPTOR || role == Role.BERSERKER) options.remove(Mod.HASTE);
        if (role == Role.PHANTOM || role == Role.SNIPER || boss != Boss.NONE) options.remove(Mod.BLINK);
        if (role == Role.SUPPORT || boss != Boss.NONE) options.remove(Mod.REGEN);
        var mods = EnumSet.noneOf(Mod.class);
        while (mods.size() < rarity.ordinal()) {
            Mod mod = options.remove(rng.nextInt(options.size()));
            mods.add(mod);
            if (mod == Mod.BLINK) options.remove(Mod.HASTE);
            if (mod == Mod.HASTE) options.remove(Mod.BLINK);
        }
        return new ShipSpec(role, rank, rarity, mods, boss, 0, rng.nextLong());
    }
}
