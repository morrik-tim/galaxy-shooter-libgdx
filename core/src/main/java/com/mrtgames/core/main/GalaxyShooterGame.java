package com.mrtgames.core.main;


import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.Input.Keys;
import com.mrtgames.core.entities.Enemy;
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
    private record Star(float x, float y, float radius, float phase, float frequency, float opacity, int color) {}
    private final Star[] backdropStars = new Star[BACKDROP_STAR_COUNT];
    private Pixmap framePixmap;
    private Texture frameTexture;
    private TextureRegion menuFrameRegion;
    private int[] bgrPixels;
    private ByteBuffer framePixels;
    private IntBuffer rgbaPixels;
    private int bufferWidth;
    private int bufferHeight;
    private final Vector3 pointerPosition = new Vector3();

    /** Создаёт графические ресурсы, подключает ввод и инициализирует игровой цикл. */
    @Override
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
        GameSettings.load();
    }

    // Снижаем внутреннее разрешение только после устойчивого превышения бюджета кадра.
    // Конечный размер поля, координаты мыши и частота симуляции остаются прежними.
    private float playQuality = 1f;
    private long sampleTime;
    private int sampleCount;

    private void measurePlayFrame(long nanos) {
        sampleTime += nanos;
        if (++sampleCount < 60) return;
        long average = sampleTime / sampleCount;
        if (average > 12_500_000L) playQuality = Math.max(.5f, playQuality - .125f);
        else if (average < 6_000_000L) playQuality = Math.min(1f, playQuality + .125f);
        sampleCount = 0;
        sampleTime = 0;
    }

    private void resizeFrame(int width, int height) {
        int visibleHeight = GamePanel.states == GamePanel.STATES.PLAY ? GamePanel.FRAME_HEIGHT : GamePanel.HEIGHT;
        // Чёткое меню на больших экранах; ограничиваем стоимость передачи кадра на GPU.
        float scale = Math.max(1f, Math.min(3f, Math.min(width / (float) GamePanel.WIDTH,
                height / (float) visibleHeight)));
        if (GamePanel.states == GamePanel.STATES.PLAY) scale = Math.max(1f, scale * playQuality);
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

    /** Получает кадр Java2D, выводит текстуру через SpriteBatch. */
    @Override
    public void render() {
        long frameStart = System.nanoTime();
        resizeFrame(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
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
        if (playing) measurePlayFrame(System.nanoTime() - frameStart);
    }

    /** Сохраняет логические размеры игрового поля при изменении размера окна. */
    @Override
    public void resize(int width, int height) {
        if (viewport != null && width > 0 && height > 0) {
            resizeFrame(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
            viewport.update(width, height, true);
            menuViewport.update(width, height, true);
            updateBackdropCamera(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        }
    }

    /** Освобождает графические и аудиоресурсы при закрытии окна. */
    @Override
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
        for (int i = 0; i < backdropStars.length; i++) {
            backdropStars[i] = new Star(random.nextFloat(), random.nextFloat(), 0.45f + random.nextFloat(),
                    random.nextFloat() * (float) (Math.PI * 2.0), 0.35f + random.nextFloat() * 0.9f,
                    0.22f + random.nextFloat() * 0.5f, random.nextInt(STAR_COLORS.length));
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
        for (Star star : backdropStars) {
            float[] color = STAR_COLORS[star.color()];
            float twinkle = 0.48f + 0.52f * (float) Math.sin(time * star.frequency() + star.phase());
            float alpha = star.opacity() * twinkle;
            float x = star.x() * width;
            float y = star.y() * height;
            float radius = star.radius();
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
    private boolean leftWasDown, missileHeld, boostHeld;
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
            boolean mouse = overField && (!leftDown || firingWithMouse);
            GamePanel.player.setFiring(playing && Controls.FIRE.held(mouse));
            GamePanel.player.setUp(playing && Controls.UP.held(mouse));
            GamePanel.player.setDown(playing && Controls.DOWN.held(mouse));
            GamePanel.player.setLeft(playing && Controls.LEFT.held(mouse));
            GamePanel.player.setRight(playing && Controls.RIGHT.held(mouse));
            boolean boost = playing && Controls.BOOST.held(mouse);
            if (boost != boostHeld) {
                GamePanel.player.setShifting(boost);
                GamePanel.setShiftTimer(boost ? System.nanoTime() : 0L);
            }
            boostHeld = boost;
            boolean launch = playing && Controls.MISSILE.held(mouse);
            if (launch && !missileHeld) GamePanel.player.launchMissile();
            missileHeld = launch;
        }
        // Нажатие, начавшее очередь, не активирует паузу при перемещении мыши через HUD.
        // В меню учитываем только новый клик, чтобы удержание не переходило между экранами.
        boolean clickOnly = GamePanel.states == GamePanel.STATES.MENU
                || GamePanel.states == GamePanel.STATES.REPORT
                || GamePanel.states == GamePanel.STATES.EVOLUTION
                || GamePanel.states == GamePanel.STATES.GAMEOVER
                || GamePanel.states == GamePanel.STATES.MENUDEF;
        GamePanel.leftMouse = leftDown && !firingWithMouse && (!clickOnly || !leftWasDown);
        leftWasDown = leftDown;
    }

    /** Адаптирует клавиатуру и мышь LibGDX к действиям восстановленной игры. */
    private static final class LegacyInput extends InputAdapter {
        /** Начинает движение/стрельбу при удержании клавиш и обрабатывает команды меню. */
        @Override
        public boolean keyDown(int keycode) {
            if (Controls.open) { Controls.capture(keycode); return true; }
            if (GameSettings.open) return true;
            if (GamePanel.player == null) return false;
            if (GamePanel.states == GamePanel.STATES.EVOLUTION) return true;
            switch (keycode) {
                case Keys.ESCAPE -> {
                    if (GamePanel.states == GamePanel.STATES.PLAY) GamePanel.states = GamePanel.STATES.MENU;
                    else if (GamePanel.states == GamePanel.STATES.REPORT) GamePanel.shipReport.close();
                    else if (GamePanel.states == GamePanel.STATES.MENU) GamePanel.states = GamePanel.STATES.PLAY;
                }
                case Keys.ENTER -> {
                    if (GamePanel.states != GamePanel.STATES.GAMEOVER) {
                        GamePanel.enter = true;
                    }
                }
                case Keys.NUM_0 -> {
                    if (labDebugAllowed()) GamePanel.enemies.clear();
                }
                default -> { return false; }
            }
            return true;
        }

        /** Останавливает удерживаемые действия и выполняет разовые команды по отпусканию клавиши. */
        @Override
        public boolean keyUp(int keycode) {
            if (Controls.open) return true;
            if (GameSettings.open) {
                if (keycode == Keys.ESCAPE && !GameSettings.ignoreEscapeRelease) GameSettings.open = false;
                GameSettings.ignoreEscapeRelease = false;
                return true;
            }
            if (GamePanel.player == null) return false;
            if (GamePanel.states == GamePanel.STATES.EVOLUTION) {
                switch (keycode) {
                    case Keys.NUM_1, Keys.NUM_2, Keys.NUM_3 -> GamePanel.evolutionMenu.select(keycode - Keys.NUM_1);
                    case Keys.UP, Keys.W -> GamePanel.evolutionMenu.move(-1);
                    case Keys.DOWN, Keys.S -> GamePanel.evolutionMenu.move(1);
                    case Keys.ENTER -> GamePanel.confirmEvolution();
                    default -> { }
                }
                return true;
            }
            switch (keycode) {
                case Keys.ENTER -> {
                    GamePanel.enter = false;
                    if (GamePanel.states == GamePanel.STATES.MENUDEF) {
                        GamePanel.startFromMenu();
                    } else if (GamePanel.states == GamePanel.STATES.REPORT) {
                        GamePanel.shipReport.close();
                    } else if (GamePanel.states != GamePanel.STATES.GAMEOVER) {
                        GamePanel.states = GamePanel.STATES.PLAY;
                    }
                }
                case Keys.R -> {
                    if (GamePanel.states != GamePanel.STATES.MENUDEF) GamePanel.restartRun();
                }
                case Keys.F -> {
                    if (GamePanel.states == GamePanel.STATES.PLAY) GamePanel.player.progress().toggleFire();
                }
                case Keys.F8, Keys.NUMPAD_ADD, Keys.NUMPAD_SUBTRACT, Keys.NUM_1, Keys.NUM_2,
                        Keys.NUM_3, Keys.NUM_4, Keys.NUM_5, Keys.NUM_6 -> {
                    if (labDebugAllowed()) debugCommand(keycode);
                }
                case Keys.BACKSPACE -> Gdx.app.exit();
                default -> { return false; }
            }
            return true;
        }

        private static boolean labDebugAllowed() {
            return Boolean.getBoolean("galaxy.experimental") && GamePanel.states == GamePanel.STATES.PLAY;
        }

        private static void debugCommand(int keycode) {
            switch (keycode) {
                case Keys.F8 -> {
                    // Быстрая проверка эволюции доступна только в экспериментальной сборке.
                    var ship = GamePanel.player.progress();
                    ship.earn(ship.xpToEvolution(), GamePanel.activeSeed());
                }
                case Keys.NUMPAD_ADD -> GamePanel.stepDebugWave(1);
                case Keys.NUMPAD_SUBTRACT -> GamePanel.stepDebugWave(-1);
                case Keys.NUM_1 -> GamePanel.player.increasePower(1);
                case Keys.NUM_2 -> GamePanel.player.gainLife();
                case Keys.NUM_3 -> GamePanel.player.gainScore();
                case Keys.NUM_4 -> GamePanel.enemies.forEach(Enemy::setDoubDamage);
                case Keys.NUM_5 -> GamePanel.player.gainSpeed();
                case Keys.NUM_6 -> GamePanel.enemies.forEach(Enemy::setTripleDamage);
            }
        }

        @Override
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            if (Controls.open) Controls.capture(-1-button);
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
