package com.mrtgames.core.entities;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.main.GameMode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Игрок: хранит состояние корабля, управляет движением, стрельбой, жизнями и улучшениями. */
public class Player {
    /** Размер спрайта на игровом поле; сами PNG-файлы имеют повышенное разрешение. */
    private static final double SHIP_SCALE = 1.75;
    private static final int SPRITE_WIDTH = 23;
    private static final int SPRITE_HEIGHT = 22;
    /** Сохраняет прежнее положение изображения относительно координаты столкновения. */
    private static final double SPRITE_CENTER_OFFSET_Y = 3.0;
    /** Запас по краям учитывает разворот спрайта и его небольшую тряску при попадании. */
    private static final int MOVEMENT_MARGIN = 25;
    public static final int MAX_POWER_LEVEL = 5;
    private static final int MAX_SPEED = 6;
    /** Скорость задаётся в пикселях в секунду; симуляция делает 60 шагов в секунду. */
    private static final double FIXED_STEP_SECONDS = 1.0 / GamePanel.UPDATE_RATE;
    private static final double BASE_MAX_VELOCITY = 220.0;
    private static final double SPEED_UPGRADE_BONUS = 20.0;
    private static final double THRUST_ACCELERATION = 170.0;
    private static final double EASY_ACCELERATION = 260.0;
    private static final double COAST_DAMPING = Math.pow(0.35, FIXED_STEP_SECONDS);
    /** Мягкое торможение гасит скорость 220 px/s примерно за 1,2 секунды. */
    private static final double BRAKE_ACCELERATION = 180.0;
    private static final double BOOST_MULTIPLIER = 1.6;
    private static final double TURN_ACCELERATION = 420.0;
    private static final double MAX_TURN_RATE = 120.0;
    /** После отпускания A/D вращение затухает достаточно быстро для точного прицеливания. */
    private static final double TURN_DAMPING_PER_STEP = Math.pow(0.001, FIXED_STEP_SECONDS);
    private static final int[] DEFAULT_REQUIRED_POWER = {1, 2, 3, 4, 5, 6};
    /** Красный спрайт и тряска длятся столько же, сколько защита после попадания: 1,3 секунды. */
    private static final long DAMAGE_FEEDBACK_DURATION_NANOS = 1_300_000_000L;
    private static final double DAMAGE_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 40_000_000.0;
    private static final int DAMAGE_SHAKE_X_AMPLITUDE = 3;
    private static final int DAMAGE_SHAKE_Y_AMPLITUDE = 2;
    /** Рисунок очереди для каждого уровня оружия; в хардкоре каждый снаряд расходует патрон. */
    private static final int[][] SHOT_OFFSETS = {
            {0}, {0}, {5, -5}, {5, -5}, {0, 5, -5}, {0, 7, 5, -5, -7}
    };
    private static final double[][] SHOT_ANGLES = {
            {270.0}, {270.0}, {270.0, 270.0}, {270.0, 270.0},
            {270.0, 275.0, 265.0}, {270.0, 280.0, 275.0, 265.0, 260.0}
    };

    /** Положение, скорость и курс корабля; без тяги скорость сохраняется как в космосе. */
    private double x;
    private double y;
    private double velocityX;
    private double velocityY;
    private double headingDegrees;
    private double turnVelocity;
    private double flamePhase;
    private static final int COLLISION_RADIUS = (int) Math.round(8 * SHIP_SCALE);
    private int speed = 3;
    /** A/D поворачивают, W включает основной двигатель, S тормозит текущий дрейф. */
    private boolean left;
    private boolean right;
    private boolean up;
    private boolean down;
    /** Состояние стрельбы и время, когда был произведён последний выстрел. */
    private boolean firing = false;
    private long firingTimer;
    private long firingDelay = 200L;
    /** Рывок удваивает перемещение до отпускания клавиши Shift. */
    private boolean shifting;
    private boolean recovering = false;
    private long recoveryTimer = 0L;
    /** Игровые показатели и накопленная энергия оружия. */
    private int lives = 3;
    private int score = 0;
    private int powerLevel;
    private int power;
    private GameMode gameMode = GameMode.NORMAL;
    /** В обычном режиме значение -1 означает бесконечный боезапас. */
    private int ammo = GameMode.NORMAL.getStartingAmmo();
    private int armor;
    /** Порог энергии, необходимый для перехода на каждый уровень оружия. */
    private final int[] requiredPower = DEFAULT_REQUIRED_POWER.clone();
    public BufferedImage img;
    public BufferedImage imgI;

