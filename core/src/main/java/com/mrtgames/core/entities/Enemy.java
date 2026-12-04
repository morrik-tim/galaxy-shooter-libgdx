package com.mrtgames.core.entities;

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
                    Color metal = flash == 1 ? new Color(0xffb4a2) : new Color(PAINT[type]);
                    g.setPaint(new java.awt.GradientPaint(-19,-18,metal,18,20,metal.darker().darker()));
                    g.fill(hull);
                    g.setColor(metal.brighter());
                    g.setStroke(new BasicStroke(2));
                    g.draw(hull);
                    g.setColor(new Color(0x182940));
                    g.fillOval(-8,-11,16,21);
                    g.setColor(Color.WHITE);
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
    private int r;
    private double dx;
    private double dy;
    private double rad;
    private double speed;
    private int health;
    private int type;
    private int rank;
    /** Флаги анимации, смерти, временного замедления и усиленного урона. */
    private boolean ready;
    private boolean dead;
    private boolean hit;
    private long hitTimer;
    private boolean doubDamage;
    private boolean tripleDamage;
    private boolean slow;
    public BufferedImage img;

    /** Создаёт врага заданного типа и ранга, назначая ему размер, скорость и здоровье. */
    public Enemy(int type, int rank) {
        if (type < 1 || type > 7 || rank < 1 || rank > 3) {
            throw new IllegalArgumentException("Неверный тип или ранг врага: " + type + ", " + rank);
        }
        this.type = type;
        this.rank = rank;
        if (type == 1) {
            if (rank == 1) {
                this.speed = 2.0;
                this.r = 4;
                this.health = 2;
            }
            if (rank == 2) {
                this.speed = 3.0;
                this.r = 5;
                this.health = 3;
            }
            if (rank == 3) {
                this.speed = 1.5;
                this.r = 6;
                this.health = 6;
            }
        }
        if (type == 2) {
            if (rank == 1) {
                this.speed = 4.0;
                this.r = 7;
                this.health = 3;
            }
            if (rank == 2) {
                this.speed = 2.0;
                this.r = 8;
                this.health = 6;
            }
            if (rank == 3) {
                this.speed = 1.5;
                this.r = 9;
                this.health = 8;
            }
        }
        if (type == 3) {
            if (rank == 1) {
                this.speed = 2.5;
                this.r = 10;
                this.health = 7;
            }
            if (rank == 2) {
                this.speed = 1.7;
                this.r = 11;
                this.health = 8;
            }
            if (rank == 3) {
                this.speed = 1.0;
                this.r = 12;
                this.health = 12;
            }
        }
        if (type == 4) {
            if (rank == 1) {
                this.speed = 2.0;
                this.r = 13;
                this.health = 8;
            }
            if (rank == 2) {
                this.speed = 1.0;
                this.r = 14;
                this.health = 8;
            }
            if (rank == 3) {
                this.speed = 1.0;
                this.r = 15;
                this.health = 15;
            }
        }
        if (type == 5) {
            if (rank == 1) {
                this.speed = 3.0;
                this.r = 16;
                this.health = 10;
            }
            if (rank == 2) {
                this.speed = 3.0;
                this.r = 17;
                this.health = 11;
            }
            if (rank == 3) {
                this.speed = 4.0;
                this.r = 18;
                this.health = 7;
            }
        }
        if (type == 6) {
            if (rank == 1) {
                this.speed = 3.0;
                this.r = 19;
                this.health = 11;
            }
            if (rank == 2) {
                this.speed = 4.0;
                this.r = 20;
                this.health = 9;
            }
            if (rank == 3) {
                this.speed = 21.0;
                this.r = 21;
                this.health = 7;
            }
        }
        if (type == 7) {
            if (rank == 1) {
                this.speed = 5.0;
                this.r = 22;
                this.health = 8;
            }
            if (rank == 2) {
                this.speed = 0.5;
                this.r = 23;
                this.health = 16;
            }
            if (rank == 3) {
                this.speed = 0.5;
                this.r = 24;
                this.health = 20;
            }
        }
        this.r = (int) Math.round(this.r * 1.75);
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

    public void setDoubFDamage() {
        this.doubDamage = false;
    }

    public void setTripleFDamage() {
        this.tripleDamage = false;
    }

    public boolean getDoubDamage() {
        return this.doubDamage;
    }

    public boolean getTripleDamage() {
        return this.tripleDamage;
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

    /** Враги ранга выше первого распадаются на несколько врагов того же типа рангом ниже. */
    public void explode() {
        if (this.rank > 1) {
            int amount = 0;
            if (this.type == 1) {
                amount = 5;
            }
            if (this.type == 2) {
                amount = 4;
            }
            if (this.type == 3) {
                amount = 3;
            }
            if (this.type == 4) {
                amount = 3;
            }
            if (this.type == 5) {
                amount = 2;
            }
            if (this.type == 6) {
                amount = 2;
            }
            if (this.type == 7) {
                amount = 2;
            }
            for (int i = 0; i < amount; ++i) {
                Enemy e = new Enemy(this.getType(), this.getRank() - 1);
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
        long elapsed;
        if (this.slow) {
            this.x += this.dx * 0.3;
            this.y += this.dy * 0.3;
        } else {
            this.x += this.dx;
            this.y += this.dy;
        }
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
        if (this.hit && (elapsed = (System.nanoTime() - this.hitTimer) / 1000000L) > 50L) {
            this.hit = false;
            this.hitTimer = 0L;
        }
    }

    public void draw(Graphics2D g) {
        var transform = g.getTransform();
        g.translate(x, y);
        g.rotate(Math.atan2(dy, dx) + Math.PI / 2);
        g.drawImage(SPRITES[type - 1][rank - 1][hit ? 1 : 0], -r, -r, 2 * r, 2 * r, null);
        g.setTransform(transform);
    }
}
