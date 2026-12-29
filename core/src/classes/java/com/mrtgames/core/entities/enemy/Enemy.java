package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.rendering.sprites.CombatFx;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.RunStats;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.*;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.mrtgames.core.ui.UiTheme;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import com.mrtgames.core.ui.UiCanvas;
import java.util.Random;

/** Враг с параметрами, зависящими от типа и ранга; враги движутся и отскакивают от краёв поля. */
public class Enemy {
    /** Координаты, скорость, радиус, запас здоровья, тип и ранг задают поведение врага. */
    private double x;
    private double y;
    private final int baseRadius;
    private int r;
    private double dx;
    private double dy;
    private final ShipSpec spec;
    private final Random rng;
    private final BossEncounter boss;
    public BossEncounter boss() { return boss; }
    private final int maxHealth;
    private int burnTicks, burnClock, burnDamage, chillTicks, overloadTicks;
    private RunStats burnSource;
    private static final int SECOND = CombatClock.TICKS_PER_SECOND;
    private int impulseTicks, corrosionTicks, corrosionClock, shockCooldown;
    private static final Color ACID = new Color(0xbafa38);
    private static final Color IMPULSE = new Color(0x36ffbe);
    private static final Color FLAME = new Color(0xff7936);
    /** Снайпер и лидер уже стреляют по области. Скрытый корабль не выдаёт себя выстрелом. */
    public boolean canShoot() {
        return ready && !dead && !cloaked && !chilled() && !overloaded()
                && spec.role() != Role.SNIPER && !(huntLeader && rivalLevel >= 2);
    }

    public boolean corroding() { return corrosionTicks > 0; }
    public boolean pulsed() { return impulseTicks > 0; }
    public boolean burning() { return burnTicks > 0; }
    public boolean chilled() { return chillTicks > 0; }
    public boolean overloaded() { return overloadTicks > 0; }
    private boolean shielded() { return !overloaded() && (shields > 0 || protection > 0); }
    private int shields;
    private double impactAngle;
    private long shieldHit=-1;

    public void contactPoint(double px,double py) {
        if (shielded()) impactAngle=Math.toDegrees(Math.atan2(py-y,px-x));
    }

    private void drawShield(ShipAtlas atlas) {
        if (atlas==null) return;
        float pulse=shieldHit<0 ? 0 : Math.max(0,1-(CombatClock.nanos()-shieldHit)/320_000_000f);
        boolean active=shielded();
        if (active || pulse>0) atlas.shield(x,y,r+1,impactAngle,pulse,active);
    }
    private int armor;
    private int ticks;
    private int drones;
    private int boosted;
    private int protection;
    private int previousX;
    private int previousY;
    private double warpX;
    private double warpY;
    private int warpDelay;
    private boolean cloaked;
    private static final Color[] MARKS = {UiTheme.TEXT, UiTheme.CYAN, new Color(0x619aff),
            new Color(0xce87ff), UiTheme.GOLD};
    private final double speed;
    private int health; // В сотых долях, чтобы дробный урон не терялся.
    private final int type;
    private final int rank;
    /** Флаги анимации, смерти, временного замедления и усиленного урона. */
    private boolean ready;
    private boolean placementPending=true;

    public boolean needsPlacement() { return placementPending; }

    public void place(double px,double py) {
        placementPending=false;
        x=Math.max(r,Math.min(GamePanel.fieldWidth()-r,px));
        y=Math.max(ready?r:-GamePanel.HEIGHT,Math.min(GamePanel.HEIGHT-r,py));
    }
    private boolean dead;
    private boolean hit;
    private long hitTimer;
    private boolean doubDamage;
    private boolean tripleDamage;
    private boolean slow;
    public enum Style { DRIFTER, HUNTER, DASHER, WEAVER }
    private final int wave;
    private final int rivalLevel;
    private final Style style;
    private int maneuverTick;
    private static final BasicStroke MARKER = new BasicStroke(1.5f);

    private RivalFleet.Entry dossier;
    private RivalFleet.Trait tactic = RivalFleet.Trait.STANDARD;
    private int bulletHits;
    private int fireHits, cryoHits, energyHits, missileHits;
    private String callsign;
    private boolean huntLeader;
    private ShipSpec reserve;

    public void command(ShipSpec reinforcement) {
        huntLeader = true;
        reserve = reinforcement;
    }

    private RivalFleet.Outcome attackProfile() {
        if (bulletHits == 0) return RivalFleet.Outcome.RAM;
        if (missileHits > bulletHits / 2) return RivalFleet.Outcome.MISSILE;
        if (fireHits > bulletHits / 2) return RivalFleet.Outcome.FIRE;
        if (cryoHits > bulletHits / 2) return RivalFleet.Outcome.CRYO;
        if (energyHits > bulletHits / 2) return RivalFleet.Outcome.ENERGY;
        return bulletHits >= 2 ? RivalFleet.Outcome.GUNFIRE : RivalFleet.Outcome.RAM;
    }

    public void hitByMissile(int damage, BossEncounter.Part part) {
        resolveShot(damage, part, Part.STOCK, Loadout.STOCK, true);
    }

    /** Поле боеголовки не наносит повторный урон и не запускает цепочки попаданий. */
    public void missileField(boolean emp) {
        if (dead) return;
        int duration = 3 * SECOND / (boss != null || has(Mod.RESIST) ? 2 : 1);
        if (emp) {
            if (shielded() && !overloaded()) overloadTicks = duration;
        } else if (!shielded()) chillTicks = Math.max(chillTicks, duration);
    }

