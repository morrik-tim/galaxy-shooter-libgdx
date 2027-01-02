package com.mrtgames.core.coop;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.audio.Audio;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.menu.EvolutionMenu;
import com.mrtgames.core.screens.menu.GameOver;
import com.mrtgames.core.screens.menu.MainMenu;
import com.mrtgames.core.screens.menu.Menu;
import com.mrtgames.core.screens.menu.RestartPrompt;
import com.mrtgames.core.screens.report.ShipReport;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import com.mrtgames.core.ui.UiCanvas;
import java.util.ArrayList;

/** Координирует кадры, хранит общее состояние игры и передаёт обновления симуляции и рендереру. */
public class GamePanel
{
    /** Меню имеет фиксированную ширину, арена занимает доступную ширину окна. */
    public final static int WIDTH = 400;
    public final static int HEIGHT = 600;
    private static int fieldWidth = WIDTH;
    private static boolean wideHud;
    private static double shipScale = 1, bossScale = 1, shotScale = 1;

    public static double shipScale() { return shipScale; }
    public static double bossScale() { return bossScale; }
    public static double shotScale() { return shotScale; }

    public static int fieldWidth() { return fieldWidth; }
    public static boolean wideHud() { return wideHud; }
    public static int hudTop() { return wideHud ? 56 : 72; }
    public static int hudBottom() { return wideHud ? 60 : 96; }
    public static int frameHeight() { return HEIGHT + hudTop() + hudBottom(); }

    /** Сохраняем масштаб по вертикали и перераспределяем объекты по ширине арены. */
    static void resizeArena(int width, int height) {
        double aspect = (double) width / height;
        wideHud = aspect >= 1.3;
        int next = Math.max(WIDTH, (int) Math.round(frameHeight() * aspect));
        resizeField(next);
    }

    static void resizeField(int next) {
        if (next == fieldWidth) return;
        double ratio = (double) next / fieldWidth;
        fieldWidth = next;
        // Привязываем масштаб к ширине арены в игровых единицах, а не к плотности пикселей.
        // От портретного окна до 16:9 размер растёт плавно, на сверхшироком экране ограничен.
        double wide = Math.max(0, Math.min(1, (next - 480.0) / (716 * 16.0 / 9 - 480)));
        shipScale = 1 + .35 * wide;
        bossScale = 1 + .15 * wide;
        shotScale = 1 + .50 * wide;
        if (player == null) return;
        if (session != null) activeSimulation().fire().resize(ratio);
        player.resizeField(ratio);
        bullets.forEach(b -> b.resizeField(ratio));
        enemies.forEach(e -> e.resizeField(ratio));
        powerUps.forEach(p -> p.resizeField(ratio));
        explosions.forEach(e -> e.resizeField(ratio));
        pickupEffects.forEach(e -> e.resizeField(ratio));
        texts.forEach(t -> t.resizeField(ratio));
    }

    /** Последние координаты указателя и состояния одноразовых команд ввода. */
    public static int mouseX;
    public static int mouseY;
    public static boolean enter;
    public static boolean leftMouse;
    /** Объекты, разделяющие игровую логику и рисование. */
    private final GameSimulation simulation = new GameSimulation();
    private final GameRenderer renderer = new GameRenderer();
    private static RunSession session;
    private RunSession ownedSession;

    /** Возвращает профиль владельцу окна после закрытия кооперативной симуляции. */
    void restoreSession() {
        if (ownedSession != null) session = ownedSession;
    }
    private float updateAccumulator;
    private long titleTimer;
    private int fps;
    private int updates;
    /** Симуляция выполняется с частотой 60 шагов в секунду независимо от частоты кадров окна. */
    public static final float UPDATE_RATE = CombatClock.TICKS_PER_SECOND;
    /** Общее состояние, к которому обращаются восстановленные экраны и сущности. */
    public static Player player;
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
    public static com.mrtgames.core.screens.menu.ScoreBoard scores;
    static EvolutionMenu evolutionMenu;
    public static com.mrtgames.core.screens.menu.PartsMenu partsMenu;
    public static final ShipReport shipReport = new ShipReport();
    public static Audio a_msc;

    private final GameFrame frame = new GameFrame();

    public void resizeFrame(int width, int height) { frame.resize(width, height); }

    void setShipAtlas(ShipAtlas ships) { renderer.setShipAtlas(ships); }

    void drawFrame() { frame.drawHeadless(renderer,simulation); }
    void prepareFrame() { frame.prepare(renderer,simulation); }
    void drawInterface(UiCanvas ui) { frame.draw(renderer,simulation,ui); }

    int shakeX() { return frame.shakeX(); }
    int shakeY() { return frame.shakeY(); }
    float damageFlash() { return frame.damageFlash(); }

    /** Создаёт игрока, списки объектов, экраны и заранее загружает звуки. */
    public void initialize() {
        initializeRun(new ProgressSave());
        simulation.enableCareer();
        com.mrtgames.core.screens.settings.VersionMenu.onSwitch(this::switchChannel);
        initializeAudio();
    }

