package com.mrtgames.core.entities;

import com.mrtgames.core.main.GamePanel;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Игрок: хранит состояние корабля, управляет движением, стрельбой, жизнями и улучшениями. */
public class Player {
    /** Размер спрайта на игровом поле; сами PNG-файлы имеют повышенное разрешение. */
    private static final int SPRITE_WIDTH = 23;
    private static final int SPRITE_HEIGHT = 22;
    private static final int SPRITE_OFFSET_X = SPRITE_WIDTH / 2;
    private static final int SPRITE_OFFSET_Y = 8;
    private static final int SPRITE_RIGHT_EXTENT = SPRITE_WIDTH - SPRITE_OFFSET_X;
    private static final int SPRITE_BOTTOM_EXTENT = SPRITE_HEIGHT - SPRITE_OFFSET_Y;
    public static final int MAX_POWER_LEVEL = 5;
    private static final int MAX_SPEED = 6;
    private static final int[] DEFAULT_REQUIRED_POWER = {1, 2, 3, 4, 5, 6};
    /** Красный спрайт и тряска длятся столько же, сколько защита после попадания: 1,3 секунды. */
    private static final long DAMAGE_FEEDBACK_DURATION_NANOS = 1_300_000_000L;
    private static final double DAMAGE_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 40_000_000.0;
    private static final int DAMAGE_SHAKE_X_AMPLITUDE = 3;
    private static final int DAMAGE_SHAKE_Y_AMPLITUDE = 2;