    public Player() {
        this.x = GamePanel.WIDTH / 2;
        this.y = GamePanel.HEIGHT / 2 + 200;
        this.firingTimer = System.nanoTime();
        this.img = loadImage("/com/mrtGames/res/img/ship.png");
        this.imgI = loadImage("/com/mrtGames/res/img/ship2.png");
    }

    public int getX() {
        return (int) Math.round(this.x);
    }

    public int getY() {
        return (int) Math.round(this.y);
    }

    public int getR() {
        return COLLISION_RADIUS;
    }

    public long getFiringDelay() {
        return this.firingDelay;
    }

    public long setFiringDelay() {
        return this.firingDelay -= 50L;
    }

    public int setX() {
        this.x = GamePanel.WIDTH / 2;
        this.velocityX = 0.0;
        return (int) Math.round(this.x);
    }

    public int setY() {
        this.y = GamePanel.HEIGHT / 2 + 200;
        this.velocityY = 0.0;
        return (int) Math.round(this.y);
    }

    public int getScore() {
        return this.score;
    }

    public void addScore(int i) {
        this.score += i;
    }

    public int setScore() {
        this.score = 0;
        return 0;
    }

    public int gainScore() {
        return this.score += 1 + (int)(Math.random() * 5.0);
    }

    public int getLives() {
        return this.lives;
    }

    public GameMode getGameMode() {
        return this.gameMode;
    }

    public int getAmmo() {
        return this.ammo;
    }

    public int getArmor() {
        return this.armor;
    }

    public int setLives() {
        this.lives = 3;
        return 3;
    }

    public void gainLife() {
        if (this.lives < 10) {
            ++this.lives;
        }
    }

    /** Снимает жизнь, уменьшает счёт на 3 очка и включает 1,3 секунды защиты и визуальной реакции на урон. */
    public void loseLife() {
        --this.lives;
        if (this.score >= 3) {
            this.score -= 3;
        }
        this.startDamageRecovery();
    }

    /** В хардкоре сначала расходует пластину брони и сохраняет обычную неуязвимость после удара. */
    public void takeDamage() {
        if (this.gameMode == GameMode.HARDCORE && this.armor > 0) {
            --this.armor;
            this.startDamageRecovery();
            return;
        }
        this.loseLife();
    }

    private void startDamageRecovery() {
        this.recovering = true;
        this.recoveryTimer = System.nanoTime();
    }

    /** Пополняет запас патронов, не превышая вместимость хардкорного режима. */
    public int gainAmmo(int amount) {
        if (!this.gameMode.hasLimitedAmmo() || amount <= 0) return 0;
        int previousAmmo = this.ammo;
        this.ammo = Math.min(this.gameMode.getMaxAmmo(), this.ammo + amount);
        return this.ammo - previousAmmo;
    }

    /** Восстанавливает броню до предела, заданного хардкорным режимом. */
    public int gainArmor(int amount) {
        if (this.gameMode != GameMode.HARDCORE || amount <= 0) return 0;
        int previousArmor = this.armor;
        this.armor = Math.min(this.gameMode.getMaxArmor(), this.armor + amount);
        return this.armor - previousArmor;
    }

