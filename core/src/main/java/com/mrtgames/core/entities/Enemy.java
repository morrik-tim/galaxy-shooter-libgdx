package com.mrtgames.core.entities;

import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.spawning.Rival;
import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Враг с параметрами, зависящими от типа и ранга; враги движутся и отскакивают от краёв поля. */
public class Enemy {
    // Половины силуэтов от носа к корме. Второй борт строится зеркально.
    private static final int[][] HULLS = {
        {0,-29, 22,14, 12,22, 0,13},
        {0,-29, 8,-9, 25,-15, 20,16, 8,23, 0,15},
        {0,-28, 16,-15, 26,7, 18,21, 0,17},
        {0,-20, 17,-23, 25,-8, 24,12, 12,22, 0,13},
        {0,-25, 10,-12, 25,-18, 19,5, 25,15, 8,22, 0,16},
        {0,-29, 9,-7, 26,-9, 19,17, 7,25, 0,10},
        {0,-27, 15,-20, 24,-9, 20,-1, 27,9, 14,23, 0,18}
    };
    private static final int[] PAINT = {0xfb693c,0xffac37,0xf5df86,0x68ddcf,0xda8ffc,0x76b8ff,0xa893ff};
    private static final BufferedImage[][][] SPRITES = makeSprites();

    private static BufferedImage[][][] makeSprites() {
        var sprites = new BufferedImage[7][3][2];
        for (int type = 0; type < 7; type++) {
            int[] edge = HULLS[type];
            var hull = new java.awt.Polygon();
            for (int i = 0; i < edge.length; i += 2) hull.addPoint(edge[i], edge[i + 1]);
            for (int i = edge.length - 4; i > 0; i -= 2) hull.addPoint(-edge[i], edge[i + 1]);
            for (int rank = 0; rank < 3; rank++) {
                for (int flash = 0; flash < 2; flash++) {
                    var image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = image.createGraphics();
                    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    g.translate(32, 32);
                    Color metal = flash == 1 ? UiTheme.DANGER : new Color(PAINT[type]);
                    g.setPaint(new java.awt.GradientPaint(-19,-18,metal,18,20,metal.darker().darker()));
                    g.fill(hull);
                    g.setColor(metal.brighter());
                    g.setStroke(new BasicStroke(2));
                    g.draw(hull);
                    g.setColor(new Color(0x182940));
                    g.fillOval(-8,-11,16,21);
                    g.setColor(UiTheme.TEXT);
                    g.fillOval(-4,-7,7,9);
                    for (int stripe = 0; stripe <= rank; stripe++) {
                        int y = 6 + stripe * 4;
                        g.drawLine(-14,y,-9,y+2);
                        g.drawLine(14,y,9,y+2);
                    }
                    g.dispose();
                    sprites[type][rank][flash] = image;
                }
            }
        }
        return sprites;
    }

    /** Координаты, скорость, радиус, запас здоровья, тип и ранг задают поведение врага. */
    private double x;
    private double y;
    private final int r;
    private double dx;
    private double dy;
    private double rad;
    private final double speed;
    private int health;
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

    /** Отступить может только выживший. Уже известный соперник удерживает своё место. */
    public Rival retreatAfterHit(Rival current) {
        if (dead || rivalLevel >= Rival.MAX_LEVEL || (current != null && rivalLevel == 0)) return null;
        return new Rival(type, rank, rivalLevel + 1);
    }

