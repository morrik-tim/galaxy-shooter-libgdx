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
    private double dx;
    private double dy;
    private int bounces;
    private final Enemy[] pierced;
    private int hits;
	private static final Color TRAIL = new Color(255, 167, 66, 90);
    private boolean consumed;

    /** Создаёт снаряд в точке выстрела; угол задаётся в градусах. */
    public Bullet(double angle, int x, int y, ShipProgress ship) {
        bounces = ship.effectivePerk(Perk.BOUNCE);
        int extra = ship.effectivePerk(Perk.PIERCE);
        pierced = extra == 0 ? null : new Enemy[extra];
        this.x = x;
        this.y = y;
        this.r = 2;
	    double rad = Math.toRadians(angle);
	    double speed = 7.0;
        this.dx = Math.cos(rad) * speed;
        this.dy = Math.sin(rad) * speed;
    }

    /** Одна цель получает урон только раз, даже при возврате через тот же корабль. */
    public boolean registerHit(Enemy enemy) {
        if (consumed) return false;
        for (int i = 0; i < hits; i++) if (pierced[i] == enemy) return false;
        if (pierced == null || hits == pierced.length) consume();
        else pierced[hits++] = enemy;
        return true;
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
        boolean wallX = x < 0 || x > GamePanel.WIDTH;
        boolean wallY = y < 0 || y > GamePanel.HEIGHT;
        if (!wallX && !wallY) return false;
        if (bounces == 0) return x < -r || x > GamePanel.WIDTH + r || y < -r || y > GamePanel.HEIGHT + r;
        // В углу отражаем обе координаты, сохраняя остаток шага и списывая один отскок.
        bounces--;
        if (wallX) {
            x = x < 0 ? -x : 2 * GamePanel.WIDTH - x;
            dx = -dx;
        }
        if (wallY) {
            y = y < 0 ? -y : 2 * GamePanel.HEIGHT - y;
            dy = -dy;
        }
        return false;
    }

    public void draw(Graphics2D g) {
        int headX = (int) Math.round(x), headY = (int) Math.round(y);
        g.setColor(TRAIL);
        g.drawLine((int) Math.round(x - dx), (int) Math.round(y - dy), headX, headY);
        g.setColor(pierced != null ? Perk.PIERCE.color : bounces > 0 ? Perk.BOUNCE.color : UiTheme.GOLD);
        g.fillOval(headX - r, headY - r, 2 * r, 2 * r);
        g.setColor(UiTheme.TEXT);
        g.fillOval(headX - 1, headY - 1, 2, 2);
    }
}
