package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Бой идёт по тактам симуляции. Ключ корабля задаёт порядок фаз и пороги переходов. */
public final class BossEncounter {
    public enum Move { RUSH, NOVA, HANGAR, GRAVITY, BARRIER, OVERDRIVE, PINPOINT, RING_FIRE, CROSSFIRE }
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
    private Move current;
    private boolean alternate;
    private int comboStep;
    private boolean enraged;
    private int weakIndex = -1;
    private int criticalTicks;
    public boolean enraged() { return enraged; }
    public boolean criticalFlash() { return criticalTicks > 0; }

    /** Метка не перескакивает на соседнюю секцию в середине залпа. */
    public Part weakPoint() {
        if (weakIndex < 0 || !(warning() || active())) return Part.MISS;
        Part part = MODULES.get(weakIndex);
        return online(part) ? part : Part.MISS;
    }

    private void rotateWeakPoint() {
        for (int i = 0; i < MODULES.size(); i++) {
            weakIndex = (weakIndex + 1) % MODULES.size();
            if (online(MODULES.get(weakIndex))) return;
        }
    }

    void criticalHit() {
        criticalTicks = 16;
        com.mrtgames.core.audio.Sfx.CRITICAL.play();
    }
    private static final int OPEN_TICKS = 45;
    private int interrupted;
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
        current = signature;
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
        if (current == Move.CROSSFIRE) return hangar() <= .5 ? 4 : 6;
        return switch (signature) {
            case NOVA -> turret() == 0 ? 0 : turret() <= .5 ? 3 : 5;
            case HANGAR -> 7;
            default -> 3;
        };
    }
    /** Одна геометрия для предупреждения и фактического залпа. */
    public double shotOffset(int index, int count) {
        return switch (current) {
            case PINPOINT -> Math.toRadians(5 * (index - 1));
            case RING_FIRE -> 2 * Math.PI * index / count;
            case CROSSFIRE -> {
                int half = count / 2;
                yield Math.toRadians((index < half ? -1 : 1) * (15 + 12 * (index % half)));
            }
            default -> Math.toRadians(13 * (index - count / 2));
        };
    }

    public int clock() { return clock; }
    public double angle() { return angle; }
    public double engine() { return integrity(Part.ENGINE); }
    public double reactor() { return integrity(Part.REACTOR); }
    public Move move() { return current; }
    public int comboStep() { return comboStep; }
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
    private boolean available(Move move) {
        return switch (move) {
            case BARRIER -> online(Part.SHIELD);
            case OVERDRIVE -> online(Part.ENGINE);
            case GRAVITY -> online(Part.REACTOR);
            default -> signatureEnabled();
        };
    }

    /** Сначала пробуем штатный приём фазы. В резерве только независимые исправные системы. */
    private Move selectMove() {
        Move planned = phases.get(phase).move();
        // Первый цикл показывает приём фазы. В следующем класс использует своё оружие.
        if (available(planned)) {
            if (!alternate || !signatureEnabled()) return planned;
            return switch (signature) {
                case RUSH -> Move.PINPOINT;
                case NOVA -> Move.RING_FIRE;
                case HANGAR -> Move.CROSSFIRE;
                default -> throw new IllegalStateException();
            };
        }
        Move reserve = switch (planned) {
            case RUSH, BARRIER, PINPOINT -> Move.GRAVITY;
            case NOVA, GRAVITY, RING_FIRE -> Move.OVERDRIVE;
            case HANGAR, OVERDRIVE, CROSSFIRE -> Move.BARRIER;
        };
        if (available(reserve)) return reserve;
        if (online(Part.REACTOR)) return Move.GRAVITY;
        if (online(Part.SHIELD)) return Move.BARRIER;
        if (online(Part.ENGINE)) return Move.OVERDRIVE;
        return planned; // Без рабочих систем остаётся только инерционное движение.
    }

    public boolean enabled() { return interrupted == 0 && available(current); }

    /** При срыве атаки игрок получает то же окно уязвимости, что и после её завершения. */
    public boolean exposed() {
        int end = WARNING + duration();
        return interrupted > 0 || (clock > end && clock <= end + OPEN_TICKS);
    }

    public boolean warning() { return enabled() && clock > 0 && clock <= WARNING; }
    public boolean active() {
        return enabled() && clock > WARNING && clock <= WARNING + duration();
    }

    private int duration() {
        return switch (move()) {
            case RUSH -> 32;
            case NOVA, HANGAR, BARRIER, PINPOINT, RING_FIRE, CROSSFIRE -> 14;
            case GRAVITY, OVERDRIVE -> 90;
        };
    }

    /** Даже при очень сильном попадании новая фаза начинает с полного предупреждения. */
    boolean tick(double remaining, double direction) {
        if (criticalTicks > 0) criticalTicks--;
        if (!enraged && remaining <= .25) {
            enraged = true;
            com.mrtgames.core.audio.Sfx.RAGE.play();
        }
        if (noticeTicks > 0) noticeTicks--;
        for (int i = 0; i < bursts.length; i++) if (bursts[i] > 0) bursts[i]--;
        while (phase + 1 < phases.size() && remaining * 100 <= phases.get(phase + 1).startPercent()) {
            phase++;
            alternate = false;
            comboStep = 0;
            clock = 0;
        }
        if (interrupted > 0 && --interrupted > 0) return false;
        // Во второй и последующих фазах сближаем два приёма, сохраняя окно контратаки.
        // Каждый удар проходит через clock == 1, чтобы заново навести орудия и показать лучи.
        int recovery = 240 - phase * 15 + (reactor() == 0 ? 90 : reactor() <= .5 ? 45 : 0);
        int openEnd = WARNING + duration() + OPEN_TICKS;
        // Ярость сокращает только паузу, не предупреждение и не уязвимость ядра.
        if (enraged) recovery = Math.max(openEnd, recovery - 30);
        boolean followUp = comboStep == 1 && clock == openEnd;
        if (followUp || clock >= recovery) clock = 0;
        if (++clock == 1) {
            current = selectMove();
            comboStep = 0;
            if (followUp) comboStep = 2;
            else if (phase > 0 && !alternate && current == phases.get(phase).move() && signatureEnabled())
                comboStep = 1;
            alternate = !alternate;
            angle = direction;
            if (!available(current)) clock = 0;
            else {
                rotateWeakPoint();
                if (comboStep == 2) com.mrtgames.core.audio.Sfx.FOLLOWUP.play();
                else com.mrtgames.core.audio.Sfx.TELEGRAPH.play();
            }
        } else if (clock > openEnd) {
            comboStep = 0;
        }
        boolean trigger = enabled() && clock == WARNING + 1;
        if (trigger) com.mrtgames.core.audio.Sfx.BOSS_STRIKE.play();
        return trigger;
    }

    double movement() {
        double factor = engine() == 0 ? .60 : engine() <= .5 ? .80 : 1;
        if (enraged && online(Part.ENGINE)) factor *= 1.15;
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
        if (hp[i] == 0) {
            bursts[i] = 22;
            // Если сломали оружие продолжения, текущий независимый приём всё ещё работает.
            if (comboStep == 1 && (!signatureEnabled() || !available(current))) {
                comboStep = 0;
                alternate = false;
            }
            // Запасной приём нельзя запускать по таймеру или прицелу отменённого.
            if (clock > 0 && clock <= WARNING + duration() && !available(current)) {
                clock = 0;
                alternate = false;
                comboStep = 0;
                interrupted = OPEN_TICKS;
            }
        }
        lastHit = part;
        noticeTicks = 60;
    }

    // 24 байта. Засылаем состояние атаки, не запускаем вторую симуляцию на клиенте.
    void writeView(java.io.DataOutput out) throws java.io.IOException {
        out.writeByte(current.ordinal()); out.writeByte(phase); out.writeShort(clock);
        out.writeFloat((float)angle); out.writeByte(weakIndex); out.writeByte(enraged?1:0);
        out.writeByte(criticalTicks); out.writeByte(interrupted); out.writeByte(comboStep);
        out.writeByte(noticeTicks>0 && lastHit!=null?lastHit.ordinal():0);
        for (var m:MODULES) {
            out.writeByte((int)Math.round(255*integrity(m)));
            out.writeByte(burst(m));
        }
    }

    void readView(java.nio.ByteBuffer in) {
        current=Move.values()[Math.floorMod(in.get(),Move.values().length)];
        phase=Math.min(phases.size()-1,in.get()&255); clock=in.getShort()&65535;
        angle=in.getFloat(); weakIndex=in.get(); enraged=in.get()!=0;
        if (weakIndex>=MODULES.size()) weakIndex=-1;
        criticalTicks=in.get(); interrupted=in.get(); comboStep=in.get();
        int part=in.get();
        lastHit=part>=2 && part<hp.length?Part.values()[part]:null;
        noticeTicks=lastHit==null?0:1;
        for (var m:MODULES) {
            hp[m.ordinal()]=(int)Math.round((in.get()&255)*moduleHp/255.0);
            bursts[m.ordinal()]=in.get()&255;
        }
    }
}
