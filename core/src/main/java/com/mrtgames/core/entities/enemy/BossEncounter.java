package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Бой идёт по тактам симуляции. Ключ корабля задаёт порядок фаз и пороги переходов. */
public final class BossEncounter {
    public enum Move { RUSH, NOVA, HANGAR, GRAVITY, BARRIER, OVERDRIVE }
    public enum Part {
        MISS, CORE, ENGINE(-.70, 0, .30), REACTOR(.70, 0, .30),
        SHIELD(0, -.55, .16), TURRET(0, .55, .16), HANGAR(0, .55, .16);

        final double x, y, radius;
        Part() { this(0, 0, 0); }
        Part(double x, double y, double radius) {
            this.x = x;
            this.y = y;
            this.radius = radius;
        }
    }
    static final List<Part> MODULES = List.of(Part.ENGINE, Part.REACTOR, Part.SHIELD, Part.TURRET, Part.HANGAR);
    public record Phase(int startPercent, Move move) {}

    public static final int WARNING = 60;
    public static final int NOVA_RADIUS = 108;
    public static final int GRAVITY_RADIUS = 160;
    private final List<Phase> phases;
    private final Move signature;
    private final int moduleHp;
    private final int[] hp = new int[Part.values().length];
    private final int[] bursts = new int[hp.length];
    private int phase, clock, noticeTicks;
    private Part lastHit;
    private double angle;

    BossEncounter(ShipSpec spec, int hp) {
        signature = switch (spec.boss()) {
            case MINI -> Move.RUSH;
            case DREADNOUGHT -> Move.NOVA;
            case FLAGSHIP -> Move.HANGAR;
            default -> throw new IllegalArgumentException();
        };
        moduleHp = Math.max(100, hp * 15);
        this.hp[Part.ENGINE.ordinal()] = this.hp[Part.REACTOR.ordinal()] = moduleHp;
        this.hp[Part.SHIELD.ordinal()] = moduleHp;
        if (signature == Move.NOVA) this.hp[Part.TURRET.ordinal()] = moduleHp;
        if (signature == Move.HANGAR) this.hp[Part.HANGAR.ordinal()] = moduleHp;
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
    int burst(Part part) { return bursts[part.ordinal()]; }
    Part recentHit() { return noticeTicks > 0 ? lastHit : null; }
    public double integrity(Part part) { return hp[part.ordinal()] / (double) moduleHp; }
    private boolean online(Part part) { return hp[part.ordinal()] > 0; }

    /** На половине прочности мощность падает, разрушенный узел больше не работает. */
    int droneCount() { return hangar() == 0 ? 0 : hangar() <= .5 ? 2 : 3; }
    int barrierCharges() { return projector() == 0 ? 0 : projector() <= .5 ? 1 : 3; }
    public int volleySize() {
        if (reactor() == 0) return 0;
        return switch (signature) {
            case NOVA -> turret() == 0 ? 0 : turret() <= .5 ? 3 : 5;
            case HANGAR -> 7;
            default -> 3;
        };
    }
    public int clock() { return clock; }
    public double angle() { return angle; }
    public double engine() { return integrity(Part.ENGINE); }
    public double reactor() { return integrity(Part.REACTOR); }
    public Move move() { return phases.get(phase).move(); }
    public double projector() { return integrity(Part.SHIELD); }
    public double turret() { return integrity(Part.TURRET); }
    public double hangar() { return integrity(Part.HANGAR); }
    public boolean signatureEnabled() {
        return online(Part.REACTOR) && switch (signature) {
            case NOVA -> online(Part.TURRET);
            case HANGAR -> online(Part.HANGAR);
            case RUSH -> online(Part.ENGINE);
            default -> true;
        };
    }
    public boolean enabled() { return switch (move()) {
            case BARRIER -> online(Part.SHIELD);
            case OVERDRIVE -> online(Part.ENGINE);
            case GRAVITY -> online(Part.REACTOR);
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
        if (noticeTicks > 0) noticeTicks--;
        for (int i = 0; i < bursts.length; i++) if (bursts[i] > 0) bursts[i]--;
        while (phase + 1 < phases.size() && remaining * 100 <= phases.get(phase + 1).startPercent()) {
            phase++;
            clock = 0;
        }
        if (++clock > 240 - phase * 15 + (reactor() == 0 ? 90 : reactor() <= .5 ? 45 : 0)) clock = 1;
        if (clock == 1) angle = direction;
        return enabled() && clock == WARNING + 1;
    }

    double movement() {
        double factor = engine() == 0 ? .60 : engine() <= .5 ? .80 : 1;
        if (warning() && (move() == Move.RUSH || move() == Move.NOVA)) return 0;
        if (active() && move() == Move.RUSH) return factor * 4.5;
        if (active() && move() == Move.OVERDRIVE) return factor * 2.1;
        return factor;
    }

    /** Координаты относительно центра, в долях радиуса. Отломившиеся секции пропускают снаряды. */
    public Part contact(double x, double y, double radius) {
        for (int i = 0; i < MODULES.size(); i++) {
            Part part = MODULES.get(i);
            if (!online(part)) continue;
            double dx = x - part.x, dy = y - part.y, limit = radius + part.radius;
            if (dx * dx + dy * dy <= limit * limit) return part;
        }
        return Math.hypot(x / (.49 + radius), y / (.79 + radius)) <= 1 ? Part.CORE : Part.MISS;
    }

    void damage(Part part, int amount) {
        if (amount <= 0 || !online(part)) return;
        int i = part.ordinal();
        hp[i] = Math.max(0, hp[i] - amount);
        if (hp[i] == 0) bursts[i] = 22;
        lastHit = part;
        noticeTicks = 60;
    }
}