    public void restoreRival(RivalFleet.Entry entry) {
        dossier = entry;
        callsign = entry.rival().name();
        tactic = entry.trait();
        if (tactic == RivalFleet.Trait.PLATED) armor += 3;
    }
    public void hitByShot(int damage, BossEncounter.Part part) {
        hitByShot(damage, part, Part.STOCK);
    }

    public void hitByShot(int damage, BossEncounter.Part part, Part round) {
        hitByShot(damage, part, round, Loadout.STOCK);
    }

    public void hitByShot(int damage, BossEncounter.Part part, Part round, Loadout gear) {
        resolveShot(damage, part, round, gear, false);
    }

    private void resolveShot(int damage, BossEncounter.Part part, Part round, Loadout gear, boolean missile) {
        int fireTier = gear.fireTier();
        if (dead || part == BossEncounter.Part.MISS) return;
        boolean protectedHit = shielded();
        if (round == Part.AP && !protectedHit && armor > 0) armor--;
        int before = health;
        bulletHits++;
        // Считаем попадания, включая поглощённые пластинами. Смешанный огонь не даёт узкой защиты.
        RivalFleet.Outcome attack;
        if (missile) { missileHits++; attack = RivalFleet.Outcome.MISSILE; }
        else if (round == Part.INCENDIARY) { fireHits++; attack = RivalFleet.Outcome.FIRE; }
        else if (round == Part.CRYO) { cryoHits++; attack = RivalFleet.Outcome.CRYO; }
        else if (round == Part.ENERGY) { energyHits++; attack = RivalFleet.Outcome.ENERGY; }
        else attack = RivalFleet.Outcome.GUNFIRE;
        damage = tactic.directDamage(attack, damage);
        // Усиление действует на пули и ракеты, но не на таран и ударную волну.
        int multiplier = tripleDamage ? 3 : doubDamage ? 2 : 1;
        // Проверяем состояние до попадания. Сам выстрел не активирует свой же бонус.
        int bonus = 0;
        if (!protectedHit) {
            if (round == Part.ENERGY && overloaded()) bonus += 25;
            if (round == Part.AP && corroding()) bonus += 25;
            if (shockCooldown == 0 && ((round == Part.CRYO && burning())
                    || (round == Part.INCENDIARY && chilled()))) {
                bonus += 20;
                shockCooldown = SECOND;
            }
        }
        hit((damage + damage * bonus / 100) * multiplier, part);
        if (dead) return;
        int resistance = boss != null || has(Mod.RESIST) ? 2 : 1;
        // Комплект добавляет полсекунды за ступень. Повторный выстрел не продлевает перегрузку.
        int pulse = (round == Part.ENERGY ? 6 : 0) + gear.plasma();
        if (pulse > 0 && protectedHit && !overloaded()) overloadTicks = pulse * SECOND / (2 * resistance);
        // Кислота действует и при поглощении удара бронёй, но не проходит сквозь щит.
        if (round == Part.CORROSIVE && !protectedHit) {
            if (!corroding()) corrosionClock = SECOND;
            corrosionTicks = 3 * SECOND / resistance;
        }
        if (health >= before) return;
        if (round == Part.IMPULSE) impulseTicks = SECOND / resistance;
        int cold = (round == Part.CRYO ? 6 : 0) + gear.frost();
        if (cold > 0) chillTicks = Math.max(chillTicks, cold * SECOND / (2 * resistance));
        if (round == Part.INCENDIARY || fireTier > 0) {
            int percent = (round == Part.INCENDIARY ? 25 : 0) + 5 * fireTier;
            ignite(Math.max(1, damage * percent / 100));
        }
    }

    public void ignite(int tickDamage) {
        if (!dead && !shielded()) {
            if (!burning()) burnClock = SECOND;
            // Слабый или равный повторный поджог только продлевает действующий эффект.
            if (!burning() || tickDamage > burnDamage) {
                burnDamage = tickDamage;
                burnSource = GamePanel.player.progress().stats();
            }
            burnTicks = 4 * SECOND;
        }
    }

    /** Повторный поджог обновляет длительность, но сохраняет момент следующего тика. */
    private void tickStatus() {
        if (burnTicks > 0) {
            burnTicks--;
            if (--burnClock == 0) {
                burnClock = SECOND;
                int loss = Math.min(health, burnDamage);
                health -= loss;
                dead = health <= 0;
                if (burnSource != null) burnSource.add(RunStats.Key.FIRE, loss);
            }
            if (burnTicks == 0 || dead) burnSource = null;
        }
        if (shockCooldown > 0) shockCooldown--;
        if (corrosionTicks > 0) {
            corrosionTicks--;
            if (--corrosionClock == 0) {
                if (armor > 0) armor--;
                corrosionClock = SECOND;
            }
        }
        if (overloadTicks > 0) overloadTicks--;
    }
    public RivalFleet.Meeting escapeRecord(int wave) {
        var outcome = attackProfile();
        return new RivalFleet.Meeting(wave, outcome, health <= (long)maxHealth * 50);
    }

    public int rivalLevel() { return rivalLevel; }
    public Style style() { return style; }
    public ShipSpec spec() { return spec; }
    private boolean has(Mod mod) { return spec.mods().contains(mod); }
    private boolean dashes() { return style == Style.DASHER || rivalLevel >= 2; }
    public int reward() {
        return (type + rank) / 2 + spec.rarity().ordinal() * 2 + spec.boss().ordinal() * 20;
    }

