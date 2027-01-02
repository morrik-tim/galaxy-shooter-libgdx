package com.mrtgames.core.entities.player.progression;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.coop.GameMode;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Развитие корабля за один забег. Уровень вычисляется из систем, чтобы не расходиться с сохранением. */
public final class ShipProgress {
    public enum SystemType {
        POWER(10, "shipprogress.power", "shipprogress.15_damage"), VOLLEY(5, "shipprogress.volley", "shipprogress.1_shot"),
        THRUST(5, "shipprogress.thrust", "shipprogress.5_speed"), HANDLING(5, "shipprogress.agility", "shipprogress.10_control"),
        HULL(10, "shipprogress.hull", "shipprogress.20_max_hp"), ARMOR(5, "shipprogress.armor", "shipprogress.1_max_plate");

        public final int limit;
        public final String label;
        public final String effect;

        SystemType(int limit, String label, String effect) {
            this.limit = limit;
            this.label = label;
            this.effect = effect;
        }
    }

    public static final List<SystemType> SYSTEMS = List.of(SystemType.values());
    public static final int LEVELS_PER_MARK = 1 + SYSTEMS.stream().mapToInt(s -> s.limit - 1).sum();
    public static final int HIT = 25;

    public record Snapshot(List<Integer> levels, int xp, int hp, boolean single, List<Evolution.Hull> history,
                           List<Integer> perks, int kills, int bosses, int breachThroughWave, int scars, Loadout loadout, RunStats.Snapshot stats, int pending, int elite) {
        public Snapshot(List<Integer> levels, int xp, int hp, boolean single, List<Evolution.Hull> history,
                        List<Integer> perks, int kills, int bosses, int breachThroughWave, int scars) {
            this(levels, xp, hp, single, history, perks, kills, bosses, breachThroughWave, scars, Loadout.STOCK, RunStats.EMPTY, 0, 0);
        }
        public Snapshot(List<Integer> levels, int xp, int hp, boolean single, List<Evolution.Hull> history, List<Integer> perks) {
            this(levels, xp, hp, single, history, perks, 0, 0, 0, 0);
        }
        public Snapshot(List<Integer> levels, int xp, int hp, boolean single, List<Evolution.Hull> history) {
            this(levels, xp, hp, single, history, java.util.Collections.nCopies(Perk.ALL.size(), 0));
        }
        public Snapshot(List<Integer> levels, int xp, int hp, boolean single) {
            this(levels, xp, hp, single, List.of());
        }
        public Snapshot {
            if (pending < 0 || pending > 10000 || elite < 0 || elite > pending) throw new IllegalArgumentException("Число наград");
            java.util.Objects.requireNonNull(loadout);
            java.util.Objects.requireNonNull(stats);
            if (breachThroughWave < 0 || scars < 0 || scars > MAX_SCARS) throw new IllegalArgumentException("Повреждение корпуса");
            if (bosses < 0 || kills < bosses) throw new IllegalArgumentException("Некорректная статистика побед");
            history = List.copyOf(history);
            perks = List.copyOf(perks);
            if (perks.size() != Perk.ALL.size() || perks.stream().anyMatch(v -> v < 0 || v > Perk.LIMIT))
                throw new IllegalArgumentException("Некорректный уровень бонуса");
            levels = List.copyOf(levels);
            if (levels.size() != SYSTEMS.size()) throw new IllegalArgumentException();
            int level = 1;
            for (var system : SYSTEMS) {
                int value = levels.get(system.ordinal());
                if (value < 1 || value > system.limit) throw new IllegalArgumentException();
                level += value - 1;
            }
            if (hp < 1 || xp < 0 || (level < LEVELS_PER_MARK && xp >= threshold(level)))
                throw new IllegalArgumentException();
        }

        public int maxHp(GameMode mode) { return new Evolution(history).hp(capacity(mode, levels.get(SystemType.HULL.ordinal()))); }
        public int maxArmor(GameMode mode) { return new Evolution(history).armor(mode.getMaxArmor() + levels.get(SystemType.ARMOR.ordinal()) - 1); }
    }

