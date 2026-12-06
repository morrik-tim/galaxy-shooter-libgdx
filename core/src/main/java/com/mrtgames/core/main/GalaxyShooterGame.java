package com.mrtgames.core.main;


import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Random;

/** Окно LibGDX: запускает старый игровой цикл и показывает его кадры как текстуру. */
public final class GalaxyShooterGame extends ApplicationAdapter {
    private static final int BACKDROP_TEXTURE_SIZE = 512;
    private static final int BACKDROP_STAR_COUNT = 150;
    private static final float[][] STAR_COLORS = {
            {0.72f, 0.84f, 1.0f},
            {0.34f, 0.76f, 1.0f},
            {1.0f, 0.78f, 0.52f}
    };
    private final GamePanel legacyEngine = new GamePanel();
    private FitViewport viewport;
    private FitViewport menuViewport;
    private OrthographicCamera backdropCamera;
    private SpriteBatch batch;
    private ShapeRenderer backdropStarRenderer;
    private Texture backdropTexture;
    private float[][] backdropStars;
    private Pixmap framePixmap;
    private Texture frameTexture;
    private TextureRegion menuFrameRegion;
    private int[] bgrPixels;
    private ByteBuffer framePixels;
    private IntBuffer rgbaPixels;
    private int bufferWidth;
    private int bufferHeight;
    private final Vector3 pointerPosition = new Vector3();