    /** Отступить может только выживший. Уже известный соперник удерживает своё место. */
    public Rival retreatAfterHit(Rival current, boolean brokePlate) {
        if (dead || (spec.boss() != Boss.NONE && rivalLevel == 0) || rivalLevel >= Rival.MAX_LEVEL || (current != null && rivalLevel == 0)) return null;
        // Редкое спасение при 15% прочности или меньше запоминается до конца дуэли.
        Rival.Title title;
        if (health <= maxHealth * 15 || (current != null && current.title() == Rival.Title.UNDYING)) {
            title = Rival.Title.UNDYING;
        } else if (rivalLevel + 1 >= 3) {
            title = Rival.Title.ELUSIVE;
        } else if (health == maxHealth * 100) {
            title = Rival.Title.UNTOUCHED;
        } else {
            title = brokePlate ? Rival.Title.BREAKER : Rival.Title.RAIDER;
        }
        return new Rival(type, rank, rivalLevel + 1, spec.seed(), title);
    }

    /** Создаёт врага заданного типа и ранга, назначая ему размер, скорость и здоровье. */
    public Enemy(ShipSpec spec, int wave) {
        this.spec = spec;
        this.wave = wave;
        rng = new Random(spec.seed());
        type = spec.role().ordinal() + 1;
        rank = spec.rank();
        rivalLevel = spec.rivalLevel();
        style = rivalLevel > 0 ? Style.HUNTER : switch (spec.role()) {
            case HUNTER, BERSERKER -> Style.HUNTER;
            case INTERCEPTOR -> Style.DASHER;
            case FIGHTER, PHANTOM -> Style.WEAVER;
            default -> Style.DRIFTER;
        };
        int tier = spec.boss().ordinal();
        baseRadius = spec.role().radius + (rank - 1) * 4 + tier * 9;
        r = scaledRadius();
        double growth = (wave - 1.0) / (wave + 39.0);
        // Новые противники растут вместе с поколением. Уже появившиеся сохраняют здоровье.
        // Дополнительная прочность набирается по уровням после первой эволюции.
        int level = GamePanel.player == null ? 1 : GamePanel.player.progress().level();
        double growthAfterEvolution = Math.max(0, level - ShipProgress.LEVELS_PER_MARK - 1)
                / (double) ShipProgress.LEVELS_PER_MARK;
        // У первого мини-босса меньше дополнительной прочности на входе в бой.
        int bossHealth = tier * (wave == 10 ? 4 : 8);
        int baseHealth = (int) Math.round((1 + .5 * growthAfterEvolution) * (baseRadius - 6) * (1 + 0.50 * growth) * spec.rarity().health)
                + rivalLevel * 3 + bossHealth;
        // После первой эволюции усиливаем босса плавно по уровням. Прибавка ограничена 32% даже в бесконечном забеге.
        double extraMarks = Math.min(4, growthAfterEvolution);
        maxHealth = tier == 0 ? baseHealth : baseHealth + (int) Math.round(baseHealth * .08 * extraMarks);
        health = maxHealth * 100;
        boss = spec.boss() == Boss.NONE ? null : new BossEncounter(spec, maxHealth);
        armor = has(Mod.ARMOR) ? 2 + rivalLevel : 0;
        shields = has(Mod.SHIELD) ? 2 : 0;
        speed = Math.max(0.72, 3.55 - 0.075 * baseRadius) * GamePanel.getGameMode().getEnemySpeedMultiplier()
                * (1 + 0.22 * growth);
        x = r + rng.nextDouble() * (GamePanel.fieldWidth() - 2 * r);
        y = -r;
        steer(Math.toRadians(35 + rng.nextDouble() * 110));
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    /** Размер меняется вместе с ареной, а скорость, здоровье и награды зависят от исходного корпуса. */
    private int scaledRadius() {
        double scale = spec.boss() == Boss.NONE ? GamePanel.shipScale() : GamePanel.bossScale();
        return (int)Math.round(baseRadius * scale);
    }

    public int getR() {
        return this.r;
    }

    public int getType() {
        return this.type;
    }

    public int getRank() {
        return this.rank;
    }

    public void setDoubDamage() {
        if (!this.tripleDamage) this.doubDamage = true;
    }

    public void setTripleDamage() {
        this.tripleDamage = true;
        this.doubDamage = false;
    }

    public boolean canDropDoubleDamage() {
        return !doubDamage && !tripleDamage;
    }

    public boolean canDropTripleDamage() {
        return !tripleDamage;
    }

    public void setSlow(boolean b) {
        this.slow = b;
    }

    public int remainingHealth() { return Math.max(0, health); }

    public boolean isDead() {
        return this.dead;
    }

    /** Наносит 3 урона при двойном усилении, 6 при тройном, иначе 1; запускает вспышку попадания. */
    public void hit() { hit(100); }

    private void repair() { health = Math.min(maxHealth * 100, health + 100); }

    public int experience() {
        return 2 * rank + 2 * spec.rarity().ordinal() + 15 * spec.boss().ordinal() + 5 * rivalLevel;
    }

    public BossEncounter.Part contact(double px, double py, double radius) {
        if (dead) return BossEncounter.Part.MISS;
        double vx = px - x, vy = py - y;
        if (boss != null) {
            // Все модули вписаны в квадрат корпуса. Касание границы оставляем точной проверке.
            double reach = r + radius;
            if (Math.abs(vx) > reach || Math.abs(vy) > reach) return BossEncounter.Part.MISS;
            return boss.contact(vx / r, vy / r, radius / r);
        }
        return vx * vx + vy * vy < (r + radius) * (r + radius)
                ? BossEncounter.Part.CORE : BossEncounter.Part.MISS;
    }

    public void hit(int damagePercent) { hit(damagePercent, BossEncounter.Part.CORE); }

    public void hit(int damagePercent, BossEncounter.Part part) {
        if (dead || part == BossEncounter.Part.MISS) return;
        if (shielded()) shieldHit=CombatClock.nanos();
        if (!overloaded() && shields > 0) shields--;
        else if (!overloaded() && protection > 0) protection = 0;
        else if (armor > 0) armor--;
        else {
            // Броня и щит поглощают попадание до проверки уязвимой секции.
            if (boss != null && part == boss.weakPoint() && damagePercent > 0) {
                damagePercent += damagePercent / 2;
                boss.criticalHit();
            }
            if (boss != null && part == BossEncounter.Part.CORE) {
                if (boss.exposed()) damagePercent += damagePercent / 2;
                else if (boss.warning()) damagePercent = Math.max(1, damagePercent * 2 / 3);
            }
            health -= damagePercent;
            if (boss != null) {
                boss.damage(part, damagePercent);
                if (boss.projector()==0) shields=0;
            }
        }
        if (this.health <= 0) {
            this.dead = true;
        }
        this.hit = true;
        this.hitTimer = CombatClock.nanos();
    }

    /** Дроны не размножаются. Лимит общий для обломков и всех авианосцев. */
    private void launchDrone(double angle) {
        if (GamePanel.enemies.size() >= 24) return;
        Enemy drone = new Enemy(ShipSpec.drone(rng.nextLong()), wave);
        drone.x = x;
        drone.y = y;
        drone.ready = ready;
        drone.steer(angle);
        drone.setSlow(slow);
        if (tripleDamage) drone.setTripleDamage();
        else if (doubDamage) drone.setDoubDamage();
        GamePanel.enemies.add(drone);
    }

    public Explosion breakup() {
        return new HullBreakup(this, boss == null ? Math.atan2(dy, dx) + Math.PI / 2 : 0);
    }

    public void explode() {
        int count = spec.role() == Role.SPLITTER ? rank + 2 : has(Mod.SPLIT) ? 3 : rank - 1;
        for (int i = 0; i < count; i++) launchDrone(Math.PI * 2 * i / count + 0.65);
    }

    /** Пульс поддержки с ограниченным радиусом. Защита поглощает одно попадание и не складывается. */
    private void support() {
        for (Enemy other : GamePanel.enemies) {
            if (other == this || other.dead || !other.ready) continue;
            double vx = x - other.x, vy = y - other.y;
            if (vx * vx + vy * vy > 105 * 105) continue;
            if (spec.role() == Role.SUPPORT && other.health < other.maxHealth * 100) other.repair();
            if (spec.role() == Role.GUARDIAN && (boss == null || boss.projector()>0)) other.protection = 90;
            if (has(Mod.AURA)) other.boosted = 90;
        }
    }

    private static final Color JAM_FIELD = new Color(0xbc7dfb);
    private static final int FIELD = 106, SCOPE = 30;
    private double aimX, aimY;
    private boolean aiming;
    private int lockRadius = SCOPE;
    private int lockTicks;
    boolean targeting() { return aiming; }

    boolean inFormation() { return ready && !dead; }
    boolean armored() { return armor > 0; }
    double integrity() { return health / (100.0 * maxHealth); }

    /** Перестраиваемся раз в секунду, не храним ссылки на погибших участников отряда. */
    private void formation(int px, int py) {
        Role role = spec.role();
        if (role == Role.INTERCEPTOR) {
            double turn = maneuverTick == 120 ? 0 : SquadTactics.flank(this, GamePanel.enemies) * .75;
            steer(Math.atan2(py-y, px-x) + turn);
            return;
        }
        int distance = switch (role) {
            case SNIPER -> 220;
            case CARRIER -> 165;
            case SUPPRESSOR -> FIELD - 30;
            default -> 0;
        };
        if (distance > 0) {
            steer(SquadTactics.standoff(this, px, py, distance));
            return;
        }
        if (role != Role.GUARDIAN && role != Role.SUPPORT && role != Role.ENGINEER && role != Role.TANK) return;
        boolean retreat = integrity() < 1.0 / 3;
        Enemy ally = SquadTactics.partner(this, GamePanel.enemies);
        if (ally == null) {
            if (retreat) steer(Math.atan2(y-py, x-px));
            return;
        }
        if (!retreat && role == Role.ENGINEER && ticks % 180 == 0 && !ally.armored()
                && SquadTactics.distanceSquared(this, ally) <= 105 * 105) ally.armor = 1;
        steer(SquadTactics.heading(this, ally, px, py));
    }

    private void tactics(int px, int py,Player[] team) {
        if (maneuverTick % 60 == 0 && rivalLevel==0) formation(px,py);
        if (spec.role()==Role.SUPPRESSOR && !overloaded()) {
            for (int i=0;i<(team==null?1:team.length);i++) {
                var pilot=team==null?GamePanel.player:team[i];
                if (pilot==null || pilot.isDead()) continue;
                double vx=x-pilot.getX(), vy=y-pilot.getY();
                if (vx*vx+vy*vy < FIELD*FIELD) pilot.suppress();
            }
        }
    }

    /** Ведущий фиксирует позицию на секунду. Прицел не преследует корабль после захвата. */
    private void hunt(int px, int py,Player[] team) {
        if (reserve != null && ticks >= 4 * SECOND && !overloaded() && GamePanel.enemies.size() < 24) {
            var wingman = new Enemy(reserve, wave);
            wingman.setSlow(slow);
            GamePanel.enemies.add(wingman);
            reserve = null;
        }
        boolean leaderGun = huntLeader && rivalLevel >= 2;
        if (!leaderGun && (spec.role() != Role.SNIPER || boss != null)) return;
        if (chilled() || overloaded() || (boss != null && boss.reactor() <= 0)) {
            aiming = false;
            return;
        }
        int interval = leaderGun ? (7 - rivalLevel) * SECOND : 3 * SECOND;
        if (ticks % interval == interval - SECOND) {
            aimX = px;
            aimY = py;
            lockRadius = leaderGun ? 22 + 8 * (rivalLevel - 2) : SCOPE;
            lockTicks = SECOND;
            aiming = true;
        } else if (aiming && --lockTicks == 0) {
            aiming = false;
            for (int i=0;i<(team==null?1:team.length);i++) {
                var pilot=team==null?GamePanel.player:team[i];
                if (pilot==null || pilot.isDead()) continue;
                double vx=aimX-pilot.getX(),vy=aimY-pilot.getY();
                if (vx*vx+vy*vy<=lockRadius*lockRadius && pilot.isVulnerable())
                    pilot.takeImpact(spec,wave,x,y);
            }
        }
    }

    private void abilities() {
        ticks++;
        maneuverTick = ticks % 180;
        if (boosted > 0) boosted--;
        if (protection > 0) protection--;
        cloaked = spec.role() == Role.PHANTOM && ticks % 210 >= 130;
        if (ticks % 180 == 0) {
            if (has(Mod.REGEN) && health < maxHealth * 100) repair();
            if (spec.role() == Role.SUPPORT || spec.role() == Role.GUARDIAN || has(Mod.AURA)) support();
            if (spec.role() == Role.CARRIER && spec.boss() != Boss.FLAGSHIP && drones < 4) {
                launchDrone(rng.nextDouble() * Math.PI * 2);
                drones++;
            }
        }
        // Место выхода видно за полсекунды. Не переносим корабль прямо на игрока.
        if (has(Mod.BLINK) && ticks % 300 == 240) {
            warpX = r + rng.nextDouble() * (GamePanel.fieldWidth() - 2 * r);
            warpY = r + rng.nextDouble() * (GamePanel.HEIGHT - 2 * r);
            warpDelay = 30;
        }
        if (warpDelay > 0 && --warpDelay == 0 &&
                Math.hypot(warpX - GamePanel.player.getX(), warpY - GamePanel.player.getY()) > r + 80) {
            x = warpX;
            y = warpY;
            placementPending=true;
        }
    }

    private double bossStep(int px, int py,Player[] team) {
        boolean trigger = boss.tick(health / (100.0 * maxHealth), Math.atan2(py - y, px - x));
        if (trigger) {
            switch (boss.move()) {
                case RUSH -> steer(boss.angle());
                case NOVA -> {
                    for (int i=0;i<(team==null?1:team.length);i++) {
                        var pilot=team==null?GamePanel.player:team[i];
                        if (pilot!=null && !pilot.isDead() && pilot.isVulnerable()
                                && Math.hypot(pilot.getX()-x,pilot.getY()-y)<=BossEncounter.NOVA_RADIUS)
                            pilot.takeDamage(ShipFault.DRIVE);
                    }
                }
                case HANGAR -> {
                    for (int i = 0; i < boss.droneCount() && drones < 12 && GamePanel.enemies.size() < 24; i++) {
                        launchDrone(boss.angle() + i * Math.PI * 2 / boss.droneCount());
                        drones++;
                    }
                }
                case BARRIER -> shields = Math.max(shields, boss.barrierCharges());
                case OVERDRIVE -> steer(boss.angle());
                case PINPOINT, RING_FIRE, CROSSFIRE -> { /* Залп выполняет EnemyFire. */ }
                case GRAVITY -> { /* Тяга действует каждый такт активной фазы. */ }
            }
        }
        if (boss.active() && boss.move() == BossEncounter.Move.GRAVITY)
            for (int i=0;i<(team==null?1:team.length);i++) {
                var pilot=team==null?GamePanel.player:team[i];
                if (pilot!=null && !pilot.isDead()) pilot.pullTowards(x,y,BossEncounter.GRAVITY_RADIUS);
            }
        return boss.movement();
    }

    public void update() { update(null); }

    public void update(Player[] team) {
        if (dead) return;
        tickStatus();
        if (dead) return;
        if (ready) abilities();
        int px = GamePanel.player.getX(), py = GamePanel.player.getY();
        double movement = slow ? (has(Mod.RESIST) ? 0.7 : 0.3) : 1;
        // Холод и импульс идут параллельно, скорость ограничивает сильнейший эффект.
        if (pulsed()) movement *= .60;
        else if (chilled()) movement *= .75;
        if (impulseTicks > 0) impulseTicks--;
        if (chillTicks > 0) chillTicks--;
        if (has(Mod.HASTE) || boosted > 0) movement *= 1.15;
        if (spec.role() == Role.BERSERKER) movement *= 1 + 0.65 * (1 - health / (100.0 * maxHealth));
        if (ready) hunt(px, py,team);
        if (ready && boss != null) {
            movement *= bossStep(px, py,team);
        } else if (ready) {
            tactics(px,py,team);
            if (style == Style.HUNTER && maneuverTick % 60 == 0) {
                double target = Math.atan2(py - y, px - x);
                double angle = Math.atan2(dy, dx);
                double turn = Math.IEEEremainder(target - angle, 2 * Math.PI);
                double limit = 0.35 + rivalLevel * 0.12;
                steer(angle + Math.max(-limit, Math.min(limit, turn)));
            } else if (style == Style.WEAVER) {
                steer(Math.atan2(dy, dx) + 0.038 * Math.cos(maneuverTick * Math.PI / 45));
            } else if (spec.role() == Role.MIMIC && (previousX != px || previousY != py)) {
                steer(Math.atan2(py - previousY, px - previousX));
            }
            if (dashes() && maneuverTick >= 156) movement *= 1.8;
        }
        if (ready && !chilled() && tactic == RivalFleet.Trait.EVASIVE && maneuverTick % 45 == 0
                && Math.hypot(px - x, py - y) < r + 80) {
            steer(Math.atan2(py-y, px-x) + ((spec.seed() & 1) == 0 ? 1 : -1) * Math.PI / 2);
        }
        previousX = px;
        previousY = py;
        double step = Math.min(5.0 / speed, movement);
        x += dx * step;
        y += dy * step;
        if (!this.ready && this.x > (double)this.r && this.x < (double)(GamePanel.fieldWidth() - this.r) && this.y > (double)this.r && this.y < (double)GamePanel.HEIGHT) {
            this.ready = true;
        }
        // Мимик не должен вылетать за поле, копируя непрерывное движение к границе.
        if (ready) {
            x = Math.max(r, Math.min(GamePanel.fieldWidth() - r, x));
            y = Math.max(r, Math.min(GamePanel.HEIGHT - r, y));
        }
        if (this.x <= (double)this.r && this.dx < 0.0) {
            this.dx = -this.dx;
        }
        if (this.y <= (double)this.r && this.dy < 0.0) {
            this.dy = -this.dy;
        }
        if (this.x >= (double)(GamePanel.fieldWidth() - this.r) && this.dx > 0.0) {
            this.dx = -this.dx;
        }
        if (this.y >= (double)(GamePanel.HEIGHT - this.r) && this.dy > 0.0) {
            this.dy = -this.dy;
        }
        if (this.hit && ((CombatClock.nanos() - this.hitTimer) / 1000000L) > 50L) {
            this.hit = false;
            this.hitTimer = 0L;
        }
    }

    private void steer(double angle) {
        dx = Math.cos(angle) * speed;
        dy = Math.sin(angle) * speed;
    }

    /** Номер встречи и ключ корабля закрепляют место заплаты на корпусе. */
    private void drawRepairs(Graphics2D g) {
        if (dossier == null) return;
        for (int i = 0; i < dossier.history().size(); i++) {
            if (!dossier.history().get(i).scar()) continue;
            int side = ((spec.seed() + i) & 1) == 0 ? 1 : -1;
            int px = side*r/3, py = (i-1)*r/5;
            g.setColor(UiTheme.MUTED);
            g.fillRect(px-3, py-2, 7, 5);
            g.setColor(Color.DARK_GRAY);
            g.drawLine(px-2,py+1,px+2,py-1);
        }
        if (tactic != RivalFleet.Trait.STANDARD) {
            g.setColor(tactic == RivalFleet.Trait.EVASIVE ? UiTheme.CYAN : UiTheme.GOLD);
            for (int side : new int[]{-1, 1}) g.fillRect(side*r/2-2, 0, 4,
                    tactic == RivalFleet.Trait.EVASIVE ? r/2 : r/4);
        }
    }

    public boolean hasLabels() { return boss != null || callsign != null; }

    public void drawLabels(UiCanvas g) {
        if (boss != null) BossArt.labels(g,spec.boss(),boss,x,y,r,health/(maxHealth*100.0),rivalLevel);

        if (callsign == null) return;
        int cx = (int) Math.max(50, Math.min(GamePanel.fieldWidth()-50, x));
        int baseline = (int) (y+r+18);
        if (baseline > GamePanel.HEIGHT-3) baseline = (int)y-r-15;
        UiTheme.drawCenteredText(g, callsign, cx, baseline, UiTheme.SMALL_FONT, UiTheme.GOLD);
    }

    private void repairs(CombatFx fx) {
        for (int i=0; i<dossier.history().size(); i++) {
            if (!dossier.history().get(i).scar()) continue;
            int side=((spec.seed()+i)&1)==0 ? 1 : -1;
            int px=side*r/3, py=(i-1)*r/5;
            fx.line(px,py,7,5,0,UiTheme.MUTED,1);
            fx.line(px,py,5,1,-27,Color.DARK_GRAY,1);
        }
        if (tactic!=RivalFleet.Trait.STANDARD) {
            boolean evasive=tactic==RivalFleet.Trait.EVASIVE;
            double height=evasive ? r/2.0 : r/4.0;
            for (int side=-1; side<=1; side+=2)
                fx.line(side*r/2,height/2,height,4,90,evasive ? UiTheme.CYAN : UiTheme.GOLD,1);
        }
    }

    private void drawLock(CombatFx fx) {
        if (aiming) {
            fx.at(aimX,aimY,1,0,1).ring(lockRadius,2,UiTheme.DANGER,.9);
            fx.ring(1+lockTicks*(lockRadius-1.0)/SECOND,1,UiTheme.DANGER,.7);
            fx.at((x+aimX)/2,(y+aimY)/2,1,0,1).line(0,0,Math.hypot(aimX-x,aimY-y),1,
                    Math.toDegrees(Math.atan2(aimY-y,aimX-x)),UiTheme.DANGER,.4);
        }
    }

    private void drawEffects(CombatFx fx, double heading, int stage) {
        if (ready && spec.role()==Role.SUPPRESSOR && !overloaded())
            fx.at(x,y,1,0,1).ring(FIELD,1.5,JAM_FIELD,.6);
        drawLock(fx);
        if (corroding()) fx.at(x,y,1,0,1).arc(r+6,ticks*.06,3.2,2,ACID);
        if (pulsed()) fx.at(x,y,1,0,1).ring(r+5+impulseTicks%12*.35,1.5,IMPULSE,.8);
        if (burning()) fx.at(x,y,1,0,1).arc(r+3, ticks*.09, 3.8, 2, FLAME);
        if (chilled()) fx.at(x,y,1,0,1).ring(r+2,1.5,UiTheme.CYAN,.8);
        if (overloaded()) fx.at(x,y,1,0,1).arc(r+4,-ticks*.12,2.1,2,UiTheme.GOLD);
        if (warpDelay>0) fx.at(warpX,warpY,1,0,1).ring(r,1,UiTheme.CYAN,1);
        if (ready && ticks%180<25 && (spec.role()==Role.SUPPORT || spec.role()==Role.GUARDIAN || has(Mod.AURA))) {
            Color tint=spec.role()==Role.SUPPORT ? Color.GREEN : has(Mod.AURA) ? UiTheme.GOLD : UiTheme.CYAN;
            fx.at(x,y,1,0,1).ring(105,1,tint,.25-ticks%180*.01);
        }
        double angle=Math.toDegrees(heading);
        if (stage>=3) HullDamage.plume(fx.at(x,y,r/50.0,angle,cloaked ? .32f : 1),stage,spec.seed());
        fx.at(x,y,1,angle,1);

        if (dashes() && maneuverTick>=120 && maneuverTick<156) fx.ring(r+4,1.5,UiTheme.GOLD,1);
        for (int i=0; i<rivalLevel; i++) fx.line(-r/2+i*3+2,0,7,1.5,56,UiTheme.DANGER,1);
        if (style!=Style.DRIFTER) {
            for (int side=-1; side<=1; side+=2) {
                if (style==Style.HUNTER) fx.line(side*2.5,-r-2,6.6,1.5,side*39,UiTheme.DANGER,1);
                else if (style==Style.DASHER) fx.line(side*3,.75*r,r*.5,1.5,90,UiTheme.GOLD,1);
                else fx.dot(side*(r-2),0,4,UiTheme.CYAN,1);
            }
            if (rivalLevel>0) for (int a=0; a<360; a+=90)
                fx.arc(r+2,Math.toRadians(a+12),Math.toRadians(66),1.5,UiTheme.GOLD);
        }
        int marks=spec.rarity().ordinal();
        if (marks>0 || rivalLevel>0) {
            fx.at(x,y,1,0,1);
            for (int i=0; i<marks; i++) fx.dot(5*i-(marks-1)*2.5,r+4,4,MARKS[marks],1);
            double w=Math.ceil(2.0*r*health/(100.0*maxHealth));
            if (rivalLevel>0 && w>0) fx.line(-r+w/2,-r-5.5,w,3,0,UiTheme.GOLD,1);
        }
    }

    public void draw(Graphics2D g) { draw(g, null); }

    public void draw(Graphics2D g, ShipAtlas ships) {
        if (ships == null && aiming) {
            var overlay = (Graphics2D) g.create();
            overlay.setColor(UiTheme.DANGER);
            overlay.drawOval((int) aimX - lockRadius, (int) aimY - lockRadius, 2 * lockRadius, 2 * lockRadius);
            overlay.drawLine((int) x, (int) y, (int) aimX, (int) aimY);
            overlay.dispose();
        }
        if (boss != null) {
            if (ships != null) drawLock(ships.effects());
            BossArt.draw(g, ships, spec.boss(), boss, x, y, r, health / (maxHealth * 100.0), hit,
                    shielded(), rivalLevel);
            drawShield(ships);
            if (dossier != null && ships != null) {
                repairs(ships.effects().at(x,y,1,0,1));
            } else if (dossier != null) {
                var overlay = (Graphics2D) g.create();
                overlay.translate(x,y);
                drawRepairs(overlay);
                overlay.dispose();
            }
            return;
        }
        double heading = Math.atan2(dy, dx) + Math.PI / 2;
        int stage = HullDamage.stage(health / (100.0 * maxHealth));
        var hull = EnemySprites.image(g, spec, hit, 2 * r);
        var sprite = HullDamage.sprite(hull, stage);
        if (ships != null && ships.hull(sprite,x,y,r,Math.toDegrees(heading),cloaked ? .32f : 1f,stage,false)) {
            drawEffects(ships.effects(),heading,stage);
            drawShield(ships);
            if (dossier != null) {
                repairs(ships.effects().at(x,y,1,Math.toDegrees(heading),cloaked ? .32f : 1));
            }
            return;
        }
        var transform = g.getTransform();
        var oldColor = g.getColor();
        var oldStroke = g.getStroke();
        var composite = g.getComposite();
        if (warpDelay > 0) {
            g.setColor(UiTheme.CYAN);
            g.drawOval((int)warpX - r, (int)warpY - r, 2*r, 2*r);
        }
        g.translate(x, y);
        if (ready && ticks % 180 < 25 && (spec.role() == Role.SUPPORT || spec.role() == Role.GUARDIAN || has(Mod.AURA))) {
            g.setComposite(AlphaComposite.SrcOver.derive(0.25f - ticks % 180 * 0.01f));
            g.setColor(spec.role() == Role.SUPPORT ? Color.GREEN : has(Mod.AURA) ? UiTheme.GOLD : UiTheme.CYAN);
            g.drawOval(-105, -105, 210, 210);
            g.setComposite(composite);
        }
        if (cloaked) g.setComposite(AlphaComposite.SrcOver.derive(0.32f));
        g.rotate(heading);
        g.drawImage(sprite, -r, -r, 2 * r, 2 * r, null);
        HullDamage.drawPlume(g, stage, r, spec.seed());
        drawRepairs(g);
        g.setComposite(composite);
        g.setStroke(MARKER);
        if (shielded()) {
            g.setColor(UiTheme.CYAN);
            g.drawOval(-r-1, -r-1, 2*r+2, 2*r+2);
        }
        if (dashes() && maneuverTick >= 120 && maneuverTick < 156) {
            g.setColor(UiTheme.GOLD);
            g.drawOval(-r-4, -r-4, 2*r+8, 2*r+8);
        }
        if (rivalLevel > 0) {
            g.setColor(UiTheme.DANGER);
            for (int i = 0; i < rivalLevel; i++) g.drawLine(-r/2+i*3, -3, -r/2+i*3+4, 3);
        }
        // Манёвр читается по метке на корпусе. Перед рывком появляется кольцо.
        if (style != Style.DRIFTER) {
            g.setColor(style == Style.HUNTER ? UiTheme.DANGER : style == Style.DASHER ? UiTheme.GOLD : UiTheme.CYAN);
            if (style == Style.HUNTER) {
                g.drawLine(-5, -r, 0, -r - 4);
                g.drawLine(5, -r, 0, -r - 4);
            } else if (style == Style.DASHER) {
                g.drawLine(-3, r / 2, -3, r);
                g.drawLine(3, r / 2, 3, r);
            } else {
                g.fillOval(-r, -2, 4, 4);
                g.fillOval(r - 4, -2, 4, 4);
            }
            if (rivalLevel > 0) {
                g.setColor(UiTheme.GOLD);
                for (int a = 0; a < 360; a += 90) g.drawArc(-r-2, -r-2, 2*r+4, 2*r+4, a+12, 66);
            }
        }
        g.setTransform(transform);
        g.translate(x, y);
        int marks = spec.rarity().ordinal();
        g.setColor(MARKS[marks]);
        for (int i = 0; i < marks; i++) g.fillOval(5*i - (marks-1)*5/2 - 2, r+2, 4, 4);
        if (rivalLevel > 0) {
            g.setColor(UiTheme.GOLD);
            g.fillRect(-r, -r-7, (int)Math.ceil(2.0*r*health/(100.0*maxHealth)), 3);
        }
        g.setTransform(transform);
        g.setStroke(oldStroke);
        g.setColor(oldColor);
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        r = scaledRadius();
        x *= ratio;
        previousX = (int) Math.round(previousX * ratio);
        warpX *= ratio;
    }

    public static final int VIEW_BYTES=48;
    public void writeView(java.io.DataOutput out) throws java.io.IOException {
        out.writeInt(System.identityHashCode(this)); out.writeLong(spec.seed());
        int mods=0;
        for (Mod m:spec.mods()) mods|=1<<m.ordinal();
        out.writeByte(mods); out.writeByte(rivalLevel);
        out.writeShort((int)Math.round(64*(Math.toDegrees(Math.atan2(dy,dx))+90)));
        out.writeShort((int)Math.round(health*100.0/maxHealth));
        out.writeInt(ticks);
        out.writeShort((hit?1:0)|(shielded()?2:0)|(cloaked?4:0)|(burning()?8:0)|(chilled()?16:0)
                |(overloaded()?32:0)|(pulsed()?64:0)|(corroding()?128:0)|(aiming?256:0)|(ready?512:0));
        out.writeShort((int)aimX); out.writeShort((int)aimY); out.writeShort(lockRadius);
        out.writeShort(lockTicks); out.writeShort((int)impactAngle);
        out.writeShort(shieldHit<0?999:(int)Math.min(999,(CombatClock.nanos()-shieldHit)/1000000));
        out.writeFloat((float)warpX); out.writeFloat((float)warpY);
        out.writeShort(warpDelay); out.writeShort(impulseTicks);
        if (boss!=null) boss.writeView(out);
    }

    public static Enemy visual(java.nio.ByteBuffer in,int role,int rank,int tier,int wave) {
        int start=in.position();
        var mods=java.util.EnumSet.noneOf(Mod.class);
        int mask=in.get(start+12)&255;
        for (var mod:Mod.values()) if ((mask&(1<<mod.ordinal()))!=0) mods.add(mod);
        if (role<0 || role>=Role.values().length || rank<1 || rank>3 || mods.size()>=ShipSpec.Rarity.values().length) return null;
        var model=new ShipSpec(Role.values()[role],rank,ShipSpec.Rarity.values()[mods.size()],mods,
                Boss.values()[tier],in.get(start+13)&255,in.getLong(start+4));
        return new Enemy(model,Math.max(1,wave));
    }

    public void readView(java.nio.ByteBuffer in,double px,double py,int radius,double heading) {
        in.position(in.position()+16);
        x=px; y=py; r=radius;
        dx=Math.sin(Math.toRadians(heading)); dy=-Math.cos(Math.toRadians(heading));
        health=(int)Math.round(in.getShort()*maxHealth*.01);
        ticks=in.getInt(); maneuverTick=ticks%180;
        int f=in.getShort();
        hit=(f&1)!=0; shields=f&2; cloaked=(f&4)!=0; burnTicks=f&8; chillTicks=f&16;
        overloadTicks=f&32; impulseTicks=f&64; corrosionTicks=f&128; aiming=(f&256)!=0; ready=(f&512)!=0;
        aimX=in.getShort(); aimY=in.getShort(); lockRadius=in.getShort(); lockTicks=in.getShort();
        impactAngle=in.getShort(); int age=in.getShort();
        shieldHit=age>=999?-1:CombatClock.nanos()-age*1000000L;
        warpX=in.getFloat(); warpY=in.getFloat();
        warpDelay=in.getShort(); impulseTicks=in.getShort();
        if (boss!=null) boss.readView(in);
    }
}