    public record Upgrade(SystemType system, int value, boolean evolved) {
        public String message() {
            return tr(system.label) + "  " + (value - 1) + " > " + value + "   /   " + (evolved ? switch (system) {
                case VOLLEY -> tr("shipprogress.fire_rate");
                case HULL -> tr("shipprogress.max_hp");
                case ARMOR -> tr("shipprogress.max_armor");
                case HANDLING -> tr("shipprogress.control");
                case THRUST -> tr("shipprogress.speed");
                case POWER -> tr("shipprogress.damage");
            } : tr(system.effect));
        }
    }

    private final int[] levels = new int[SYSTEMS.size()];
    private final ArrayDeque<Upgrade> notices = new ArrayDeque<>();
    private final int[] perks = new int[Perk.ALL.size()];

    public int perk(Perk perk) { return perks[perk.ordinal()]; }

    /** Условия проверяются по собранным рангам без прибавки за корпус. */
    public int synergy(Perk a, Perk b) {
        int base = Math.min(perk(a), perk(b));
        if (base < 2) return 0;
        if (base == 2) return 1;
        return evolution.supports(a) || evolution.supports(b) ? 3 : 2;
    }

    public int synergy(Perk a, Perk b, Perk c) {
        int base = Math.min(Math.min(perk(a), perk(b)), perk(c));
        if (base < 2) return 0;
        if (base == 2) return 1;
        return evolution.supports(a) || evolution.supports(b) || evolution.supports(c) ? 3 : 2;
    }

    public int effectivePerk(Perk perk) {
        int rank = perk(perk);
        return rank + evolution.link(perk, rank);
    }

    /** Следы попаданий остаются до конца забега. Утечку можно устранить ремонтом. */
    private static final int MAX_SCARS = 3;
    private int scars;
    private int breachThroughWave;
    private int leakTicks;
    public int scars() { return scars; }
    public int breachThroughWave() { return breachThroughWave; }
    public void breach(int wave) {
        if (hp > 0 && breachThroughWave == 0) {
            breachThroughWave = (int) Math.min(Integer.MAX_VALUE, Math.max(1L, wave) + 1);
            leakTicks = 0;
        }
    }
    public void sealBreach() {
        breachThroughWave = 0;
        leakTicks = 0;
    }
    private int currentWave = 1;
    public void beginWave(int wave) {
        currentWave = wave;
        if (wave > breachThroughWave) sealBreach();
        leakTicks = 0;
    }

    public boolean upgrade(Perk perk) {
        if (perk(perk) >= Perk.LIMIT) return false;
        perks[perk.ordinal()]++;
        return true;
    }

    public int repairFromScrap() {
        int before = hp;
        // Обломки события доступны ещё до первого Salvage. С перком ремонт даёт 5/10/15.
        heal(Math.max(3, 5 * effectivePerk(Perk.SALVAGE)));
        return hp - before;
    }

    private int pending, elite;
    public boolean eliteChoice() { return elite > 0; }
    public int pending() { return pending; }
    public boolean awaitingPart() {
        // Приоритет эволюции нужен только при полном опыте. Сам уровень 35 не блокирует награду.
        return pending > 0 && !ready();
    }
    public void choosePart(Loadout choice) {
        if (pending <= 0) throw new IllegalStateException("Нет награды");
        equip(choice);
        pending--;
        if (elite > 0) elite--;
    }
    private final RunStats stats = new RunStats();
    public RunStats stats() { return stats; }
    private Loadout loadout = Loadout.STOCK;
    public Loadout active() { return loadout.active(); }

    /** Для крыльев специализация открывается на поколение позже самих пушек. */
    public Loadout.Part roundFor(Loadout.Slot mount) {
        if (mount == null || (mount != Loadout.Slot.NOSE && evolution.mark() < 3)) return Loadout.Part.STOCK;
        return active().ammo(mount);
    }
    public void damageModule(Loadout.Slot slot) { loadout = loadout.damage(slot); }
    public Loadout loadout() { return loadout; }
    public void equip(Loadout value) {
        stats.refit(currentWave, level(), loadout, java.util.Objects.requireNonNull(value));
        loadout = value;
    }

