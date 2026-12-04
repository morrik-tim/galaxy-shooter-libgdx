package com.mrtgames.core.main;

import com.mrtgames.core.audio.Audio;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.Enemy;
import com.mrtgames.core.entities.Player;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.score.Records;
import com.mrtgames.core.screens.GameEnd;
import com.mrtgames.core.screens.GameOver;
import com.mrtgames.core.screens.Menu;
import com.mrtgames.core.screens.MainMenu;
import com.mrtgames.core.screens.Xxx;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.util.ColorPalette;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;

/** Координирует кадры, хранит общее состояние игры и передаёт обновления симуляции и рендереру. */
public class GamePanel
{
    /** Логический размер игрового поля; окно может иметь другой физический размер. */
    public static int WIDTH = 400;
    public static int HEIGHT = 600;
    /** Отдельные полосы интерфейса над и под игровым полем. */
    public static final int HUD_TOP_HEIGHT = 72;
    public static final int HUD_BOTTOM_HEIGHT = 48;
    public static final int FRAME_HEIGHT = HEIGHT + HUD_TOP_HEIGHT + HUD_BOTTOM_HEIGHT;
    /** Масштаб буфера Java2D; виртуальный игровой размер задаётся полями WIDTH и HEIGHT. */
    public static final int RENDER_SCALE = 1;
    /** Последние координаты указателя и состояния одноразовых команд ввода. */
    public static int mouseX;
    public static int mouseY;
    public static boolean enter;
    public static boolean res;
    public static boolean bksp;
    public static boolean leftMouse;
    public static boolean i;
    public static boolean y;
    public static boolean l;
    private BufferedImage image;
    private Graphics2D g;
    private AffineTransform baseTransform;
    private AffineTransform fieldTransform;
    /** Объекты, разделяющие игровую логику и рисование. */
    private final GameSimulation simulation = new GameSimulation();
    private final GameRenderer renderer = new GameRenderer();
    private static GameSimulation activeSimulation;
    private static ProgressSave.Checkpoint savedProgress;
    private static GameMode selectedMode = GameMode.NORMAL;
    private static GameMode gameMode = GameMode.NORMAL;
    private float updateAccumulator;
    private long titleTimer;
    private int fps;
    private int updates;
    /** Экранная вспышка и сдвиг короче красного состояния корабля. */
    private static final long DAMAGE_SCREEN_EFFECT_DURATION_NANOS = 1_000_000_000L;
    private static final double DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 45_000_000.0;
    private static final double DAMAGE_SCREEN_SHAKE_AMPLITUDE = 2.0;
    private static final int DAMAGE_SCREEN_FLASH_MAX_ALPHA = 75;
    private static final AffineTransform IDENTITY_TRANSFORM = new AffineTransform();
    private static final Color DAMAGE_BACKGROUND_COLOR = new Color(0, 0, 25);
    /** Симуляция выполняется с частотой 60 шагов в секунду независимо от частоты кадров окна. */
    public static final float UPDATE_RATE = 60.0f;
    public static final float UPDATE_INTERVAL = 1.6666667E7f;
    public static final long IDLE_TIME = 1L;
    /** Общее состояние, к которому обращаются восстановленные экраны и сущности. */
    public static Player player;
    public static Records records;
    public static ArrayList<Bullet> bullets;
    public static ArrayList<Enemy> enemies;
    public static ArrayList<PowerUp> powerUps;
    public static ArrayList<Explosion> explosions;
    public static ArrayList<PickupEffect> pickupEffects;
    public static ArrayList<Text> texts;
    public static STATES states;
    public static MainMenu mainMenu;
    public static Menu menu;
    public static GameOver gameOver;
    public static GameEnd gameEnd;
    public static Xxx xxx;
    public static Audio a_fire;
    public static Audio a_dead;
    public static Audio a_hit;
    public static Audio a_pickup;
    public static Audio a_powerup;
    public static Audio a_msc;

    public GamePanel() {
    }

