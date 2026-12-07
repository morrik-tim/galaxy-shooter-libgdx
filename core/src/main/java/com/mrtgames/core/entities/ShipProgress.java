package com.mrtgames.core.entities;

import com.mrtgames.core.main.GameMode;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Развитие корабля за один забег. Уровень вычисляется из систем, чтобы не расходиться с сохранением. */
public final class ShipProgress {
    public enum SystemType {
        POWER(10, "POWER", "+15% DAMAGE"), VOLLEY(5, "VOLLEY", "+1 SHOT"),
        THRUST(5, "THRUST", "+5% SPEED"), HANDLING(5, "AGILITY", "+10% CONTROL"),
        HULL(10, "HULL", "+20 MAX HP"), ARMOR(5, "ARMOR", "+1 MAX PLATE");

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
    public static final int MAX_LEVEL = 1 + SYSTEMS.stream().mapToInt(s -> s.limit - 1).sum();
    public static final int HIT = 25;

    public record Snapshot(List<Integer> levels, int xp, int hp, boolean single) {
        public Snapshot {
            levels = List.copyOf(levels);
            if (levels.size() != SYSTEMS.size()) throw new IllegalArgumentException();
            int level = 1;
            for (var system : SYSTEMS) {
                int value = levels.get(system.ordinal());
                if (value < 1 || value > system.limit) throw new IllegalArgumentException();
                level += value - 1;
            }
            if (hp < 1 || xp < 0 || xp >= threshold(level) || (level == MAX_LEVEL && xp != 0))
                throw new IllegalArgumentException();
        }

        public int maxHp(GameMode mode) { return capacity(mode, levels.get(SystemType.HULL.ordinal())); }
        public int maxArmor(GameMode mode) { return mode.getMaxArmor() + levels.get(SystemType.ARMOR.ordinal()) - 1; }
    }

    public record Upgrade(SystemType system, int value) {
        public String message() {
            return system.label + "  " + (value - 1) + " > " + value + "   /   " + system.effect;
        }
    }

    private final int[] levels = new int[SYSTEMS.size()];
    private final ArrayDeque<Upgrade> notices = new ArrayDeque<>();
    private int ticks;
    private int level;
    private int xp;
    private int hp;
    private boolean single;
    private GameMode mode;

    public ShipProgress() { reset(GameMode.NORMAL); }

    public void reset(GameMode mode) {
        this.mode = mode;
        Arrays.fill(levels, 1);
        level = 1;
        xp = 0;
        hp = maxHp();
        single = false;
        notices.clear();
        ticks = 0;
    }

    public Snapshot snapshot() {
        return new Snapshot(Arrays.stream(levels).boxed().toList(), xp, hp, single);
    }

    public void restore(GameMode mode, Snapshot saved) {
        reset(mode);
        for (int i = 0; i < levels.length; i++) {
            levels[i] = saved.levels().get(i);
            level += levels[i] - 1;
        }
        hp = saved.hp();
        single = saved.single();
        xp = saved.xp();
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
    public int level() { return level; }
    public int rank(SystemType system) { return levels[system.ordinal()]; }
    public int xp() { return xp; }
    public int required() { return threshold(level); }
    public int hp() { return hp; }
    public int maxHp() { return capacity(mode, rank(SystemType.HULL)); }
    public int maxArmor() { return mode.getMaxArmor() + rank(SystemType.ARMOR) - 1; }
    public void damage() { hp = Math.max(0, hp - HIT); }
    public void repair() { if (hp > 0) hp = Math.min(maxHp(), hp + HIT); }
    public boolean single() { return single; }
    public void toggleFire() { if (mode.hasLimitedAmmo()) single = !single; }
    public Upgrade notice() { return notices.peek(); }

    public void tick() {
        if (!notices.isEmpty() && ++ticks >= 90) {
            notices.remove();
            ticks = 0;
        }
    }

    /** Номер уровня и ключ забега однозначно задают выбор даже после загрузки волны. */
    public void earn(int amount, long seed) {
        if (amount <= 0 || level == MAX_LEVEL) return;
        long total = (long) xp + amount;
        while (level < MAX_LEVEL && total >= required()) {
            total -= required();
            var available = SYSTEMS.stream().filter(s -> rank(s) < s.limit).toList();
            var random = new Random(seed ^ (0x9E3779B97F4A7C15L * level));
            var chosen = available.get(random.nextInt(available.size()));
            notices.add(new Upgrade(chosen, ++levels[chosen.ordinal()]));
            level++;
        }
        xp = level == MAX_LEVEL ? 0 : (int) total;
    }
}
