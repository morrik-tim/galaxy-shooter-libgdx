package com.mrtgames.core.entities;

import com.mrtgames.core.ui.UiTheme;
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
    private static final Color TRAIL = new Color(255, 167, 66, 90);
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
        int headX = (int) Math.round(x), headY = (int) Math.round(y);
        g.setColor(TRAIL);
        g.drawLine((int) Math.round(x - dx), (int) Math.round(y - dy), headX, headY);
        g.setColor(UiTheme.GOLD);
        g.fillOval(headX - r, headY - r, 2 * r, 2 * r);
        g.setColor(UiTheme.TEXT);
        g.fillOval(headX - 1, headY - 1, 2, 2);
    }
}