    /** Создаёт буфер кадра, игрока, списки объектов, экраны и заранее загружает звуки. */
    public void initialize() {
        this.image = new BufferedImage(WIDTH * RENDER_SCALE, FRAME_HEIGHT * RENDER_SCALE,
                BufferedImage.TYPE_INT_RGB);
        this.g = this.image.createGraphics();
        this.g.scale(RENDER_SCALE, RENDER_SCALE);
        this.baseTransform = this.g.getTransform();
        this.fieldTransform = new AffineTransform(this.baseTransform);
        this.fieldTransform.translate(0, HUD_TOP_HEIGHT);
        this.g.setTransform(this.fieldTransform);
        this.g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        this.g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        // Плавно уменьшает изображения высокого разрешения до игрового размера спрайта.
        this.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        player = new Player();
        records = new Records();
        savedProgress = ProgressSave.load();
        selectedMode = GameMode.NORMAL;
        gameMode = GameMode.NORMAL;
        bullets = new ArrayList<>();
        enemies = new ArrayList<>();
        powerUps = new ArrayList<>();
        explosions = new ArrayList<>();
        pickupEffects = new ArrayList<>();
        texts = new ArrayList<>();
        mainMenu = new MainMenu();
        menu = new Menu();
        xxx = new Xxx();
        gameOver = new GameOver();
        gameEnd = new GameEnd();
        enter = false;
        res = false;
        bksp = false;
        leftMouse = false;
        i = false;
        y = false;
        l = false;
        this.simulation.reset();
        activeSimulation = this.simulation;
        this.updateAccumulator = 0f;
        this.titleTimer = 0L;
        this.fps = 0;
        this.updates = 0;
        a_fire = new Audio("/com/mrtGames/res/snd/fire.wav", 0.4, player.getFiringDelay());
        a_dead = new Audio("/com/mrtGames/res/snd/dead.wav", 0.55);
        a_hit = new Audio("/com/mrtGames/res/snd/hit.wav", 0.55);
        a_pickup = new Audio("/com/mrtGames/res/snd/pickup.wav", 0.55);
        a_powerup = new Audio("/com/mrtGames/res/snd/powerup.wav", 0.55);
        a_msc = new Audio("/com/mrtGames/res/snd/msc.wav", 0.55);
        a_fire.prepare();
        a_fire.prepareOverlapVoice();
        a_dead.prepare();
        a_hit.prepare();
        a_pickup.prepare();
        a_powerup.prepare();
        a_msc.prepare();
    }

    /** Возвращает готовый кадр, который LibGDX затем переносит в текстуру. */
    public BufferedImage getFrameImage() {
        return this.image;
    }

    /** Ограничивает скачки времени, обновляет игру с частотой 60 шагов в секунду и рисует текущий экран. */
    public void renderFrame(float deltaSeconds) {
        if (this.image == null) return;
        if (i && l && y) states = STATES.XXX;

        float clampedDelta = Math.min(deltaSeconds, 0.25f);
        this.updateAccumulator += clampedDelta;
        while (this.updateAccumulator >= 1f / UPDATE_RATE) {
            if (states == STATES.PLAY) {
                this.simulation.update();
                ++this.updates;
            }
            this.updateAccumulator -= 1f / UPDATE_RATE;
        }

        if (states == STATES.PLAY) {
            this.renderer.updatePauseButton(mouseX, mouseY, leftMouse);
        }

        long damageEffectElapsed = this.getDamageEffectElapsedNanos();
        boolean damageEffectActive = damageEffectElapsed >= 0L
                && damageEffectElapsed < DAMAGE_SCREEN_EFFECT_DURATION_NANOS;
        this.g.setTransform(this.baseTransform);
        this.g.setColor(DAMAGE_BACKGROUND_COLOR);
        this.g.fillRect(0, 0, WIDTH, FRAME_HEIGHT);
        this.renderer.renderHudBackdrop(this.g, states == STATES.PLAY);
        if (damageEffectActive) {
            this.beginDamageScreenEffect(damageEffectElapsed);
        } else {
            this.g.setTransform(this.fieldTransform);
        }

        this.renderer.renderBackground(this.g);

        if (states == STATES.MENUDEF) {
            mainMenu.update();
            mainMenu.draw(this.g);
            this.startMenuMusic();
        } else if (states == STATES.MENU) {
            menu.update();
            menu.draw(this.g);
            this.startMenuMusic();
        } else if (states == STATES.XXX) {
            xxx.update();
            xxx.draw(this.g);
            this.startMenuMusic();
        } else if (states == STATES.GAMEOVER) {
            gameOver.update();
            gameOver.draw(this.g);
            this.startMenuMusic();
        } else if (states == STATES.GAMEEND) {
            gameEnd.update();
            gameEnd.draw(this.g);
            this.startMenuMusic();
        } else if (states == STATES.PLAY) {
            this.renderer.render(this.g, this.simulation);
            if (a_msc.isPlaying()) a_msc.stop();
        }

        if (damageEffectActive) {
            this.finishDamageScreenEffect(damageEffectElapsed);
        }
        this.g.setTransform(this.baseTransform);
        if (states == STATES.PLAY) this.renderer.renderHud(this.g, this.simulation);

        this.titleTimer += (long) (clampedDelta * 1_000_000_000L);
        ++this.fps;
        if (this.titleTimer >= 1_000_000_000L) {
            Game.setTitle("Galaxy Shooter " + GameVersion.VERSION + "|FPS: " + this.fps
                    + "|UPD: " + this.updates + "|UPDL: 0|");
            this.titleTimer %= 1_000_000_000L;
            this.fps = 0;
            this.updates = 0;
        }
    }