    private Evolution evolution;
    private int ticks;
    private int level;
    private int xp;
    private int hp;
    private int kills;
    private int bosses;
    public int kills() { return kills; }
    public int bosses() { return bosses; }
    private boolean single;
    private GameMode mode;

    public ShipProgress() { reset(GameMode.NORMAL); }

    public void reset(GameMode mode) {
        this.mode = mode;
        currentWave = 1;
        loadout = Loadout.STOCK;
        stats.restore(RunStats.EMPTY);
        pending = elite = 0;
        kills = bosses = scars = 0;
        sealBreach();
        Arrays.fill(perks, 0);
        evolution = new Evolution(List.of());
        Arrays.fill(levels, 1);
        level = 1;
        xp = 0;
        hp = maxHp();
        single = false;
        notices.clear();
        ticks = 0;
    }

    public Snapshot snapshot() {
        return new Snapshot(Arrays.stream(levels).boxed().toList(), xp, hp, single, evolution.history(),
                Arrays.stream(perks).boxed().toList(), kills, bosses, breachThroughWave, scars, loadout, stats.snapshot(), pending, elite);
    }

    public void restore(GameMode mode, Snapshot saved) {
        reset(mode);
        for (int i = 0; i < levels.length; i++) {
            levels[i] = saved.levels().get(i);
            level += levels[i] - 1;
        }
        evolution = new Evolution(saved.history());
        for (int i = 0; i < perks.length; i++) perks[i] = saved.perks().get(i);
        hp = saved.hp();
        single = mode.hasLimitedAmmo() && saved.single();
        xp = saved.xp();
        kills = saved.kills();
        bosses = saved.bosses();
        breachThroughWave = saved.breachThroughWave();
        scars = saved.scars();
        loadout = saved.loadout();
        stats.restore(saved.stats());
        pending = saved.pending();
        elite = saved.elite();
    }

    // Старые бонусные жизни сохраняем, поднимая вместимость корпуса при необходимости.
    public static Snapshot legacy(GameMode mode, int lives) {
        if (lives < 1 || lives > 10) throw new IllegalArgumentException();
        var progress = new ShipProgress();
        progress.reset(mode);
        progress.hp = lives * HIT;
        while (progress.hp > progress.maxHp()) progress.levels[SystemType.HULL.ordinal()]++;
        return progress.snapshot();
    }

    private static int capacity(GameMode mode, int hull) {
        return (mode.getStartingLives() + 1) * HIT + 20 * (hull - 1);
    }

    private static int threshold(int level) { return 20 + (level - 1) * 10; }
    public int level() { return level + LEVELS_PER_MARK * (evolution.mark() - 1); }
    /** Размер растёт вместе с прогрессией, но сохраняет существующий предел корпуса. */
    public double bodySize() {
        return sizeAt(evolution,level());
    }
    public double previewSize(Evolution next) { return sizeAt(next,level()+1); }
    private static double sizeAt(Evolution model,int level) {
        return Math.min(Evolution.MAX_SIZE,model.size()+Math.max(0,level-1)*.003);
    }
    public double bodyHitbox() { return bodySize()*evolution.hitbox()/evolution.size(); }
    public Evolution evolution() { return evolution; }
    public int xpToEvolution() {
        int remaining = -xp;
        for (int i = level; i <= LEVELS_PER_MARK; i++) remaining += threshold(i);
        return Math.max(0, remaining);
    }

    public int previewHp(Evolution next) { return next.hp(capacity(mode, 1)); }
    public int previewArmor(Evolution next) { return next.armor(mode.getMaxArmor()); }

    public boolean ready() { return level == LEVELS_PER_MARK && xp >= required(); }

    /** Переход расходует опыт ровно одного уровня. Повреждения остаются, лишний опыт переносится. */
    public void evolve(Evolution.Hull choice, long seed) {
        if (!ready() || !evolution.choices(seed).contains(choice)) throw new IllegalStateException();
        int remaining = xp - required();
        evolution = evolution.with(choice);
        Arrays.fill(levels, 1);
        hp = Math.min(hp, maxHp());
        level = 1;
        xp = 0;
        ticks = 0;
        notices.clear();
        earn(remaining, seed);
    }

