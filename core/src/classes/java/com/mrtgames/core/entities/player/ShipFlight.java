package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Evolution.Hull;

import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.coop.GamePanel;

import static com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.*;

/** Кинематика корабля. Скорость хранится в координатах поля независимо от режима управления. */
final class ShipFlight {
    /** Запас по краям учитывает разворот спрайта и его небольшую тряску при попадании. */
    static int movementMargin(double size) {
        return (int) Math.ceil(25 * GamePanel.shipScale() * size);
    }
    /** Скорость задаётся в пикселях в секунду; симуляция делает 60 шагов в секунду. */
    private static final double FIXED_STEP_SECONDS = 1.0 / GamePanel.UPDATE_RATE;
    private static final double BASE_MAX_VELOCITY = 160.0;
    private static final double SPEED_UPGRADE_BONUS = 10.0;
    private static final double CLASSIC_ACCELERATION = 200.0;
    private static final double BOOST_MULTIPLIER = 1.25;
    double x;
    double y;
    private double velocityX;
    private double velocityY;
    double stepX() { return velocityX * FIXED_STEP_SECONDS; }
    double stepY() { return velocityY * FIXED_STEP_SECONDS; }
    double headingDegrees;
    boolean worldRelative;
    double forwardJet, lateralJet;
    double flamePhase;
    float exhaust;
    long firedAt;
    int firedBarrels;

    void fired(int barrels) {
        firedAt=com.mrtgames.core.simulation.CombatClock.nanos();
        firedBarrels=barrels;
    }

    float muzzle() {
        if (firedBarrels==0) return 0;
        return Math.max(0,1-(com.mrtgames.core.simulation.CombatClock.nanos()-firedAt)/95_000_000f);
    }
    /** Команды движения до перевода в выбранную систему координат. */
    boolean left;
    boolean right;
    boolean up;
    boolean down;
    /** Рывок действует до отпускания кнопки или истечения таймера. */
    boolean shifting;

    ShipFlight() { reset(); }

    void reset() {
        this.x = (double) GamePanel.fieldWidth() / 2;
        this.y = (double) GamePanel.HEIGHT / 2 + 200;
        this.velocityX = 0.0;
        this.velocityY = 0.0;
        this.headingDegrees = forwardJet = lateralJet = 0.0;
        this.flamePhase = 0.0;
        exhaust=0;
        firedBarrels=0;
        shifting = false;
        this.left = false;
        this.right = false;
        this.up = false;
        this.down = false;
    }

    void advance(Player player) {
        headingDegrees = bearing();
        updateVelocity(player);
        updatePosition(movementMargin(player.progress().evolution().size()));
        headingDegrees = bearing();
        flamePhase += 0.47;
    }

    /** В режиме WORLD прицел не поворачивает вектор тяги. В обоих режимах сохраняется инерция. */
    private void updateVelocity(Player player) {
        double boost = this.shifting ? BOOST_MULTIPLIER : 1.0;
        int horizontalInput = (this.right ? 1 : 0) - (this.left ? 1 : 0);
        int verticalInput = (this.down ? 1 : 0) - (this.up ? 1 : 0);
        double handling = handling(player);
        double response = response(player);
        // Плавное зажигание и затухание, дрейф без тяги не разжигает сопло.
        // Переводим команду тяги в систему корпуса для корректного выбора сопел при довороте.
        double offset = worldRelative ? -Math.toRadians(headingDegrees) : 0;
        double lateral = horizontalInput * lateralFactor(player);
        forwardJet = -verticalInput * Math.cos(offset) - lateral * Math.sin(offset);
        lateralJet = lateral * Math.cos(offset) - verticalInput * Math.sin(offset);
        float demand = forwardJet > 0 ? (float)Math.min(1,.78*forwardJet*response*boost/Math.hypot(horizontalInput,1)) : 0;
        exhaust+=(demand-exhaust)*(demand>exhaust ? .34f : .19f);
        if (horizontalInput == 0 && verticalInput == 0) {
            coast(drag(player,handling,response));
            if (player.fault() == ShipFault.DRIVE) limitSpeed(cruiseSpeed(player)*boost);
            return;
        }
        accelerate(horizontalInput, verticalInput, lateral, acceleration(player, handling, response, boost));
        limitSpeed(cruiseSpeed(player)*boost);
    }

    private static double drag(Player player,double handling,double response) {
        return Math.exp((player.progress().evolution().mastered(Hull.INTERCEPTOR) ? -4 : -3)
                * Math.max(0, handling) * response * FIXED_STEP_SECONDS);
    }

    void coast(double drag) {
        velocityX *= drag;
        velocityY *= drag;
    }

