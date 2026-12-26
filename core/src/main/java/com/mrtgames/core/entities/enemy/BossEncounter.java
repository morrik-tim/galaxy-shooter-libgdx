package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Бой идёт по тактам симуляции. Ключ корабля задаёт порядок фаз и пороги переходов. */
public final class BossEncounter {
    public enum Move { RUSH, NOVA, HANGAR, GRAVITY, BARRIER, OVERDRIVE }
    public enum Part { MISS, CORE, ENGINE, REACTOR, SHIELD, TURRET, HANGAR }
    public record Phase(int startPercent, Move move) {}

    public static final int WARNING = 60;
    public static final int NOVA_RADIUS = 108;
    public static final int GRAVITY_RADIUS = 160;
    private final List<Phase> phases;
    private final Move signature;
    private final int moduleHp;
    private int projector, turret, hangar;
    private int engine, reactor, phase, clock;
    private int engineBurst, reactorBurst;
    private double angle;

    BossEncounter(ShipSpec spec, int hp) {
        signature = switch (spec.boss()) {
            case MINI -> Move.RUSH;
            case DREADNOUGHT -> Move.NOVA;
            case FLAGSHIP -> Move.HANGAR;
            default -> throw new IllegalArgumentException();
        };
        engine = reactor = moduleHp = Math.max(100, hp * 15);
        projector = moduleHp;
        if (signature == Move.NOVA) turret = moduleHp;
        if (signature == Move.HANGAR) hangar = moduleHp;
        var random = new Random(spec.seed() ^ 0x70a7d38b46c9e315L);
        var pool = new ArrayList<>(List.of(Move.GRAVITY, Move.BARRIER, Move.OVERDRIVE));
        Collections.shuffle(pool, random);
        int count = spec.boss().ordinal() + 1;
        var plan = new ArrayList<Phase>();
        plan.add(new Phase(100, signature));
        for (int i = 1; i < count; i++) {
            plan.add(new Phase(100 - 100 * i / count + random.nextInt(11) - 5, pool.get(i - 1)));
        }
        phases = List.copyOf(plan);
    }

    public List<Phase> phases() { return phases; }
    public int phase() { return phase; }
    int burst(boolean left) { return left ? engineBurst : reactorBurst; }
    public int clock() { return clock; }
    public double angle() { return angle; }
    public double engine() { return (double) engine / moduleHp; }
    public double reactor() { return (double) reactor / moduleHp; }
    public Move move() { return phases.get(phase).move(); }
    public double projector() { return projector/(double)moduleHp; }
    public double turret() { return turret/(double)moduleHp; }
    public double hangar() { return hangar/(double)moduleHp; }
    public boolean signatureEnabled() {
        return reactor > 0 && switch (signature) {
            case NOVA -> turret > 0;
            case HANGAR -> hangar > 0;
            case RUSH -> engine > 0;
            default -> true;
        };
    }
    public boolean enabled() { return switch (move()) {
            case BARRIER -> projector > 0;
            case OVERDRIVE -> engine > 0;
            case GRAVITY -> reactor > 0;
            default -> signatureEnabled();
        }; }
    /** После завершения атаки ядро открыто на 0,75 секунды. */
    public boolean exposed() {
        int end = WARNING + duration();
        return clock > end && clock <= end + 45;
    }

    public boolean warning() { return enabled() && clock > 0 && clock <= WARNING; }
    public boolean active() {
        return enabled() && clock > WARNING && clock <= WARNING + duration();
    }

    private int duration() {
        return switch (move()) {
            case RUSH -> 32;
            case NOVA, HANGAR, BARRIER -> 14;
            case GRAVITY, OVERDRIVE -> 90;
        };
    }

    /** Даже при очень сильном попадании новая фаза начинает с полного предупреждения. */
    boolean tick(double remaining, double direction) {
        if (engineBurst > 0) engineBurst--;
        if (reactorBurst > 0) reactorBurst--;
        while (phase + 1 < phases.size() && remaining * 100 <= phases.get(phase + 1).startPercent()) {
            phase++;
            clock = 0;
        }
        if (++clock > 240 - phase * 15 + (reactor == 0 ? 90 : 0)) clock = 1;
        if (clock == 1) angle = direction;
        return enabled() && clock == WARNING + 1;
    }

    double movement() {
        double factor = engine == 0 ? .60 : 1;
        if (warning() && (move() == Move.RUSH || move() == Move.NOVA)) return 0;
        if (active() && move() == Move.RUSH) return factor * 4.5;
        if (active() && move() == Move.OVERDRIVE) return factor * 2.1;
        return factor;
    }

    /** Координаты относительно центра, в долях радиуса. Отломившиеся секции пропускают снаряды. */
    public Part contact(double x, double y, double radius) {
        if (Math.hypot(Math.abs(x) - .70, y) <= .30 + radius) {
            if (x < 0 && engine > 0) return Part.ENGINE;
            if (x > 0 && reactor > 0) return Part.REACTOR;
        }
        if (projector > 0 && Math.hypot(x, y+.55) <= .16 + radius) return Part.SHIELD;
        if (Math.hypot(x,y-.55) <= .16 + radius) {
            if (turret > 0) return Part.TURRET;
            if (hangar > 0) return Part.HANGAR;
        }
        return Math.hypot(x / (.49 + radius), y / (.79 + radius)) <= 1 ? Part.CORE : Part.MISS;
    }

    void damage(Part part, int amount) {
        if (part == Part.SHIELD) projector = Math.max(0,projector-amount);
        if (part == Part.TURRET) turret = Math.max(0,turret-amount);
        if (part == Part.HANGAR) hangar = Math.max(0,hangar-amount);
        if (part == Part.ENGINE && engine > 0) {
            engine = Math.max(0, engine - amount);
            if (engine == 0) engineBurst = 22;
        }
        if (part == Part.REACTOR && reactor > 0) {
            reactor = Math.max(0, reactor - amount);
            if (reactor == 0) reactorBurst = 22;
        }
    }
}