    public int gainSpeed() {
        if (this.speed < MAX_SPEED) {
            ++this.speed;
        }
        return this.speed;
    }

    public int getSpeed() {
        return this.speed;
    }

    public int setSpeed() {
        this.speed = 3;
        return 3;
    }

    public boolean isDead() {
        return this.lives <= 0;
    }

    public boolean isRecovering() {
        return this.recovering;
    }

    /** Возвращает время начала защиты, чтобы экранный эффект начинался вместе с красным спрайтом. */
    public long getRecoveryStartedAtNanos() {
        return this.recoveryTimer;
    }

    /** A поворачивает корабль в NORMAL/HARDCORE и задаёт левую тягу в EASY. */
    public void setLeft(boolean b) {
        this.left = b;
    }

    /** D поворачивает корабль в NORMAL/HARDCORE и задаёт правую тягу в EASY. */
    public void setRight(boolean b) {
        this.right = b;
    }

    /** Включает тягу вперёд вдоль текущего курса (клавиша W). */
    public void setUp(boolean b) {
        this.up = b;
    }

    /** S тормозит дрейф в NORMAL/HARDCORE и задаёт движение вниз в EASY. */
    public void setDown(boolean b) {
        this.down = b;
    }

    public void setFiring(boolean b) {
        this.firing = b;
    }

    public void setShifting(boolean b) {
        this.shifting = b;
    }

    public boolean getShifting() {
        return this.shifting;
    }

    /** Накапливает энергию оружия и повышает его уровень при достижении порога. */
    public void increasePower(int i) {
        if (i <= 0 || this.powerLevel >= MAX_POWER_LEVEL) {
            return;
        }
        this.power += i;
        while (this.powerLevel < MAX_POWER_LEVEL
                && this.power >= this.requiredPower[this.powerLevel]) {
            this.power -= this.requiredPower[this.powerLevel];
            ++this.powerLevel;
        }
        if (this.powerLevel >= MAX_POWER_LEVEL) {
            this.power = 0;
        }
    }

    public int setPowerLevel() {
        this.powerLevel = 0;
        return 0;
    }

    public int getPowerLevel() {
        return this.powerLevel;
    }

    public int getPower() {
        return this.power;
    }

    public int setPower() {
        this.power = 0;
        return 0;
    }

    public int getRequiredPower() {
        return this.requiredPower[this.powerLevel];
    }

    public int setRequiredPower() {
        System.arraycopy(DEFAULT_REQUIRED_POWER, 0, this.requiredPower, 0, DEFAULT_REQUIRED_POWER.length);
        return this.requiredPower[this.powerLevel];
    }

    /** Полностью возвращает корабль к начальному состоянию нового забега. */
    public void resetForNewRun() {
        this.resetForNewRun(GameMode.NORMAL);
    }

    /** Сбрасывает забег и выдаёт стартовые ресурсы выбранного режима. */
    public void resetForNewRun(GameMode mode) {
        this.x = GamePanel.WIDTH / 2;
        this.y = GamePanel.HEIGHT / 2 + 200;
        this.velocityX = 0.0;
        this.velocityY = 0.0;
        this.headingDegrees = 0.0;
        this.turnVelocity = 0.0;
        this.flamePhase = 0.0;
        this.speed = 3;
        this.left = false;
        this.right = false;
        this.up = false;
        this.down = false;
        this.firing = false;
        this.firingTimer = System.nanoTime();
        this.firingDelay = 200L;
        this.shifting = false;
        this.recovering = false;
        this.recoveryTimer = 0L;
        this.lives = 3;
        this.score = 0;
        this.powerLevel = 0;
        this.power = 0;
        this.gameMode = mode == null ? GameMode.NORMAL : mode;
        this.ammo = this.gameMode.getStartingAmmo();
        this.armor = this.gameMode.getStartingArmor();
        System.arraycopy(DEFAULT_REQUIRED_POWER, 0, this.requiredPower, 0, DEFAULT_REQUIRED_POWER.length);
    }

