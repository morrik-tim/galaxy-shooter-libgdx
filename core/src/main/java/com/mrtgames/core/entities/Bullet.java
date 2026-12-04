package com.mrtgames.core.entities;

import com.mrtgames.core.main.GamePanel;
import java.awt.Color;
import java.awt.Graphics2D;

/** Снаряд игрока: летит по заданному углу и удаляется за границами игрового поля. */
public class Bullet {
    private double x;
    private double y;
    private final int r;
    private final double dx;
    private final double dy;
    private final double rad;
    private final double speed;
    private final Color color;
    private boolean consumed;

    /** Создаёт снаряд в точке выстрела; угол задаётся в градусах. */
    public Bullet(double angle, int x, int y) {
        this.x = x;
        this.y = y;
        this.r = 2;
        this.rad = Math.toRadians(angle);
        this.speed = 7.0;
        this.dx = Math.cos(this.rad) * this.speed;
        this.dy = Math.sin(this.rad) * this.speed;
        this.color = Color.YELLOW;
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    public double getR() {
        return this.r;
    }

    /** Помечает снаряд, попавший во врага, для удаления после прохода по списку. */
    public void consume() {
        this.consumed = true;
    }

    public boolean isConsumed() {
        return this.consumed;
    }

    /** Перемещает снаряд на один шаг и сообщает, пора ли удалить его с экрана. */
    public boolean update() {
        this.x += this.dx;
        this.y += this.dy;
        return this.x < (double)(-this.r) || this.x > (double)(GamePanel.WIDTH + this.r) || this.y < (double)(-this.r) || this.y > (double)(GamePanel.HEIGHT + this.r);
    }

    public void draw(Graphics2D g) {
        g.setColor(this.color);
        g.fillOval((int)(this.x - (double)this.r), (int)(this.y - (double)this.r), 2 * this.r, 2 * this.r);
    }
}