    /** Координаты и размеры корабля; dx/dy хранят направление на текущий шаг обновления. */
    private int x;
    private int y;
    private int r = 4;
    private int dx = 0;
    private int dy = 0;
    private int speed = 3;
    /** Флаги удержания клавиш, которые читаются и сбрасываются в update(). */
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
        return this.x;
    }

    public int getY() {
        return this.y;
    }

    public int getR() {
        return this.r * 2;
    }

    public long getFiringDelay() {
        return this.firingDelay;
    }

    public long setFiringDelay() {
        return this.firingDelay -= 50L;
    }

    public int setX() {
        this.x = GamePanel.WIDTH / 2;
        return this.x;
    }

    public int setY() {
        this.y = GamePanel.HEIGHT / 2 + 200;
        return this.y;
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
        this.recovering = true;
        this.recoveryTimer = System.nanoTime();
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

    public void setLeft(boolean b) {
        this.left = b;
    }

    public void setRight(boolean b) {
        this.right = b;
    }

    public void setUp(boolean b) {
        this.up = b;
    }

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
        this.x = GamePanel.WIDTH / 2;
        this.y = GamePanel.HEIGHT / 2 + 200;
        this.dx = 0;
        this.dy = 0;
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
        System.arraycopy(DEFAULT_REQUIRED_POWER, 0, this.requiredPower, 0, DEFAULT_REQUIRED_POWER.length);
    }

    /** Восстанавливает постоянные характеристики корабля из контрольного пункта волны. */
    public void restoreFromCheckpoint(int lives, int score, int powerLevel, int power, int speed) {
        this.resetForNewRun();
        this.lives = Math.max(1, Math.min(10, lives));
        this.score = Math.max(0, score);
        this.powerLevel = Math.max(0, Math.min(MAX_POWER_LEVEL, powerLevel));
        this.speed = Math.max(3, Math.min(MAX_SPEED, speed));
        int maxStoredPower = this.powerLevel == MAX_POWER_LEVEL
                ? 0
                : this.requiredPower[this.powerLevel] - 1;
        this.power = Math.max(0, Math.min(maxStoredPower, power));
    }

    /** Сообщает, достигнута ли максимальная мощность оружия. */
    public boolean isPowerMaxed() {
        return this.powerLevel >= MAX_POWER_LEVEL;
    }

    /** Применяет нажатые направления, ограничивает корабль полем и выполняет выстрел по таймеру. */
    public void update() {
        long elapsed;
        if (this.left) {
            this.dx = -this.speed;
        }
        if (this.right) {
            this.dx = this.speed;
        }
        if (this.up) {
            this.dy = -this.speed;
        }
        if (this.down) {
            this.dy = this.speed;
        }
        if (this.shifting) {
            this.x += this.dx * 2;
            this.y += this.dy * 2;
        } else {
            this.x += this.dx;
            this.y += this.dy;
        }
        if (this.x < SPRITE_OFFSET_X) {
            this.x = SPRITE_OFFSET_X;
        }
        if (this.y < SPRITE_OFFSET_Y) {
            this.y = SPRITE_OFFSET_Y;
        }
        if (this.x > GamePanel.WIDTH - SPRITE_RIGHT_EXTENT) {
            this.x = GamePanel.WIDTH - SPRITE_RIGHT_EXTENT;
        }
        if (this.y > GamePanel.HEIGHT - SPRITE_BOTTOM_EXTENT) {
            this.y = GamePanel.HEIGHT - SPRITE_BOTTOM_EXTENT;
        }
        this.dx = 0;
        this.dy = 0;
        if (this.firing && (elapsed = (System.nanoTime() - this.firingTimer) / 1000000L) > this.firingDelay) {
            this.firingTimer = System.nanoTime();
            if (this.powerLevel < 2) {
                GamePanel.bullets.add(new Bullet(270.0, this.x, this.y));
            } else if (this.powerLevel == 2) {
                GamePanel.bullets.add(new Bullet(270.0, this.x + 5, this.y));
                GamePanel.bullets.add(new Bullet(270.0, this.x - 5, this.y));
            } else if (this.powerLevel == 3) {
                GamePanel.bullets.add(new Bullet(270.0, this.x + 5, this.y));
                GamePanel.bullets.add(new Bullet(270.0, this.x - 5, this.y));
                this.firingDelay = 180L;
            } else if (this.powerLevel == 4) {
                GamePanel.bullets.add(new Bullet(270.0, this.x, this.y));
                GamePanel.bullets.add(new Bullet(275.0, this.x + 5, this.y));
                GamePanel.bullets.add(new Bullet(265.0, this.x - 5, this.y));
            } else if (this.powerLevel == 5) {
                GamePanel.bullets.add(new Bullet(270.0, this.x, this.y));
                GamePanel.bullets.add(new Bullet(280.0, this.x + 7, this.y));
                GamePanel.bullets.add(new Bullet(275.0, this.x + 5, this.y));
                GamePanel.bullets.add(new Bullet(265.0, this.x - 5, this.y));
                GamePanel.bullets.add(new Bullet(260.0, this.x - 7, this.y));
                this.firingDelay = 150L;
            }
            GamePanel.a_fire.playPolyphonic();
        }
        if (this.recovering && System.nanoTime() - this.recoveryTimer >= DAMAGE_FEEDBACK_DURATION_NANOS) {
            this.recovering = false;
            this.recoveryTimer = 0L;
        }
    }

    /** Рисует корабль; во время временной защиты показывает мигающее изображение. */
    public void draw(Graphics2D g) {
        int shakeX = 0;
        int shakeY = 0;
        if (this.recovering) {
            // Смещается только изображение: координаты движения и столкновений игрока не меняются.
            double phase = (System.nanoTime() - this.recoveryTimer) * DAMAGE_SHAKE_ANGULAR_SPEED;
            shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SHAKE_X_AMPLITUDE);
            shakeY = (int) Math.round(Math.cos(phase * 1.3) * DAMAGE_SHAKE_Y_AMPLITUDE);
        }

        int drawX = Math.max(0, Math.min(GamePanel.WIDTH - SPRITE_WIDTH,
                this.x - SPRITE_OFFSET_X + shakeX));
        int drawY = Math.max(0, Math.min(GamePanel.HEIGHT - SPRITE_HEIGHT,
                this.y - SPRITE_OFFSET_Y + shakeY));
        if (this.recovering) {
            if (this.imgI != null) {
                // Масштаб сохраняет игровой размер 23×22, несмотря на более крупный исходный PNG.
                g.drawImage((Image)this.imgI, drawX, drawY, SPRITE_WIDTH, SPRITE_HEIGHT, null);
            }
        } else {
            if (this.img != null) {
                g.drawImage((Image)this.img, drawX, drawY, SPRITE_WIDTH, SPRITE_HEIGHT, null);
            }
        }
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