    /** Восстанавливает постоянные характеристики корабля из контрольного пункта волны. */
    public void restoreFromCheckpoint(int lives, int score, int powerLevel, int power, int speed,
            GameMode mode, int ammo, int armor) {
        this.resetForNewRun(mode);
        this.lives = Math.max(1, Math.min(10, lives));
        this.score = Math.max(0, score);
        this.powerLevel = Math.max(0, Math.min(MAX_POWER_LEVEL, powerLevel));
        this.speed = Math.max(3, Math.min(MAX_SPEED, speed));
        this.ammo = this.gameMode.hasLimitedAmmo()
                ? Math.max(0, Math.min(this.gameMode.getMaxAmmo(), ammo))
                : GameMode.NORMAL.getStartingAmmo();
        this.armor = this.gameMode == GameMode.HARDCORE
                ? Math.max(0, Math.min(this.gameMode.getMaxArmor(), armor))
                : 0;
        int maxStoredPower = this.powerLevel == MAX_POWER_LEVEL
                ? 0
                : this.requiredPower[this.powerLevel] - 1;
        this.power = Math.max(0, Math.min(maxStoredPower, power));
    }

    /** Сообщает, достигнута ли максимальная мощность оружия. */
    public boolean isPowerMaxed() {
        return this.powerLevel >= MAX_POWER_LEVEL;
    }

    /** Обновляет движение и стрельбу; этот метод вызывается фиксированным шагом симуляции. */
    public void update() {
        long elapsed;
        this.updateRotation();
        this.updateVelocity();
        this.updatePosition();
        this.flamePhase += 0.47;

        if (this.firing && (elapsed = (System.nanoTime() - this.firingTimer) / 1000000L) > this.firingDelay
                && (!this.gameMode.hasLimitedAmmo() || this.ammo > 0)) {
            this.firingTimer = System.nanoTime();
            int patternIndex = Math.min(this.powerLevel, SHOT_OFFSETS.length - 1);
            int projectileCount = SHOT_OFFSETS[patternIndex].length;
            if (this.gameMode.hasLimitedAmmo()) {
                projectileCount = Math.min(projectileCount, this.ammo);
            }
            double headingRadians = Math.toRadians(this.headingDegrees);
            double spreadX = Math.cos(headingRadians);
            double spreadY = Math.sin(headingRadians);
            double forwardX = Math.sin(headingRadians);
            double forwardY = -Math.cos(headingRadians);
            for (int projectile = 0; projectile < projectileCount; projectile++) {
                double sideOffset = SHIP_SCALE * SHOT_OFFSETS[patternIndex][projectile];
                int spawnX = (int) Math.round(this.x + forwardX * (SPRITE_HEIGHT * SHIP_SCALE / 2.0)
                        + spreadX * sideOffset);
                int spawnY = (int) Math.round(this.y + SPRITE_CENTER_OFFSET_Y
                        + forwardY * (SPRITE_HEIGHT * SHIP_SCALE / 2.0) + spreadY * sideOffset);
                GamePanel.bullets.add(new Bullet(SHOT_ANGLES[patternIndex][projectile] + this.headingDegrees,
                        spawnX, spawnY));
            }
            if (this.gameMode.hasLimitedAmmo()) this.ammo -= projectileCount;
            if (this.powerLevel == 3) this.firingDelay = 180L;
            if (this.powerLevel == 5) this.firingDelay = 150L;
            if (projectileCount > 0) GamePanel.a_fire.playPolyphonic();
        }
        if (this.recovering && System.nanoTime() - this.recoveryTimer >= DAMAGE_FEEDBACK_DURATION_NANOS) {
            this.recovering = false;
            this.recoveryTimer = 0L;
        }
    }