    /** Меняем профиль только в главном меню, после записи отложенного рекорда. */
    private void switchChannel() {
        if (states != STATES.MENUDEF) throw new IllegalStateException();
        flushProfile();
        if (session.profile.pendingWrite()) throw new IllegalStateException();
        boolean lab = Boolean.getBoolean("galaxy.experimental");
        System.setProperty("galaxy.experimental", Boolean.toString(!lab));
        try {
            var next = new ProgressSave();
            java.nio.file.Files.writeString(GameDataDirectory.resolve("channel.txt"), lab ? "stable" : "experimental");
            initializeRun(next);
        } catch (java.io.IOException | RuntimeException e) {
            System.setProperty("galaxy.experimental", Boolean.toString(lab));
            throw new IllegalStateException(e);
        }
    }

    GameSimulation initializeRun(ProgressSave savedProfile) {
        player = new Player();
        bullets = new ArrayList<>();
        enemies = new ArrayList<>();
        powerUps = new ArrayList<>();
        explosions = new ArrayList<>();
        pickupEffects = new ArrayList<>();
        texts = new ArrayList<>();
        mainMenu = new MainMenu();
        menu = new Menu();
        gameOver = new GameOver();
        scores = new com.mrtgames.core.screens.menu.ScoreBoard(savedProfile.scores());
        enter = false;
        leftMouse = false;
        this.simulation.reset();
        session = new RunSession(savedProfile, this.simulation);
        ownedSession = session;
        this.updateAccumulator = 0f;
        this.titleTimer = 0L;
        this.fps = 0;
        this.updates = 0;
        return this.simulation;
    }

    private void initializeAudio() {
        Sfx.load();
        a_msc = new Audio("/com/mrtGames/res/snd/msc.wav", 0.55);
        a_msc.prepare();
    }


    /** Ограничивает скачки времени, обновляет игру с частотой 60 шагов в секунду и обрабатывает меню. */
    void advanceFrame(float deltaSeconds) {
        if (states == STATES.CONFIRM_RESTART && leftMouse) {
            if (RestartPrompt.overCancel()) cancelRestart();
            else if (RestartPrompt.overConfirm()) restartRun();
        }

        float clampedDelta = Math.min(deltaSeconds, 0.25f);
        this.updateAccumulator += clampedDelta;
        while (this.updateAccumulator >= 1f / UPDATE_RATE) {
            if (states == STATES.PLAY) {
                if (!player.progress().ready() && !player.progress().awaitingPart()) this.simulation.update();
                if (states == STATES.PLAY && player.progress().ready()) {
                    clearRunInput();
                    evolutionMenu = new EvolutionMenu(simulation.runSeed());
                    states = STATES.EVOLUTION;
                } else if (states == STATES.PLAY && player.progress().awaitingPart()) {
                    clearRunInput();
                    partsMenu = new com.mrtgames.core.screens.menu.PartsMenu(simulation.runSeed(), player.progress());
                    states = STATES.PARTS;
                }
                ++this.updates;
            }
            this.updateAccumulator -= 1f / UPDATE_RATE;
        }

        updateScreen();
        Sfx.frame(clampedDelta);
        session.profile.processPending(states == STATES.PLAY);
        this.titleTimer += (long) (clampedDelta * 1_000_000_000L);
        ++this.fps;
        if (this.titleTimer >= 1_000_000_000L) {
            int pilot = Integer.getInteger("galaxy.testPilot", 0);
            String prefix = (pilot == 1 || pilot == 2) ? "Galaxy Shooter Lab / P" + pilot + " / " : "Galaxy Shooter ";
            if (Gdx.graphics != null) Gdx.graphics.setTitle(prefix + GameVersion.displayVersion() + "|FPS: " + this.fps
                    + "|UPD: " + this.updates + "|UPDL: 0|");
            this.titleTimer %= 1_000_000_000L;
            this.fps = 0;
            this.updates = 0;
        }
    }

    /** Один ввод обрабатывает только текущий экран, даже при переходе в другое меню. */
    private void updateScreen() {
        switch (states) {
            case PLAY -> renderer.updatePauseButton(mouseX, mouseY, leftMouse);
            case MENUDEF -> mainMenu.update();
            case MENU -> menu.update();
            case GAMEOVER -> gameOver.update();
            case REPORT -> shipReport.update();
            case PARTS -> { if (leftMouse && partsMenu.update()) confirmPart(); }
            case EVOLUTION -> {
                if (leftMouse && evolutionMenu.update()) confirmEvolution();
            }
            case CONFIRM_RESTART -> { /* Обрабатывается до шага симуляции. */ }
        }
        if (a_msc == null || states == STATES.EVOLUTION || states == STATES.PARTS) return;
        if (states == STATES.PLAY) {
            if (a_msc.isPlaying()) a_msc.stop();
        } else if (!a_msc.isPlaying()) {
            a_msc.loop();
        }
    }