    /** Создаёт врага заданного типа и ранга, назначая ему размер, скорость и здоровье. */
    public Enemy(int type, int rank, int wave, int rivalLevel, Style style) {
        this.wave = wave;
        this.rivalLevel = rivalLevel;
        this.style = style;
        if (type < 1 || type > 7 || rank < 1 || rank > 3) {
            throw new IllegalArgumentException("Неверный тип или ранг врага: " + type + ", " + rank);
        }
        this.type = type;
        this.rank = rank;
        // У семи типов по три размера. Обломки на ранг ниже быстрее и слабее родителя.
        int sizeIndex = (type - 1) * 3 + (rank - 1);
        this.r = (int) Math.round((4 + sizeIndex) * 1.75);
        // Рост постепенно замедляется. Скорость приближается к +22%, прочность к +50%.
        double growth = (wave - 1.0) / (wave + 39.0);
        this.health = (int) Math.round((2 + sizeIndex) * (1 + 0.50 * growth)) + rivalLevel * 3;
        // В Normal при 60 шагах в секунду скорость плавно снижается со 180 до 60 пикселей в секунду.
        this.speed = (3.0 - 0.10 * sizeIndex) * GamePanel.getGameMode().getEnemySpeedMultiplier()
                * (1 + 0.22 * growth);
        this.x = Math.random() * (double)GamePanel.WIDTH / 2.0 + (double)(GamePanel.WIDTH / 4);
        this.y = -this.r;
        double angle = Math.random() * 140.0 + 20.0;
        this.rad = Math.toRadians(angle);
        this.dx = Math.cos(this.rad) * this.speed;
        this.dy = Math.sin(this.rad) * this.speed;
        this.ready = false;
        this.dead = false;
        this.hit = false;
        this.hitTimer = 0L;
        this.doubDamage = false;
        this.tripleDamage = false;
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
    public void hit() {
        int damage = this.tripleDamage ? 6 : this.doubDamage ? 3 : 1;
        this.health -= damage;
        if (this.health <= 0) {
            this.dead = true;
        }
        this.hit = true;
        this.hitTimer = System.nanoTime();
    }

    private int fragmentCount() {
        return switch (type) {
            case 1 -> 5;
            case 2 -> 4;
            case 3, 4 -> 3;
            case 5, 6, 7 -> 2;
            default -> 0;
        };
    }

    /** Враги ранга выше первого распадаются на несколько врагов того же типа рангом ниже. */
    public void explode() {
        if (this.rank > 1) {
            int amount = fragmentCount();
            for (int i = 0; i < amount; ++i) {
                Enemy e = new Enemy(type, rank - 1, wave, 0, Style.DRIFTER);
                e.setSlow(this.slow);
                if (this.tripleDamage) {
                    e.setTripleDamage();
                } else if (this.doubDamage) {
                    e.setDoubDamage();
                }
                e.x = this.x;
                e.y = this.y;
                double angle = !this.ready ? Math.random() * 140.0 + 20.0 : Math.random() * 306.0;
                e.rad = Math.toRadians(angle);
                e.dx = Math.cos(e.rad) * e.speed;
                e.dy = Math.sin(e.rad) * e.speed;
                GamePanel.enemies.add(e);
            }
        }
    }

    /** Обновляет движение, отражение от границ, состояние готовности и вспышку после попадания. */
    public void update() {
        double movement = slow ? 0.3 : 1.0;
        if (ready && style != Style.DRIFTER) {
            maneuverTick = (maneuverTick + 1) % 180;
            if (style == Style.HUNTER && maneuverTick % 60 == 0) {
                // Небольшая поправка курса раз в секунду оставляет время увернуться.
                double target = Math.atan2(GamePanel.player.getY() - y, GamePanel.player.getX() - x);
                double angle = Math.atan2(dy, dx);
                double turn = Math.IEEEremainder(target - angle, 2 * Math.PI);
                double limit = 0.35 + rivalLevel * 0.12;
                steer(angle + Math.max(-limit, Math.min(limit, turn)));
            } else if (style == Style.WEAVER) {
                steer(Math.atan2(dy, dx) + 0.038 * Math.cos(maneuverTick * Math.PI / 45));
            } else if (style == Style.DASHER && maneuverTick >= 156) {
                movement *= 1.8;
            }
        }
        x += dx * movement;
        y += dy * movement;
        if (!this.ready && this.x > (double)this.r && this.x < (double)(GamePanel.WIDTH - this.r) && this.y > (double)this.r && this.y < (double)GamePanel.HEIGHT) {
            this.ready = true;
        }
        if (this.x < (double)this.r && this.dx < 0.0) {
            this.dx = -this.dx;
        }
        if (this.y < (double)this.r && this.dy < 0.0) {
            this.dy = -this.dy;
        }
        if (this.x > (double)(GamePanel.WIDTH - this.r) && this.dx > 0.0) {
            this.dx = -this.dx;
        }
        if (this.y > (double)(GamePanel.HEIGHT - this.r) && this.dy > 0.0) {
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
        g.translate(x, y);
        g.rotate(Math.atan2(dy, dx) + Math.PI / 2);
        g.drawImage(SPRITES[type - 1][rank - 1][hit ? 1 : 0], -r, -r, 2 * r, 2 * r, null);
        // Манёвр читается по метке на корпусе. Перед рывком появляется кольцо.
        if (style != Style.DRIFTER) {
            var stroke = g.getStroke();
            g.setStroke(MARKER);
            g.setColor(style == Style.HUNTER ? UiTheme.DANGER : style == Style.DASHER ? UiTheme.GOLD : UiTheme.CYAN);
            if (style == Style.HUNTER) {
                g.drawLine(-5, -r, 0, -r - 4);
                g.drawLine(5, -r, 0, -r - 4);
            } else if (style == Style.DASHER) {
                g.drawLine(-3, r / 2, -3, r);
                g.drawLine(3, r / 2, 3, r);
                if (maneuverTick >= 120 && maneuverTick < 156) g.drawOval(-r, -r, 2 * r, 2 * r);
            } else {
                g.fillOval(-r, -2, 4, 4);
                g.fillOval(r - 4, -2, 4, 4);
            }
            if (rivalLevel > 0) {
                g.setColor(UiTheme.GOLD);
                for (int a = 0; a < 360; a += 90) g.drawArc(-r-2, -r-2, 2*r+4, 2*r+4, a+12, 66);
            }
            g.setStroke(stroke);
        }
        g.setTransform(transform);
    }
}