    /** Применяет выбранную схему управления, сохраняя инерцию во всех режимах. */
    private void updateVelocity() {
        double boost = this.shifting ? BOOST_MULTIPLIER : 1.0;
        if (this.gameMode == GameMode.EASY) {
            this.updateEasyVelocity(boost);
            return;
        }
        if (this.down) {
            double currentSpeed = Math.hypot(this.velocityX, this.velocityY);
            if (currentSpeed > 0.0) {
                double reducedSpeed = Math.max(0.0, currentSpeed - BRAKE_ACCELERATION * FIXED_STEP_SECONDS);
                double scale = reducedSpeed / currentSpeed;
                this.velocityX *= scale;
                this.velocityY *= scale;
            }
            return;
        }
        if (!this.up) {
            this.velocityX *= COAST_DAMPING;
            this.velocityY *= COAST_DAMPING;
            return;
        }

        double headingRadians = Math.toRadians(this.headingDegrees);
        this.velocityX += Math.sin(headingRadians) * THRUST_ACCELERATION * boost * FIXED_STEP_SECONDS;
        this.velocityY -= Math.cos(headingRadians) * THRUST_ACCELERATION * boost * FIXED_STEP_SECONDS;
        double maxVelocity = (BASE_MAX_VELOCITY + (this.speed - 3) * SPEED_UPGRADE_BONUS) * boost;
        double currentSpeed = Math.hypot(this.velocityX, this.velocityY);
        if (currentSpeed > maxVelocity) {
            double scale = maxVelocity / currentSpeed;
            this.velocityX *= scale;
            this.velocityY *= scale;
        }
    }

    /** В лёгком режиме WASD создают тягу по экранным осям, а диагональ нормализуется. */
    private void updateEasyVelocity(double boost) {
        int horizontalInput = (this.right ? 1 : 0) - (this.left ? 1 : 0);
        int verticalInput = (this.down ? 1 : 0) - (this.up ? 1 : 0);
        if (horizontalInput == 0 && verticalInput == 0) return;

        double inputLength = Math.hypot(horizontalInput, verticalInput);
        double acceleration = EASY_ACCELERATION * boost * FIXED_STEP_SECONDS / inputLength;
        this.velocityX += horizontalInput * acceleration;
        this.velocityY += verticalInput * acceleration;

        double maxVelocity = (BASE_MAX_VELOCITY + (this.speed - 3) * SPEED_UPGRADE_BONUS) * boost;
        double currentSpeed = Math.hypot(this.velocityX, this.velocityY);
        if (currentSpeed > maxVelocity) {
            double scale = maxVelocity / currentSpeed;
            this.velocityX *= scale;
            this.velocityY *= scale;
        }
    }

    /** Разгоняет вращение на A/D и сохраняет короткую инерцию поворота после отпускания. */
    private void updateRotation() {
        if (this.gameMode == GameMode.EASY) {
            this.headingDegrees = 0.0;
            this.turnVelocity = 0.0;
            return;
        }
        int turnDirection = (this.right ? 1 : 0) - (this.left ? 1 : 0);
        if (turnDirection == 0) {
            this.turnVelocity *= TURN_DAMPING_PER_STEP;
            if (Math.abs(this.turnVelocity) < 0.5) this.turnVelocity = 0.0;
        } else {
            this.turnVelocity += turnDirection * TURN_ACCELERATION * FIXED_STEP_SECONDS;
            this.turnVelocity = Math.max(-MAX_TURN_RATE, Math.min(MAX_TURN_RATE, this.turnVelocity));
        }
        this.headingDegrees = (this.headingDegrees + this.turnVelocity * FIXED_STEP_SECONDS) % 360.0;
        if (this.headingDegrees < 0.0) this.headingDegrees += 360.0;
    }