    /** Включает фоновую музыку экранов меню, если она ещё не играет. */
    private void startMenuMusic() {
        if (!a_msc.isPlaying()) a_msc.loop();
    }

    /** Очищает текущий забег и возвращает игрока к первой волне. */
    public static void restartRun() {
        clearSavedProgress();
        gameMode = selectedMode;
        if (player == null || bullets == null || enemies == null || powerUps == null
                || explosions == null || pickupEffects == null || texts == null) return;
        clearRunObjects();
        player.resetForNewRun(gameMode);
        if (activeSimulation != null) activeSimulation.reset();
        clearRunInput();
        states = STATES.PLAY;
    }

    /** Загружает сохранённые характеристики и продолжает с начала последней сохранённой волны. */
    public static boolean continueSavedRun() {
        ProgressSave.Checkpoint checkpoint = savedProgress;
        if (checkpoint == null || player == null || bullets == null || enemies == null || powerUps == null
                || explosions == null || pickupEffects == null || texts == null || activeSimulation == null) {
            return false;
        }
        clearRunObjects();
        gameMode = checkpoint.gameMode();
        selectedMode = gameMode;
        player.restoreFromCheckpoint(checkpoint.lives(), checkpoint.score(), checkpoint.powerLevel(),
                checkpoint.power(), checkpoint.speed(), checkpoint.gameMode(), checkpoint.ammo(),
                checkpoint.armor());
        activeSimulation.resumeAtWave(checkpoint.waveNumber());
        clearRunInput();
        states = STATES.PLAY;
        return true;
    }

    /** Записывает постоянные характеристики игрока при запуске каждой волны. */
    public static void saveProgress() {
        if (player == null || activeSimulation == null) return;
        int wave = activeSimulation.getWaveNumber();
        if (wave < 1 || wave > 21) {
            clearSavedProgress();
            return;
        }
        ProgressSave.Checkpoint checkpoint = new ProgressSave.Checkpoint(wave, player.getScore(), player.getLives(),
                player.getPowerLevel(), player.getPower(), player.getSpeed(), gameMode,
                player.getAmmo(), player.getArmor());
        if (ProgressSave.save(checkpoint)) savedProgress = checkpoint;
    }

    /** Удаляет сохранение после поражения, победы или выбора нового забега. */
    public static void clearSavedProgress() {
        ProgressSave.clear();
        savedProgress = null;
    }

    public static ProgressSave.Checkpoint getSavedProgress() {
        return savedProgress;
    }

    public static GameMode getSelectedMode() {
        return selectedMode;
    }

    public static GameMode getGameMode() {
        return gameMode;
    }

    public static boolean isHardcoreRun() {
        return gameMode == GameMode.HARDCORE;
    }

    public static void toggleSelectedMode() {
        selectedMode = selectedMode.next();
    }

    /** Enter в главном меню продолжает сохранение или запускает первую волну. */
    public static void startFromMenu() {
        if (!continueSavedRun()) restartRun();
    }

    /** Отладочный переход сохраняет корабль и начинает выбранную волну с чистого поля. */
    static void stepDebugWave(int direction) {
        if (states != STATES.PLAY || activeSimulation == null) return;
        int target = Math.max(1, activeSimulation.getWaveNumber()) + direction;
        if (target < 1 || target > 21) return;
        clearRunObjects();
        activeSimulation.beginWave(target);
    }

    private static void clearRunObjects() {
        bullets.clear();
        explosions.clear();
        pickupEffects.clear();
        texts.clear();
        powerUps.clear();
        enemies.clear();
    }