    void accelerate(int horizontalInput,int verticalInput,double lateral,double thrust) {
        double inputLength = Math.hypot(horizontalInput, verticalInput);
        double acceleration = thrust * FIXED_STEP_SECONDS / inputLength;
        double heading = worldRelative ? 0 : Math.toRadians(headingDegrees);
        double cos = Math.cos(heading);
        double sin = Math.sin(heading);
        velocityX += (lateral * cos - verticalInput * sin) * acceleration;
        velocityY += (lateral * sin + verticalInput * cos) * acceleration;
    }

    private static double handling(Player player) {
        return Player.softLimit((1 + player.progress().upgrades(HANDLING) * .10)
                * player.progress().evolution().handling(), 1.65, 2.2) - 1;
    }

    private static double response(Player player) {
        return player.thrustFactor() * (player.fault() == ShipFault.MANEUVER ? .75 : 1);
    }

    private double acceleration(Player player, double handling, double response, double boost) {
        double base = CLASSIC_ACCELERATION * (1 + handling) * response * boost;
        return shifting && player.progress().evolution().hasAbility(Hull.OVERDRIVE) ? base * 1.15 : base;
    }

    private static double lateralFactor(Player player) {
        return player.progress().evolution().hasAbility(Hull.INTERCEPTOR) ? 1.25 : 1;
    }

    double forwardAcceleration(Player player) {
        return acceleration(player, handling(player), response(player), shifting ? BOOST_MULTIPLIER : 1);
    }

    double lateralAcceleration(Player player) {
        return forwardAcceleration(player) * lateralFactor(player);
    }

    double cruiseSpeed(Player player) {
        double maxVelocity = (BASE_MAX_VELOCITY + (player.getSpeed() - 3) * SPEED_UPGRADE_BONUS)
                * Player.softLimit((1 + .05 * player.progress().upgrades(THRUST)) * player.progress().evolution().speed(), 1.32, 1.55);
        if (player.fault() == ShipFault.DRIVE && !(shifting && player.progress().evolution().mastered(Hull.OVERDRIVE)))
            maxVelocity *= .70;
        return maxVelocity * (1 + player.thrustFactor()) / 2;
    }

    void limitSpeed(double maxVelocity) {
        double currentSpeed = Math.hypot(this.velocityX, this.velocityY);
        if (currentSpeed > maxVelocity) {
            double scale = maxVelocity / currentSpeed;
            this.velocityX *= scale;
            this.velocityY *= scale;
        }
    }

    /** Нос корабля следует за прицелом в координатах игрового поля. */
    private double bearing() {
        return bearing(GamePanel.mouseX,GamePanel.mouseY);
    }

    double bearing(double aimX,double aimY) {
        double dx = aimX - this.x;
        double dy = aimY - (this.y + Player.SPRITE_CENTER_OFFSET_Y);
        return dx * dx + dy * dy >= 1.0 ? Math.toDegrees(Math.atan2(dx, -dy)) : headingDegrees;
    }

    /** Поле притяжения сдвигает корабль плавно, оставляя возможность выйти из зоны. */
    void pullTowards(double cx, double cy, double radius) {
        double distance = Math.hypot(cx - x, cy - y);
        if (distance < 1 || distance > radius) return;
        x += (cx - x) * .8 / distance;
        y += (cy - y) * .8 / distance;
    }

    void writeMotion(Player player,java.io.DataOutput out) throws java.io.IOException {
        out.writeFloat((float)velocityX);
        out.writeFloat((float)velocityY);
        out.writeFloat((float)forwardAcceleration(player));
        out.writeFloat((float)(cruiseSpeed(player)*(shifting?BOOST_MULTIPLIER:1)));
        out.writeFloat((float)drag(player,handling(player),response(player)));
        out.writeShort(movementMargin(player.progress().evolution().size()));
        out.writeBoolean(lateralFactor(player)>1);
        out.writeBoolean(player.fault()==ShipFault.DRIVE);
    }

    void velocity(double vx,double vy) { velocityX=vx; velocityY=vy; }

    /** Перемещает корабль по накопленной скорости и останавливает его у границы поля. */
    void updatePosition(int margin) {
        this.x += this.velocityX * FIXED_STEP_SECONDS;
        this.y += this.velocityY * FIXED_STEP_SECONDS;
        if (this.x < margin) {
            this.x = margin;
            if (this.velocityX < 0.0) this.velocityX = 0.0;
        } else if (this.x > GamePanel.fieldWidth() - margin) {
            this.x = GamePanel.fieldWidth() - margin;
            if (this.velocityX > 0.0) this.velocityX = 0.0;
        }
        if (this.y < margin) {
            this.y = margin;
            if (this.velocityY < 0.0) this.velocityY = 0.0;
        } else if (this.y > GamePanel.HEIGHT - margin) {
            this.y = GamePanel.HEIGHT - margin;
            if (this.velocityY > 0.0) this.velocityY = 0.0;
        }
    }

}