    /** Перемещает корабль по накопленной скорости и останавливает его у границы поля. */
    private void updatePosition() {
        this.x += this.velocityX * FIXED_STEP_SECONDS;
        this.y += this.velocityY * FIXED_STEP_SECONDS;
        if (this.x < MOVEMENT_MARGIN) {
            this.x = MOVEMENT_MARGIN;
            if (this.velocityX < 0.0) this.velocityX = 0.0;
        } else if (this.x > GamePanel.WIDTH - MOVEMENT_MARGIN) {
            this.x = GamePanel.WIDTH - MOVEMENT_MARGIN;
            if (this.velocityX > 0.0) this.velocityX = 0.0;
        }
        if (this.y < MOVEMENT_MARGIN) {
            this.y = MOVEMENT_MARGIN;
            if (this.velocityY < 0.0) this.velocityY = 0.0;
        } else if (this.y > GamePanel.HEIGHT - MOVEMENT_MARGIN) {
            this.y = GamePanel.HEIGHT - MOVEMENT_MARGIN;
            if (this.velocityY > 0.0) this.velocityY = 0.0;
        }
    }

    /** Рисует двигатели позади повёрнутого корабля и мигающий спрайт защиты при попадании. */
    public void draw(Graphics2D g) {
        int shakeX = 0;
        int shakeY = 0;
        if (this.recovering) {
            // Смещается только изображение: координаты движения и столкновений игрока не меняются.
            double phase = (System.nanoTime() - this.recoveryTimer) * DAMAGE_SHAKE_ANGULAR_SPEED;
            shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SHAKE_X_AMPLITUDE);
            shakeY = (int) Math.round(Math.cos(phase * 1.3) * DAMAGE_SHAKE_Y_AMPLITUDE);
        }

        double drawCenterX = this.x + shakeX;
        double drawCenterY = this.y + SPRITE_CENTER_OFFSET_Y + shakeY;
        if (this.up && !this.down) this.drawMainEngineFlame(g, drawCenterX, drawCenterY);
        if (this.gameMode == GameMode.EASY && this.down && !this.up) {
            this.drawReversePuffs(g, drawCenterX, drawCenterY);
        }
        if (this.left != this.right) {
            // При A/D включается боковое корректирующее сопло на противоположной стороне.
            this.drawRotationPuffs(g, drawCenterX, drawCenterY, this.left ? 1 : -1);
        }

