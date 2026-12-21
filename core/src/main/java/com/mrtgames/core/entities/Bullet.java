package com.mrtgames.core.entities;

import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GamePanel;

/** Снаряд игрока: летит по заданному углу и удаляется за границами игрового поля. */
public class Bullet {
    public static double radius() { return 2 * GamePanel.shotScale(); }
    private double x;
    private double y;
    private double dx;
    private double dy;
    private int bounces;
    private final int penetration;
    private Enemy firstHit;
    private Enemy[] otherHits;
    private int hits;
    private int contacts, contactsAtBounce, kills;
    private boolean reflected, waveSpent, scrapSpent;
    public boolean reflected() { return reflected; }
    public int beforeBounce() { return contactsAtBounce; }
    public int recordKill() { return ++kills; }
    public boolean spendWave() {
        if (waveSpent) return false;
        waveSpent = true;
        return true;
    }
    public boolean spendScrap() {
        if (scrapSpent) return false;
        scrapSpent = true;
        return true;
    }
    public int contacts() { return contacts; }
    private boolean consumed;
    public final boolean missile;
    // Смена орудия не меняет снаряды, уже находящиеся в полёте.
    public final Loadout.Part round;
    public final Loadout firingParts;

    /** Создаёт снаряд в точке выстрела; угол задаётся в градусах. */
    public Bullet(double angle, int x, int y, ShipProgress ship) {
        this(angle,x,y,ship,false);
    }

    public Bullet(double angle, int x, int y, ShipProgress ship, boolean missile) {
        this(angle, x, y, ship, missile, missile ? null : Loadout.Slot.NOSE);
    }

    public Bullet(double angle, int x, int y, ShipProgress ship, boolean missile, Loadout.Slot mount) {
        this.missile = missile;
        firingParts = ship.active();
        round = mount == null || (mount != Loadout.Slot.NOSE && ship.evolution().mark() < 3)
                ? Loadout.Part.STOCK : firingParts.ammo(mount);
        bounces = missile ? 0 : ship.effectivePerk(Perk.BOUNCE);
        penetration = missile ? 0 : ship.effectivePerk(Perk.PIERCE);
        this.x = x;
        this.y = y;
        double rad = Math.toRadians(angle);
        double speed = 7.0;
        this.dx = Math.cos(rad) * speed;
        this.dy = Math.sin(rad) * speed;
    }

    /** Одна цель получает урон только раз, даже при возврате через тот же корабль. */
    public boolean registerHit(Enemy enemy) {
        if (consumed || enemy == firstHit) return false;
        for (int i = 1; i < hits; i++) if (otherHits[i-1] == enemy) return false;
        contacts++;
        if (hits == penetration) consume();
        else {
            // До второго пробития массив не нужен. Рикошет не даёт повторно поразить ту же цель.
            if (hits == 0) firstHit = enemy;
            else {
                if (otherHits == null) otherHits = new Enemy[penetration - 1];
                otherHits[hits-1] = enemy;
            }
            hits++;
        }
        return true;
    }

    public double getX() {
        return this.x;
    }

    public double getY() {
        return this.y;
    }

    public double getR() {
        return radius();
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
        if (missile) {
            Enemy target = null;
            double nearest = Double.POSITIVE_INFINITY;
            for (var enemy : GamePanel.enemies) {
                if (enemy.isDead()) continue;
                double sx = enemy.getX() - x, sy = enemy.getY() - y;
                double distance = sx * sx + sy * sy;
                if (distance < nearest) { nearest = distance; target = enemy; }
            }
            if (target != null) {
                double angle = Math.atan2(dy,dx);
                double turn = Math.IEEEremainder(Math.atan2(target.getY()-y,target.getX()-x)-angle, 2*Math.PI);
                angle += Math.max(-.18,Math.min(.18,turn));
                dx = 5*Math.cos(angle); dy = 5*Math.sin(angle);
            }
        }
        this.x += this.dx;
        this.y += this.dy;
        boolean wallX = x < 0 || x > GamePanel.fieldWidth();
        boolean wallY = y < 0 || y > GamePanel.HEIGHT;
        if (!wallX && !wallY) return false;
        if (bounces == 0) {
            double r = radius();
            return x < -r || x > GamePanel.fieldWidth() + r || y < -r || y > GamePanel.HEIGHT + r;
        }
        // В углу отражаем обе координаты, сохраняя остаток шага и списывая один отскок.
        bounces--;
        reflected = true;
        contactsAtBounce = contacts;
        if (wallX) {
            x = x < 0 ? -x : 2 * GamePanel.fieldWidth() - x;
            dx = -dx;
        }
        if (wallY) {
            y = y < 0 ? -y : 2 * GamePanel.HEIGHT - y;
            dy = -dy;
        }
        return false;
    }

    /** Направление после наведения или отскока нужно для ориентации следа. */
    public double velocityX() { return dx; }
    public double velocityY() { return dy; }
    public boolean piercing() { return penetration > 0; }
    public boolean canBounce() { return bounces > 0; }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        x *= ratio;
    }
}