    private static void clearRunInput() {
        enter = false;
        res = false;
        bksp = false;
        leftMouse = false;
        if (player != null) {
            player.setLeft(false);
            player.setRight(false);
            player.setUp(false);
            player.setDown(false);
            player.setFiring(false);
            player.setShifting(false);
        }
        i = false;
        l = false;
        y = false;
    }

    /** Возвращает время с момента получения урона, пока корабль ещё находится в защите. */
    private long getDamageEffectElapsedNanos() {
        if (player == null || !player.isRecovering()) return -1L;
        return Math.max(0L, System.nanoTime() - player.getRecoveryStartedAtNanos());
    }

    /** Трясёт только игровое поле, оставляя внешний космический фон и HUD неподвижными. */
    private void beginDamageScreenEffect(long elapsedNanos) {
        this.g.setTransform(this.fieldTransform);

        double progress = elapsedNanos / (double) DAMAGE_SCREEN_EFFECT_DURATION_NANOS;
        double fade = Math.max(0.0, 1.0 - progress);
        double phase = elapsedNanos * DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED;
        int shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SCREEN_SHAKE_AMPLITUDE * fade);
        int shakeY = (int) Math.round(Math.cos(phase * 1.25) * DAMAGE_SCREEN_SHAKE_AMPLITUDE * fade);
        this.g.translate(shakeX, shakeY);
    }

    /** Возвращает преобразование кадра и накладывает короткую белую вспышку с затуханием. */
    private void finishDamageScreenEffect(long elapsedNanos) {
        this.g.setTransform(IDENTITY_TRANSFORM);
        double progress = Math.min(1.0, elapsedNanos / (double) DAMAGE_SCREEN_EFFECT_DURATION_NANOS);
        int alpha = (int) Math.round(DAMAGE_SCREEN_FLASH_MAX_ALPHA * (1.0 - progress));
        if (alpha > 0) {
            this.g.setColor(ColorPalette.withAlpha(Color.WHITE, alpha));
            this.g.fillRect(0, HUD_TOP_HEIGHT * RENDER_SCALE,
                    WIDTH * RENDER_SCALE, HEIGHT * RENDER_SCALE);
        }
        this.g.setTransform(this.baseTransform);
    }

    /** Освобождает буфер Java2D и закрывает все аудиоклипы при завершении приложения. */
    public void dispose() {
        if (this.g != null) {
            this.g.dispose();
            this.g = null;
        }
        if (a_fire != null) a_fire.dispose();
        if (a_dead != null) a_dead.dispose();
        if (a_hit != null) a_hit.dispose();
        if (a_pickup != null) a_pickup.dispose();
        if (a_powerup != null) a_powerup.dispose();
        if (a_msc != null) a_msc.dispose();
        if (activeSimulation == this.simulation) activeSimulation = null;
    }

    /** Методы ниже сохраняют старый интерфейс для экранов и обработчиков ввода. */
    public static int getWaveNumber() {
        return activeSimulation == null ? 0 : activeSimulation.getWaveNumber();
    }

    public static int setWaveNumber() {
        return activeSimulation == null ? 0 : activeSimulation.setWaveNumber();
    }

    public static long setWaveStartTimer() {
        return activeSimulation == null ? 0L : activeSimulation.setWaveStartTimer();
    }

    public static long setWaveStartTimerDiff() {
        return activeSimulation == null ? 0L : activeSimulation.setWaveStartTimerDiff();
    }

    public static boolean setWaveStart() {
        return activeSimulation == null || activeSimulation.setWaveStart();
    }

    public static long setShiftTimer(long b) {
        return activeSimulation == null ? b : activeSimulation.setShiftTimer(b);
    }

    static {
        enter = false;
        res = false;
        bksp = false;
        leftMouse = false;
        i = false;
        y = false;
        l = false;
        states = STATES.MENUDEF;
    }

    /** Экраны, между которыми переключается игровой цикл. */
    public static enum STATES {
        /** Стартовый экран. */
        MENUDEF,
        /** Активная игровая сессия. */
        PLAY,
        /** Пауза. */
        MENU,
        /** Игрок потерял все жизни. */
        GAMEOVER,
        /** Пройдены все волны. */
        GAMEEND,
        /** Скрытый поздравительный экран. */
        XXX;

    }
}
