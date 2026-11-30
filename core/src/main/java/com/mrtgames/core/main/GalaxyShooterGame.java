package com.mrtgames.core.main;


import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;

/** Окно LibGDX: запускает старый игровой цикл и показывает его кадры как текстуру. */
public final class GalaxyShooterGame extends ApplicationAdapter {
    private final GamePanel legacyEngine = new GamePanel();
    private OrthographicCamera camera;
    private SpriteBatch batch;
    private Pixmap framePixmap;
    private Texture frameTexture;
    private int[] argbPixels;

    @Override
    /** Создаёт графические ресурсы, подключает ввод и инициализирует игровой цикл. */
    public void create() {
        camera = new OrthographicCamera();
        camera.setToOrtho(true, GamePanel.WIDTH, GamePanel.HEIGHT);
        batch = new SpriteBatch();
        framePixmap = new Pixmap(GamePanel.WIDTH, GamePanel.HEIGHT, Pixmap.Format.RGBA8888);
        frameTexture = new Texture(framePixmap);
        frameTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        argbPixels = new int[GamePanel.WIDTH * GamePanel.HEIGHT];
        Gdx.input.setInputProcessor(new LegacyInput());
        legacyEngine.initialize();
    }

    @Override
    /** Получает кадр Java2D, преобразует ARGB в RGBA и выводит текстуру через SpriteBatch. */
    public void render() {
        updatePointer();
        ScreenUtils.clear(0f, 0f, 0f, 1f);
        legacyEngine.renderFrame(Gdx.graphics.getDeltaTime());
        BufferedImage frame = legacyEngine.getFrameImage();
        if (frame == null) return;

        frame.getRGB(0, 0, GamePanel.WIDTH, GamePanel.HEIGHT, argbPixels, 0, GamePanel.WIDTH);
        ByteBuffer rgba = framePixmap.getPixels();
        int offset = 0;
        // LibGDX ожидает байты каналов RGBA, поэтому распаковываем каждый пиксель BufferedImage.
        for (int pixel : argbPixels) {
            rgba.put(offset++, (byte) (pixel >>> 16));
            rgba.put(offset++, (byte) (pixel >>> 8));
            rgba.put(offset++, (byte) pixel);
            rgba.put(offset++, (byte) (pixel >>> 24));
        }
        rgba.position(0);
        rgba.limit(GamePanel.WIDTH * GamePanel.HEIGHT * 4);
        frameTexture.draw(framePixmap, 0, 0);

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        batch.draw(frameTexture, 0, 0, GamePanel.WIDTH, GamePanel.HEIGHT, 0, 0, 1, 1);
        batch.end();
    }

    @Override
    /** Сохраняет логические размеры игрового поля при изменении размера окна. */
    public void resize(int width, int height) {
        camera.setToOrtho(true, GamePanel.WIDTH, GamePanel.HEIGHT);
    }

    @Override
    /** Освобождает графические и аудиоресурсы при закрытии окна. */
    public void dispose() {
        legacyEngine.dispose();
        if (frameTexture != null) frameTexture.dispose();
        if (framePixmap != null) framePixmap.dispose();
        if (batch != null) batch.dispose();
    }