    public int upgrades(SystemType type) {
        return (evolution.mark() - 1) * (type.limit - 1) + rank(type) - 1;
    }

    /** Прямое повышение системы только для Lab debug-режима. */
    public boolean debugUpgrade(SystemType system) {
        if (system == null || rank(system) >= system.limit || ready()) return false;
        int next = ++levels[system.ordinal()];
        level = Math.min(LEVELS_PER_MARK, level + 1);
        hp = Math.min(hp, maxHp());
        notices.add(new Upgrade(system, next, evolution.mark() > 1));
        return true;
    }

    public void onKill(boolean boss) {
        if (kills < Integer.MAX_VALUE) kills++;
        if (boss && pending < 10000) {
            pending++;
            elite++;
        }
        if (boss && bosses < Integer.MAX_VALUE) bosses++;
        int drain = evolution.hasAbility(Evolution.Hull.REAPER) && hp * 2 < maxHp() ? 2 : 0;
        if (boss && evolution.mastered(Evolution.Hull.REAPER)) drain += Math.max(1, maxHp()/10);
        heal(drain + evolution.count(Evolution.Hull.REAPER) + (kills % 4 == 0 ? active().repairPulse() : 0));
    }
    public int rank(SystemType system) { return levels[system.ordinal()]; }
    public int xp() { return xp; }
    public int required() { return threshold(level); }
    public void revive() {
        if (hp > 0) return;
        hp = maxHp();
        sealBreach();
        loadout = loadout.repaired();
    }

    public int hp() { return hp; }
    public void rescue() {
        if (hp > 0) return;
        hp = Math.max(1, (maxHp() + 3) / 4);
        sealBreach();
        loadout = loadout.repaired();
    }
    public int maxHp() { return evolution.hp(capacity(mode, rank(SystemType.HULL))); }
    public int maxArmor() { return evolution.armor(mode.getMaxArmor() + rank(SystemType.ARMOR) - 1); }
    public void damage() {
        damageHull(HIT);
    }

    public void lightShot() { damageHull(evolution.mastered(Evolution.Hull.FORTRESS) ? 5 : 10); }

    private void damageHull(int base) {
        int loss = evolution.hasAbility(Evolution.Hull.FORTRESS) ? base * 4 / 5 : base;
        stats.add(RunStats.Key.TAKEN, Math.min(hp, loss));
        hp = Math.max(0, hp - loss);
        scars = Math.min(MAX_SCARS, scars + 1);
    }
    public void repair() { loadout = loadout.repaired(); heal(HIT + 4 * loadout.tier(Loadout.SetName.BASTION)); }
    private void heal(int amount) {
        if (hp <= 0 || amount <= 0) return;
        int restored = Math.min(maxHp() - hp, amount);
        hp += restored;
        stats.add(RunStats.Key.REPAIRED, restored);
    }
    public boolean single() { return single; }
    public void toggleFire() { if (mode.hasLimitedAmmo()) single = !single; }
    public Upgrade notice() { return notices.peek(); }

    public void tick() {
        // Утечка оставляет шанс добраться до ремонта даже с одной единицей корпуса.
        if (breachThroughWave > 0 && hp > 1 && ++leakTicks >= 120) {
            stats.add(RunStats.Key.TAKEN, 1);
            hp--;
            leakTicks = 0;
        }
        if (!notices.isEmpty() && ++ticks >= 90) {
            notices.remove();
            ticks = 0;
        }
    }

    /** Номер уровня и ключ забега однозначно задают выбор даже после загрузки волны. */
    public void earn(int amount, long seed) {
        if (amount <= 0) return;
        long total = (long) xp + amount;
        while (level < LEVELS_PER_MARK && total >= required()) {
            total -= required();
            var available = SYSTEMS.stream().filter(s -> rank(s) < s.limit).toList();
            var random = new Random(seed ^ (0x9E3779B97F4A7C15L * level()));
            var chosen = available.get(random.nextInt(available.size()));
            notices.add(new Upgrade(chosen, ++levels[chosen.ordinal()], evolution.mark() > 1));
            level++;
            if (pending < 10000 && level() % 5 == 0) pending++;
        }
        xp = (int) Math.min(Integer.MAX_VALUE, total);
    }
}
