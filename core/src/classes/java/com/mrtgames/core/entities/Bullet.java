package com.mrtgames.core.entities;

import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.MissileSpec;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.coop.GamePanel;

/** Снаряд игрока: летит по заданному углу и удаляется за границами игрового поля. */
public class Bullet {
    public static double radius() { return 2 * GamePanel.shotScale(); }
    private double x;
    private double y;
    private double dx;
    private double dy;
    private int bounces;
    private int penetration;
    private static final double SPEED = 7;
    private Enemy firstHit;
    private Enemy[] otherHits;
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
    public final MissileSpec guidance;
    // Смена орудия не меняет снаряды, уже находящиеся в полёте.
    public final Loadout.Part round;
    public final Loadout firingParts;
    public final boolean wornWing;
    /** Внешний вид фиксируется в момент выстрела, как и тип боеприпаса. */
    public final int visualTier;

    /** Создаёт снаряд в точке выстрела; угол задаётся в градусах. */
    public com.mrtgames.core.entities.player.Player shooter;

    public Bullet(double angle, int x, int y, ShipProgress ship) {
        this(angle,x,y,ship,false);
    }

    public Bullet(double angle, int x, int y, ShipProgress ship, boolean missile) {
        this(angle, x, y, ship, missile, missile ? null : Loadout.Slot.NOSE);
    }

    public Bullet(double angle, int x, int y, ShipProgress ship, boolean missile, Loadout.Slot mount) {
        this.missile = missile;
        visualTier=Math.min(3,Math.max(0,(ship.rank(ShipProgress.SystemType.POWER)-1)/3));
        guidance = missile ? MissileSpec.forShip(ship, mount) : null;
        firingParts = ship.active();
        wornWing = !missile && (mount == Loadout.Slot.LEFT_WING || mount == Loadout.Slot.RIGHT_WING)
                && firingParts.at(mount).worn();
        round = ship.roundFor(mount);
        bounces = missile ? 0 : ship.effectivePerk(Perk.BOUNCE) + firingParts.ricochets();
        penetration = missile ? 0 : ship.effectivePerk(Perk.PIERCE);
        this.x = x;
        this.y = y;
        double rad = Math.toRadians(angle);
        double speed = missile ? guidance.speed() : SPEED;
        this.dx = Math.cos(rad) * speed;
        this.dy = Math.sin(rad) * speed;
    }

    private boolean alreadyHit(Enemy enemy) {
        if (enemy == firstHit) return true;
        for (int i = 1; i < contacts; i++) if (otherHits[i-1] == enemy) return true;
        return false;
    }

    /** На каждом попадании тратим либо отскок, либо пробитие. */
    public boolean registerHit(Enemy enemy) {
        if (consumed || alreadyHit(enemy)) return false;
        if (bounces == 0 && penetration == 0) {
            contacts++;
            consume();
            return true;
        }
        if (contacts == 0) firstHit = enemy;
        else {
            if (otherHits == null) otherHits = new Enemy[penetration + bounces];
            otherHits[contacts-1] = enemy;
        }
        contacts++;
        if (bounces == 0) penetration--;
        return true;
    }

    /** Вызывается после урона и взрывов, чтобы выбрать выжившую цель.
     * Направление задаём один раз, движения врага пуля не отслеживает. */
    public boolean bounceFrom(Enemy source) {
        if (consumed || bounces == 0 || contactsAtBounce == contacts) return false;
        // Сначала тратим перк без ограничения дальности, затем локальные отскоки комплекта.
        boolean local = bounces <= firingParts.ricochets();
        bounces--;
        reflected = true;
        contactsAtBounce = contacts;
        double nearest = Double.POSITIVE_INFINITY;
        double vx = 0, vy = 0;
        for (int i = 0; i < GamePanel.enemies.size(); i++) {
            Enemy next = GamePanel.enemies.get(i);
            if (next.isDead() || alreadyHit(next)) continue;
            double tx = next.getX(), ty = next.getY();
            if (tx < 0 || tx > GamePanel.fieldWidth() || ty < 0 || ty > GamePanel.HEIGHT) continue;
            double sx = tx - x, sy = ty - y;
            double distance = sx*sx + sy*sy;
            if (local && distance > Loadout.BANK_RANGE * Loadout.BANK_RANGE) continue;
            if (distance > 0 && distance < nearest) {
                nearest = distance;
                vx = sx;
                vy = sy;
            }
        }
        if (nearest < Double.POSITIVE_INFINITY) {
            double scale = SPEED / Math.sqrt(nearest);
            dx = vx * scale;
            dy = vy * scale;
        } else {
            // Отражение от касательной к корпусу. В центре нормаль не определена.
            double nx = x - source.getX(), ny = y - source.getY();
            double norm = nx*nx + ny*ny;
            if (norm < 1e-8) {
                dx = -dx;
                dy = -dy;
            } else {
                double factor = 2 * (dx*nx + dy*ny) / norm;
                dx -= factor*nx;
                dy -= factor*ny;
            }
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
                angle += Math.max(-guidance.turn(),Math.min(guidance.turn(),turn));
                dx = guidance.speed()*Math.cos(angle); dy = guidance.speed()*Math.sin(angle);
            }
        }
        this.x += this.dx;
        this.y += this.dy;
        double r = radius();
        return x < -r || x > GamePanel.fieldWidth() + r || y < -r || y > GamePanel.HEIGHT + r;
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