        Graphics2D shipGraphics = (Graphics2D) g.create();
        shipGraphics.translate(drawCenterX, drawCenterY);
        shipGraphics.scale(SHIP_SCALE, SHIP_SCALE);
        shipGraphics.rotate(Math.toRadians(this.headingDegrees));
        int spriteX = -SPRITE_WIDTH / 2;
        int spriteY = -SPRITE_HEIGHT / 2;
        if (this.recovering) {
            if (this.imgI != null) {
                shipGraphics.drawImage((Image) this.imgI, spriteX, spriteY,
                        SPRITE_WIDTH, SPRITE_HEIGHT, null);
            }
        } else {
            if (this.img != null) {
                shipGraphics.drawImage((Image) this.img, spriteX, spriteY,
                        SPRITE_WIDTH, SPRITE_HEIGHT, null);
            }
        }
        shipGraphics.dispose();
    }

    /** Рисует короткое красно-оранжевое пламя основного двигателя при нажатом W. */
    private void drawMainEngineFlame(Graphics2D g, double centerX, double centerY) {
        double pulse = 0.5 + 0.5 * Math.sin(this.flamePhase);
        float outerLength = (float) (7.0 + pulse * 4.0);
        Graphics2D flameGraphics = (Graphics2D) g.create();
        flameGraphics.translate(centerX, centerY);
        flameGraphics.scale(SHIP_SCALE, SHIP_SCALE);
        flameGraphics.rotate(Math.toRadians(this.headingDegrees));
        drawFlameShape(flameGraphics, 10.0f, outerLength, 4.2f,
                new Color(235, 43, 30, 210));
        drawFlameShape(flameGraphics, 10.0f, outerLength * 0.72f, 2.8f,
                new Color(255, 112, 23, 235));
        drawFlameShape(flameGraphics, 10.0f, outerLength * 0.43f, 1.3f,
                new Color(255, 220, 110, 245));
        flameGraphics.dispose();
    }

    /** Строит узкое пламя локально за соплом, чтобы оно поворачивалось вместе с корпусом. */
    private static void drawFlameShape(Graphics2D g, float startY, float length,
            float width, Color color) {
        Path2D.Float flame = new Path2D.Float();
        flame.moveTo(-width * 0.5f, startY);
        flame.curveTo(-width * 0.7f, startY + length * 0.35f,
                -width * 0.35f, startY + length * 0.8f, 0.0f, startY + length);
        flame.curveTo(width * 0.35f, startY + length * 0.8f,
                width * 0.7f, startY + length * 0.35f, width * 0.5f, startY);
        flame.closePath();
        g.setColor(color);
        g.fill(flame);
    }

    /** Показывает мягкие бело-голубые пшики маневрового сопла при повороте A/D. */
    private void drawRotationPuffs(Graphics2D g, double centerX, double centerY, int side) {
        double pulse = 0.5 + 0.5 * Math.sin(this.flamePhase * 1.7 + 0.8);
        Graphics2D puffGraphics = (Graphics2D) g.create();
        puffGraphics.translate(centerX, centerY);
        puffGraphics.scale(SHIP_SCALE, SHIP_SCALE);
        puffGraphics.rotate(Math.toRadians(this.headingDegrees));
        for (int puff = 0; puff < 4; puff++) {
            double distance = 1.5 + puff * (1.7 + pulse * 0.5);
            int size = 4 - puff / 2;
            int alpha = 205 - puff * 38;
            int puffX = (int) Math.round(side * (9.0 + distance));
            int puffY = (int) Math.round(1.0 + distance * 0.45);
            puffGraphics.setColor(new Color(136, 215, 255, Math.max(45, alpha / 2)));
            puffGraphics.fillOval(puffX - size / 2 - 1, puffY - size / 2 - 1, size + 2, size + 2);
            puffGraphics.setColor(new Color(239, 249, 255, alpha));
            puffGraphics.fillOval(puffX - size / 2, puffY - size / 2, size, size);
        }
        puffGraphics.dispose();
    }

    /** Показывает короткие холодные струи у носа при движении назад в лёгком режиме. */
    private void drawReversePuffs(Graphics2D g, double centerX, double centerY) {
        double pulse = 0.5 + 0.5 * Math.sin(this.flamePhase * 1.4);
        Graphics2D puffGraphics = (Graphics2D) g.create();
        puffGraphics.translate(centerX, centerY);
        puffGraphics.scale(SHIP_SCALE, SHIP_SCALE);
        for (int engineSide : new int[] {-1, 1}) {
            for (int puff = 0; puff < 3; puff++) {
                double distance = 1.5 + puff * (1.8 + pulse * 0.4);
                int size = 4 - puff / 2;
                int alpha = 205 - puff * 48;
                int puffX = (int) Math.round(engineSide * (3.0 + distance * 0.35));
                int puffY = (int) Math.round(-9.0 - distance);
                puffGraphics.setColor(new Color(136, 215, 255, Math.max(45, alpha / 2)));
                puffGraphics.fillOval(puffX - size / 2 - 1, puffY - size / 2 - 1,
                        size + 2, size + 2);
                puffGraphics.setColor(new Color(239, 249, 255, alpha));
                puffGraphics.fillOval(puffX - size / 2, puffY - size / 2, size, size);
            }
        }
        puffGraphics.dispose();
    }

    private static BufferedImage loadImage(String resourcePath) {
        try (InputStream input = Player.class.getResourceAsStream(resourcePath)) {
            return input == null ? null : ImageIO.read(input);
        }
        catch (java.io.IOException e) {
            return null;
        }
    }
}