    @Override
    /** Создаёт графические ресурсы, подключает ввод и инициализирует игровой цикл. */
    public void create() {
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(true, GamePanel.WIDTH, GamePanel.FRAME_HEIGHT);
        viewport = new FitViewport(GamePanel.WIDTH, GamePanel.FRAME_HEIGHT, camera);
        viewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        OrthographicCamera menuCamera = new OrthographicCamera();
        menuCamera.setToOrtho(true, GamePanel.WIDTH, GamePanel.HEIGHT);
        menuViewport = new FitViewport(GamePanel.WIDTH, GamePanel.HEIGHT, menuCamera);
        menuViewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        batch = new SpriteBatch();
        batch.disableBlending();
        backdropCamera = new OrthographicCamera();
        updateBackdropCamera(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        backdropTexture = createBackdropTexture();
        backdropTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        backdropStarRenderer = new ShapeRenderer();
        initializeBackdropStars();
        Gdx.input.setInputProcessor(new LegacyInput());
        legacyEngine.initialize();
    }

    private void resizeFrame(int width, int height) {
        // Чёткое меню на больших экранах; ограничиваем стоимость передачи кадра на GPU.
        float scale = Math.max(1f, Math.min(3f, Math.min(width / (float) GamePanel.WIDTH,
                height / (float) GamePanel.HEIGHT)));
        int newWidth = Math.round(GamePanel.WIDTH * scale);
        int newHeight = Math.round(GamePanel.FRAME_HEIGHT * scale);
        if (newWidth == bufferWidth && newHeight == bufferHeight) return;
        if (framePixmap != null) framePixmap.dispose();
        if (frameTexture != null) frameTexture.dispose();
        bufferWidth = newWidth;
        bufferHeight = newHeight;
        legacyEngine.resizeFrame(bufferWidth, bufferHeight);
        framePixmap = new Pixmap(bufferWidth, bufferHeight, Pixmap.Format.RGBA8888);
        framePixels = framePixmap.getPixels();
        rgbaPixels = framePixels.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        frameTexture = new Texture(framePixmap);
        frameTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        menuFrameRegion = new TextureRegion(frameTexture, 0, Math.round(GamePanel.HUD_TOP_HEIGHT * scale),
                bufferWidth, Math.round(GamePanel.HEIGHT * scale));
        // Java2D сохраняет кадр сверху вниз, поэтому обрезанный регион нужно перевернуть по Y.
        menuFrameRegion.flip(false, true);
        bgrPixels = ((DataBufferInt) legacyEngine.getFrameImage()
                .getRaster().getDataBuffer()).getData();
    }

    @Override
    /** Получает кадр Java2D, выводит текстуру через SpriteBatch. */
    public void render() {
        updatePointer();
        ScreenUtils.clear(0.004f, 0.006f, 0.016f, 1f);
        renderSpaceBackdrop();
        legacyEngine.renderFrame(Gdx.graphics.getDeltaTime());
        if (framePixmap == null) return;

        // TYPE_INT_BGR в little-endian уже хранит байты RGB в порядке текстуры.
        // Кадр непрозрачный, поэтому четвёртый байт не участвует в смешивании.
        rgbaPixels.clear();
        rgbaPixels.put(bgrPixels);
        framePixels.position(0);
        framePixels.limit(bufferWidth * bufferHeight * 4);
        frameTexture.draw(framePixmap, 0, 0);

        boolean playing = GamePanel.states == GamePanel.STATES.PLAY;
        FitViewport activeViewport = playing ? viewport : menuViewport;
        activeViewport.apply();
        batch.setProjectionMatrix(activeViewport.getCamera().combined);
        batch.begin();
        if (playing) {
            batch.draw(frameTexture, 0, 0, GamePanel.WIDTH, GamePanel.FRAME_HEIGHT, 0, 0, 1, 1);
        } else {
            batch.draw(menuFrameRegion, 0, 0, GamePanel.WIDTH, GamePanel.HEIGHT);
        }
        batch.end();
    }

    @Override
    /** Сохраняет логические размеры игрового поля при изменении размера окна. */
    public void resize(int width, int height) {
        if (viewport != null && width > 0 && height > 0) {
            resizeFrame(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
            viewport.update(width, height, true);
            menuViewport.update(width, height, true);
            updateBackdropCamera(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        }
    }

    @Override
    /** Освобождает графические и аудиоресурсы при закрытии окна. */
    public void dispose() {
        legacyEngine.dispose();
        if (frameTexture != null) frameTexture.dispose();
        if (framePixmap != null) framePixmap.dispose();
        if (backdropTexture != null) backdropTexture.dispose();
        if (backdropStarRenderer != null) backdropStarRenderer.dispose();
        if (batch != null) batch.dispose();
    }

    /** Создаёт тёмную туманность, которая заполняет свободные поля окна за игровым кадром. */
    private static Texture createBackdropTexture() {
        Pixmap pixmap = new Pixmap(BACKDROP_TEXTURE_SIZE, BACKDROP_TEXTURE_SIZE, Pixmap.Format.RGBA8888);
        for (int y = 0; y < BACKDROP_TEXTURE_SIZE; y++) {
            double normalizedY = y / (double) (BACKDROP_TEXTURE_SIZE - 1);
            for (int x = 0; x < BACKDROP_TEXTURE_SIZE; x++) {
                double normalizedX = x / (double) (BACKDROP_TEXTURE_SIZE - 1);
                double blueCloud = gaussian(normalizedX, normalizedY, 0.38, 0.43, 0.22, 0.28);
                double tealCloud = gaussian(normalizedX, normalizedY, 0.67, 0.63, 0.20, 0.24);
                double violetCloud = gaussian(normalizedX, normalizedY, 0.55, 0.30, 0.15, 0.18);
                int red = clampColor(3 + 14 * blueCloud + 26 * violetCloud);
                int green = clampColor(4 + 19 * blueCloud + 24 * tealCloud + 8 * violetCloud);
                int blue = clampColor(13 + 61 * blueCloud + 45 * tealCloud + 67 * violetCloud);
                pixmap.setColor(red / 255f, green / 255f, blue / 255f, 1f);
                pixmap.drawPixel(x, y);
            }
        }
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    /** Записывает неподвижные точки звёзд; меняется только их мягкое мерцание. */
    private void initializeBackdropStars() {
        Random random = new Random(0x47414C415859L);
        backdropStars = new float[BACKDROP_STAR_COUNT][7];
        for (float[] star : backdropStars) {
            star[0] = random.nextFloat();
            star[1] = random.nextFloat();
            star[2] = 0.45f + random.nextFloat() * 1.0f;
            star[3] = random.nextFloat() * (float) (Math.PI * 2.0);
            star[4] = 0.35f + random.nextFloat() * 0.9f;
            star[5] = 0.22f + random.nextFloat() * 0.5f;
            star[6] = random.nextInt(STAR_COLORS.length);
        }
    }

    /** Рисует общий космический фон под вписанным кадром, в том числе в чёрных полях окна. */
    private void renderSpaceBackdrop() {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        if (width <= 0 || height <= 0 || backdropCamera == null) return;

        Gdx.gl.glViewport(0, 0, width, height);
        float size = Math.max(width, height);
        batch.setProjectionMatrix(backdropCamera.combined);
        batch.begin();
        batch.setColor(1f, 1f, 1f, 1f);
        batch.draw(backdropTexture, (width - size) / 2f, (height - size) / 2f, size, size);
        batch.end();

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        backdropStarRenderer.setProjectionMatrix(backdropCamera.combined);
        backdropStarRenderer.begin(ShapeRenderer.ShapeType.Filled);
        float time = System.nanoTime() / 1_000_000_000f;
        for (float[] star : backdropStars) {
            int colorIndex = (int) star[6];
            float[] color = STAR_COLORS[colorIndex];
            float twinkle = 0.48f + 0.52f * (float) Math.sin(time * star[4] + star[3]);
            float alpha = star[5] * twinkle;
            float x = star[0] * width;
            float y = star[1] * height;
            float radius = star[2];
            if (radius > 1.0f) {
                backdropStarRenderer.setColor(color[0], color[1], color[2], alpha * 0.12f);
                backdropStarRenderer.circle(x, y, radius * 2.6f, 8);
            }
            backdropStarRenderer.setColor(color[0], color[1], color[2], alpha);
            backdropStarRenderer.circle(x, y, radius, 6);
        }
        backdropStarRenderer.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /** Подгоняет координаты фонового слоя к физическому размеру буфера окна. */
    private void updateBackdropCamera(int width, int height) {
        if (width > 0 && height > 0 && backdropCamera != null) {
            backdropCamera.setToOrtho(false, width, height);
        }
    }

    private static double gaussian(double x, double y, double centerX, double centerY,
            double spreadX, double spreadY) {
        double dx = (x - centerX) / spreadX;
        double dy = (y - centerY) / spreadY;
        return Math.exp(-2.0 * (dx * dx + dy * dy));
    }

    private static int clampColor(double channel) {
        return Math.max(0, Math.min(255, (int) Math.round(channel)));
    }

    private boolean crosshairActive;
    private boolean leftWasDown;
    private boolean firingWithMouse;

    /** Переводит координаты указателя из размера окна в логические координаты игры. */
    private void updatePointer() {
        pointerPosition.set(Gdx.input.getX(), Gdx.input.getY(), 0f);
        boolean playing = GamePanel.states == GamePanel.STATES.PLAY;
        boolean aiming = playing && GamePanel.usesMouseAim();
        if (aiming != crosshairActive) {
            Gdx.graphics.setSystemCursor(aiming ? com.badlogic.gdx.graphics.Cursor.SystemCursor.Crosshair
                    : com.badlogic.gdx.graphics.Cursor.SystemCursor.Arrow);
            crosshairActive = aiming;
        }
        (playing ? viewport : menuViewport).unproject(pointerPosition);
        GamePanel.mouseX = Math.round(pointerPosition.x);
        // Координаты игрового экрана учитывают верхнюю полосу HUD; меню начинается от поля.
        GamePanel.mouseY = Math.round(pointerPosition.y) - (playing ? GamePanel.HUD_TOP_HEIGHT : 0);
        boolean leftDown = Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.LEFT);
        boolean overField = GamePanel.mouseX >= 0 && GamePanel.mouseX < GamePanel.WIDTH
                && GamePanel.mouseY >= 0 && GamePanel.mouseY < GamePanel.HEIGHT;
        if (!aiming || !leftDown) firingWithMouse = false;
        else if (!leftWasDown && overField) firingWithMouse = true;
        if (GamePanel.usesMouseAim() && GamePanel.player != null) {
            GamePanel.player.setFiring(firingWithMouse);
        }
        // Нажатие, начавшее очередь, не активирует паузу при перемещении мыши через HUD.
        GamePanel.leftMouse = leftDown && !firingWithMouse;
        leftWasDown = leftDown;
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
                    if (isGameState() && !GamePanel.usesMouseAim()) GamePanel.player.setFiring(true);
                    return true;
                case com.badlogic.gdx.Input.Keys.SHIFT_LEFT:
                case com.badlogic.gdx.Input.Keys.SHIFT_RIGHT:
                    if (isGameState()) {
                        GamePanel.setShiftTimer(System.nanoTime());
                        GamePanel.player.setShifting(true);
                    }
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
                    if (!GamePanel.usesMouseAim()) GamePanel.player.setFiring(false);
                    return true;
                case com.badlogic.gdx.Input.Keys.SHIFT_LEFT:
                case com.badlogic.gdx.Input.Keys.SHIFT_RIGHT:
                    GamePanel.player.setShifting(false);
                    GamePanel.setShiftTimer(0L);
                    return true;
                case com.badlogic.gdx.Input.Keys.ENTER:
                    GamePanel.enter = false;
                    if (GamePanel.states == GamePanel.STATES.MENUDEF) {
                        GamePanel.startFromMenu();
                    } else if (GamePanel.states != GamePanel.STATES.GAMEOVER
                            && GamePanel.states != GamePanel.STATES.GAMEEND) {
                        GamePanel.states = GamePanel.STATES.PLAY;
                    }
                    return true;
                case com.badlogic.gdx.Input.Keys.R:
                    if (GamePanel.states != GamePanel.STATES.MENUDEF) GamePanel.restartRun();
                    return true;
                case com.badlogic.gdx.Input.Keys.NUMPAD_ADD:
                    GamePanel.stepDebugWave(1);
                    return true;
                case com.badlogic.gdx.Input.Keys.NUMPAD_SUBTRACT:
                    GamePanel.stepDebugWave(-1);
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
            return true;
        }

        /** Возвращает true для игровых экранов, где разрешена стрельба. */
        private static boolean isGameState() {
            return GamePanel.states == GamePanel.STATES.PLAY;
        }

    }
}