    void flushProfile() {
        if (ownedSession != null) ownedSession.profile.flushPendingWrite();
    }

    static long activeSeed() { return session.simulation.runSeed(); }

    public static void confirmPart() {
        if (states != STATES.PARTS) return;
        player.progress().choosePart(partsMenu.choice());
        partsMenu = null;
        clearRunInput();
        states = STATES.PLAY;
    }

    public static void confirmEvolution() {
        if (states != STATES.EVOLUTION) return;
        player.evolve(evolutionMenu.choice(), session.simulation.runSeed());
        evolutionMenu = null;
        clearRunInput();
        states = STATES.PLAY;
    }

    /** Экран, на который нужно вернуться при отмене перезапуска. */
    private static STATES restartOrigin;

    public static boolean profileReady() { return session != null && session.profile.ready(); }
    public static String profileMessage() { return session.profile.statusMessage(); }

    public static void requestRestart() {
        if (!profileReady()) return;
        if (states == STATES.MENUDEF && getSavedProgress() == null) {
            restartRun();
            return;
        }
        if (states != STATES.MENU && states != STATES.MENUDEF) return;
        restartOrigin = states;
        clearRunInput();
        states = STATES.CONFIRM_RESTART;
    }

    public static void cancelRestart() {
        if (states != STATES.CONFIRM_RESTART) return;
        clearRunInput();
        states = restartOrigin;
    }

    public static void restartRun() {
        if (session == null || !session.profile.ready()) return;
        var oldCheckpoint=session.profile.checkpoint();
        if(oldCheckpoint!=null) activeSimulation().abandonCareer(oldCheckpoint.runSeed());
        clearRunObjects();
        session.restart(player);
        clearRunInput();
        states = STATES.PLAY;
    }

    public static boolean continueSavedRun() {
        if (session == null || session.profile.checkpoint() == null) return false;
        clearRunObjects();
        session.resume(player);
        clearRunInput();
        states = STATES.PLAY;
        return true;
    }

    public static void saveProgress() {
        if (session != null) session.save(player);
    }

    public static void clearSavedProgress() { session.profile.clear(player.getScore()); }
    public static ProgressSave.Checkpoint getSavedProgress() { return session.profile.checkpoint(); }
    public static String getBestScore() { return scores.bestScore(getGameMode()); }
    public static void updateBestScore() { session.profile.updateBestScore(player.getScore()); }

    public static GameMode getSelectedMode() { return session.selectedMode(); }
    public static GameMode getGameMode() { return session == null ? GameMode.NORMAL : session.mode(); }
    public static boolean isHardcoreRun() { return getGameMode() == GameMode.HARDCORE; }
    public static void toggleSelectedMode() { session.nextMode(); }

    /** Enter в главном меню продолжает сохранение или запускает первую волну. */
    public static void startFromMenu() {
        if (getSavedProgress() == null) requestRestart();
        else continueSavedRun();
    }

    /** Отладочный переход сохраняет корабль и начинает выбранную волну с чистого поля. */
    static void stepDebugWave(int direction) {
        if (states != STATES.PLAY || session == null) return;
        int target = Math.max(1, session.simulation.getWaveNumber()) + direction;
        if (target < 1) return;
        clearRunObjects();
        session.simulation.beginWave(target);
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
        leftMouse = false;
        if (player != null) {
            player.setLeft(false);
            player.setRight(false);
            player.setUp(false);
            player.setDown(false);
            player.setFiring(false);
        }
    }

    /** Освобождает буфер Java2D и закрывает все аудиоклипы при завершении приложения. */
    public void dispose() {
        flushProfile();
        frame.dispose();
        Sfx.dispose();
        if (a_msc != null) a_msc.dispose();
        if (session != null && session.simulation == this.simulation) session = null;
    }

    /** Методы ниже сохраняют старый интерфейс для экранов и обработчиков ввода. */
    public static RivalFleet rivalFleet() { return session == null ? RivalFleet.EMPTY : session.simulation.fleet(); }

    static GameSimulation activeSimulation() { return session.simulation; }

    public static int getWaveNumber() {
        return session == null ? 0 : session.simulation.getWaveNumber();
    }

    static void setBoostHeld(boolean held) {
        if (session != null) session.simulation.setBoostHeld(held);
    }

    static {
        enter = false;
        leftMouse = false;
        states = STATES.MENUDEF;
    }

    /** Экраны, между которыми переключается игровой цикл. */
    public enum STATES {
        /** Стартовый экран. */
        MENUDEF,
        CONFIRM_RESTART,
        /** Активная игровая сессия. */
        PLAY,
        PARTS, EVOLUTION,
        REPORT,
        /** Пауза. */
        MENU,
        /** Игрок потерял все жизни. */
        GAMEOVER
    }
}