    /** Переводит координаты указателя из размера окна в логические координаты игры. */
    private static void updatePointer() {
        float scaleX = (float) GamePanel.WIDTH / Math.max(1, Gdx.graphics.getWidth());
        float scaleY = (float) GamePanel.HEIGHT / Math.max(1, Gdx.graphics.getHeight());
        GamePanel.mouseX = Math.round(Gdx.input.getX() * scaleX);
        GamePanel.mouseY = Math.round(Gdx.input.getY() * scaleY);
        GamePanel.leftMouse = Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.LEFT);
    }

    /** Адаптирует клавиатуру и мышь LibGDX к действиям восстановленной игры. */
    private static final class LegacyInput extends InputAdapter {
        @Override
        /** Начинает движение/стрельбу при удержании клавиш и обрабатывает команды меню. */
        public boolean keyDown(int keycode) {
            if (GamePanel.player == null) return false;
            switch (keycode) {
                case com.badlogic.gdx.Input.Keys.A:
                case com.badlogic.gdx.Input.Keys.LEFT:
                    GamePanel.player.setLeft(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.D:
                case com.badlogic.gdx.Input.Keys.RIGHT:
                    GamePanel.player.setRight(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.W:
                case com.badlogic.gdx.Input.Keys.UP:
                    GamePanel.player.setUp(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.S:
                case com.badlogic.gdx.Input.Keys.DOWN:
                    GamePanel.player.setDown(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.SPACE:
                    if (isGameState()) GamePanel.player.setFiring(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.SHIFT_LEFT:
                case com.badlogic.gdx.Input.Keys.SHIFT_RIGHT:
                    GamePanel.setShiftTimer(System.nanoTime());
                    GamePanel.player.setShifting(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.ESCAPE:
                    if (GamePanel.states == GamePanel.STATES.PLAY) GamePanel.states = GamePanel.STATES.MENU;
                    else if (GamePanel.states == GamePanel.STATES.MENU) GamePanel.states = GamePanel.STATES.PLAY;
                    return true;
                case com.badlogic.gdx.Input.Keys.ENTER:
                    if (GamePanel.states != GamePanel.STATES.GAMEOVER && GamePanel.states != GamePanel.STATES.GAMEEND) {
                        GamePanel.enter = true;
                    }
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_0:
                    if (GamePanel.enemies != null) GamePanel.enemies.clear();
                    return true;
                case com.badlogic.gdx.Input.Keys.I:
                    GamePanel.i = true;
                    return true;
                case com.badlogic.gdx.Input.Keys.L:
                    GamePanel.l = true;
                    return true;
                case com.badlogic.gdx.Input.Keys.Y:
                    GamePanel.y = true;
                    return true;
                default:
                    return false;
            }
        }

        @Override
        /** Останавливает удерживаемые действия и выполняет разовые команды по отпусканию клавиши. */
        public boolean keyUp(int keycode) {
            if (GamePanel.player == null) return false;
            switch (keycode) {
                case com.badlogic.gdx.Input.Keys.A:
                case com.badlogic.gdx.Input.Keys.LEFT:
                    GamePanel.player.setLeft(false);
                    return true;
                case com.badlogic.gdx.Input.Keys.D:
                case com.badlogic.gdx.Input.Keys.RIGHT:
                    GamePanel.player.setRight(false);
                    return true;
                case com.badlogic.gdx.Input.Keys.W:
                case com.badlogic.gdx.Input.Keys.UP:
                    GamePanel.player.setUp(false);
                    return true;
                case com.badlogic.gdx.Input.Keys.S:
                case com.badlogic.gdx.Input.Keys.DOWN:
                    GamePanel.player.setDown(false);
                    return true;
                case com.badlogic.gdx.Input.Keys.SPACE:
                    GamePanel.player.setFiring(false);
                    GamePanel.setShiftTimer(0L);
                    return true;
                case com.badlogic.gdx.Input.Keys.SHIFT_LEFT:
                case com.badlogic.gdx.Input.Keys.SHIFT_RIGHT:
                    GamePanel.player.setShifting(false);
                    return true;
                case com.badlogic.gdx.Input.Keys.ENTER:
                    GamePanel.enter = false;
                    if (GamePanel.states != GamePanel.STATES.GAMEOVER && GamePanel.states != GamePanel.STATES.GAMEEND) {
                        GamePanel.states = GamePanel.STATES.PLAY;
                    }
                    return true;
                case com.badlogic.gdx.Input.Keys.R:
                    resetGame();
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_1:
                    GamePanel.player.increasePower(1);
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_2:
                    GamePanel.player.gainLife();
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_3:
                    GamePanel.player.gainScore();
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_4:
                    GamePanel.enemies.forEach(enemy -> enemy.setDoubDamage());
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_5:
                    GamePanel.player.gainSpeed();
                    return true;
                case com.badlogic.gdx.Input.Keys.NUM_6:
                    GamePanel.enemies.forEach(enemy -> enemy.setTripleDamage());
                    return true;
                case com.badlogic.gdx.Input.Keys.BACKSPACE:
                    Gdx.app.exit();
                    return true;
                default:
                    return false;
            }
        }

        @Override
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            GamePanel.mouseX = screenX;
            GamePanel.mouseY = screenY;
            if (button == com.badlogic.gdx.Input.Buttons.LEFT) GamePanel.leftMouse = true;
            return true;
        }

        @Override
        public boolean touchUp(int screenX, int screenY, int pointer, int button) {
            if (button == com.badlogic.gdx.Input.Buttons.LEFT) GamePanel.leftMouse = false;
            return true;
        }

        @Override
        public boolean mouseMoved(int screenX, int screenY) {
            GamePanel.mouseX = screenX;
            GamePanel.mouseY = screenY;
            return true;
        }

        /** Возвращает true для игровых экранов, где разрешена стрельба. */
        private static boolean isGameState() {
            return GamePanel.states != GamePanel.STATES.MENUDEF
                    && GamePanel.states != GamePanel.STATES.MENU
                    && GamePanel.states != GamePanel.STATES.GAMEEND
                    && GamePanel.states != GamePanel.STATES.GAMEOVER;
        }

        /** Очищает сущности и возвращает игрока и волны к начальному состоянию. */
        private static void resetGame() {
            if (GamePanel.states == GamePanel.STATES.MENUDEF || GamePanel.bullets == null) return;
            GamePanel.bullets.clear();
            GamePanel.explosions.clear();
            GamePanel.texts.clear();
            GamePanel.powerUps.clear();
            GamePanel.enemies.clear();
            GamePanel.player.setPowerLevel();
            GamePanel.player.setPower();
            GamePanel.player.setRequiredPower();
            GamePanel.player.setSpeed();
            GamePanel.setWaveStartTimer();
            GamePanel.setWaveStartTimerDiff();
            GamePanel.setWaveStart();
            GamePanel.setWaveNumber();
            GamePanel.player.setScore();
            GamePanel.player.setX();
            GamePanel.player.setY();
            GamePanel.player.setLives();
            GamePanel.enter = false;
            GamePanel.res = false;
            GamePanel.bksp = false;
            GamePanel.states = GamePanel.STATES.PLAY;
        }
    }
}
