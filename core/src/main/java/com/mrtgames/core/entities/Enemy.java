package com.mrtgames.core.entities;

import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.spawning.Rival;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.ShipSpec.*;
import java.util.Random;
import java.awt.BasicStroke;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;

/** Враг с параметрами, зависящими от типа и ранга; враги движутся и отскакивают от краёв поля. */
public class Enemy {
    /** Координаты, скорость, радиус, запас здоровья, тип и ранг задают поведение врага. */
    private double x;
    private double y;
    private final int r;
    private double dx;
    private double dy;
    private final ShipSpec spec;
    private final Random rng;
    private final int maxHealth;
    private int shields;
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
        r = spec.role().radius + (rank - 1) * 4 + tier * 9;
        double growth = (wave - 1.0) / (wave + 39.0);
        // Новые противники растут вместе с поколением. Уже появившиеся сохраняют здоровье.
        int mark = GamePanel.player == null ? 1 : GamePanel.player.progress().evolution().mark();
        maxHealth = (int) Math.round((1 + .5 * (mark - 1)) * (r - 6) * (1 + 0.50 * growth) * spec.rarity().health)
                + rivalLevel * 3 + tier * 8;
        health = maxHealth * 100;
        armor = has(Mod.ARMOR) ? 2 + rivalLevel : 0;
        shields = has(Mod.SHIELD) ? 2 : 0;
        speed = Math.max(0.72, 3.55 - 0.075 * r) * GamePanel.getGameMode().getEnemySpeedMultiplier()
                * (1 + 0.22 * growth);
        x = r + rng.nextDouble() * (GamePanel.WIDTH - 2 * r);
        y = -r;
        steer(Math.toRadians(35 + rng.nextDouble() * 110));
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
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

    public boolean isDead() {
        return this.dead;
    }

    /** Наносит 3 урона при двойном усилении, 6 при тройном, иначе 1; запускает вспышку попадания. */
    public void hit() { hit(100); }

    private void repair() { health = Math.min(maxHealth * 100, health + 100); }

    public int experience() {
        return 2 * rank + 2 * spec.rarity().ordinal() + 15 * spec.boss().ordinal() + 5 * rivalLevel;
    }

    public void hit(int damagePercent) {
        int damage = this.tripleDamage ? 6 : this.doubDamage ? 3 : 1;
        if (shields > 0) shields--;
        else if (protection > 0) protection = 0;
        else if (armor > 0) armor--;
        else health -= damage * damagePercent;
        if (this.health <= 0) {
            this.dead = true;
        }
        this.hit = true;
        this.hitTimer = System.nanoTime();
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
            if (spec.role() == Role.GUARDIAN) other.protection = 90;
            if (has(Mod.AURA)) other.boosted = 90;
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
            if (spec.role() == Role.CARRIER && drones < (spec.boss() == Boss.FLAGSHIP ? 12 : 4)) {
                launchDrone(rng.nextDouble() * Math.PI * 2);
                drones++;
            }
        }
        // Место выхода видно за полсекунды. Не переносим корабль прямо на игрока.
        if (has(Mod.BLINK) && ticks % 300 == 240) {
            warpX = r + rng.nextDouble() * (GamePanel.WIDTH - 2 * r);
            warpY = r + rng.nextDouble() * (GamePanel.HEIGHT - 2 * r);
            warpDelay = 30;
        }
        if (warpDelay > 0 && --warpDelay == 0 &&
                Math.hypot(warpX - GamePanel.player.getX(), warpY - GamePanel.player.getY()) > r + 80) {
            x = warpX;
            y = warpY;
        }
    }

    public void update() {
        if (dead) return;
        if (ready) abilities();
        int px = GamePanel.player.getX(), py = GamePanel.player.getY();
        double movement = slow ? (has(Mod.RESIST) ? 0.7 : 0.3) : 1;
        if (has(Mod.HASTE) || boosted > 0) movement *= 1.15;
        if (spec.role() == Role.BERSERKER) movement *= 1 + 0.65 * (1 - health / (100.0 * maxHealth));
        if (ready) {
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
        previousX = px;
        previousY = py;
        double step = Math.min(5.0 / speed, movement);
        x += dx * step;
        y += dy * step;
        if (!this.ready && this.x > (double)this.r && this.x < (double)(GamePanel.WIDTH - this.r) && this.y > (double)this.r && this.y < (double)GamePanel.HEIGHT) {
            this.ready = true;
        }
        // Мимик не должен вылетать за поле, копируя непрерывное движение к границе.
        if (ready) {
            x = Math.max(r, Math.min(GamePanel.WIDTH - r, x));
            y = Math.max(r, Math.min(GamePanel.HEIGHT - r, y));
        }
        if (this.x <= (double)this.r && this.dx < 0.0) {
            this.dx = -this.dx;
        }
        if (this.y <= (double)this.r && this.dy < 0.0) {
            this.dy = -this.dy;
        }
        if (this.x >= (double)(GamePanel.WIDTH - this.r) && this.dx > 0.0) {
            this.dx = -this.dx;
        }
        if (this.y >= (double)(GamePanel.HEIGHT - this.r) && this.dy > 0.0) {
            this.dy = -this.dy;
        }
        if (this.hit && ((System.nanoTime() - this.hitTimer) / 1000000L) > 50L) {
            this.hit = false;
            this.hitTimer = 0L;
        }
    }

    private void steer(double angle) {
        dx = Math.cos(angle) * speed;
        dy = Math.sin(angle) * speed;
    }

    public void draw(Graphics2D g) {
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
        g.rotate(Math.atan2(dy, dx) + Math.PI / 2);
        g.drawImage(EnemySprites.image(spec, hit), -r, -r, 2 * r, 2 * r, null);
        g.setComposite(composite);
        g.setStroke(MARKER);
        if (shields > 0 || protection > 0) {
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
        if (spec.boss() != Boss.NONE || rivalLevel > 0) {
            g.setColor(UiTheme.GOLD);
            g.fillRect(-r, -r-7, (int)Math.ceil(2.0*r*health/(100.0*maxHealth)), 3);
        }
        g.setTransform(transform);
        g.setStroke(oldStroke);
        g.setColor(oldColor);
    }
}
