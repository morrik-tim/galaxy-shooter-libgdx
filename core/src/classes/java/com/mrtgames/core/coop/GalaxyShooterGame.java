package com.mrtgames.core.coop;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector3;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.enemy.EnemySprites;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.rendering.StarFlight;
import com.mrtgames.core.rendering.sprites.ProjectileRenderer;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.screens.settings.GameSettings;


/** Окно LibGDX, управление вводом и вывод графических слоёв через SpriteBatch. */
public final class GalaxyShooterGame extends ApplicationAdapter {
    private static final int BACKDROP_TEXTURE_SIZE = 512;
    private final GamePanel legacyEngine = new GamePanel();
    private LaunchScreen splash;
    public boolean loading() { return splash!=null; }
    public float loadProgress() { return loading() ? splash.progress() : 1; }
    private FitViewport viewport;
    private FitViewport menuViewport;
    private OrthographicCamera backdropCamera;
    private SpriteBatch batch;
    private BugReport report;

    private void closeReport() {
        report.dispose();
        report = null;
        GamePanel.leftMouse = false;
        leftWasDown = Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.LEFT);
    }
    private StarFlight starFlight;
    private ProjectileRenderer projectiles;
    private ShipAtlas ships;
    private Texture backdropTexture;
    private Texture whitePixel;
    private UiCanvas ui;
    private float uiScale = 1;
    private final Vector3 pointerPosition = new Vector3();

    /** Создаёт графические ресурсы, подключает ввод и инициализирует игровой цикл. */
    @Override
    public void create() {
        OrthographicCamera camera = new OrthographicCamera();
        GamePanel.resizeArena(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.setToOrtho(true, GamePanel.fieldWidth(), GamePanel.frameHeight());
        viewport = new FitViewport(GamePanel.fieldWidth(), GamePanel.frameHeight(), camera);
        viewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        OrthographicCamera menuCamera = new OrthographicCamera();
        menuCamera.setToOrtho(true, GamePanel.WIDTH, GamePanel.HEIGHT);
        menuViewport = new FitViewport(GamePanel.WIDTH, GamePanel.HEIGHT, menuCamera);
        resizeMenu(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        batch = new SpriteBatch(StarFlight.STAR_COUNT);
        batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
        backdropCamera = new OrthographicCamera();
        updateBackdropCamera(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        backdropTexture = createBackdropTexture();
        backdropTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        starFlight = new StarFlight();
        ui = new UiCanvas(batch);
        ui.setFieldViewport(viewport);
        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixel.drawPixel(0, 0, 0xffffffff);
        whitePixel = new Texture(pixel);
        pixel.dispose();
        splash=new LaunchScreen();
        com.mrtgames.core.ui.Lang.select(Gdx.app.getPreferences(
                com.mrtgames.core.screens.settings.DisplaySettings.PROFILE).getString("language", "en"));
        splash.add(tr("galaxyshootergame.loading_profile"),()->{
            legacyEngine.initialize();
            GameSettings.load();
        });
        splash.add(tr("galaxyshootergame.preparing_effects"),()->projectiles=new ProjectileRenderer());
        splash.add(tr("galaxyshootergame.building_atlas"),()->{
            ships=new ShipAtlas(true);
            legacyEngine.setShipAtlas(ships);
            ships.beginFrame(GameSettings.detail());
        });
        splash.add(tr("galaxyshootergame.preparing_graphics"),this::warmShip);
        splash.add(tr("galaxyshootergame.preparing_materials"),()->ships.preload(PlayerArt.prepare(GamePanel.player,true)));
        for (var role : new ShipSpec.Role[]{ShipSpec.Role.SCOUT,ShipSpec.Role.FIGHTER}) {
            for (int i=0;i<3;i++) {
                var spec=new ShipSpec(role,1,ShipSpec.Rarity.COMMON,java.util.Set.of(),ShipSpec.Boss.NONE,0,i);
                splash.add(tr("galaxyshootergame.preparing_fleet"),()->ships.preload(EnemySprites.prepare(spec,false,arenaScale())));
                splash.add(tr("galaxyshootergame.preparing_fleet"),()->ships.preload(EnemySprites.prepare(spec,true,arenaScale())));
            }
        }
        splash.add(tr("galaxyshootergame.preparing_armor"),()->{
            // У Easy на старте на одну пару бронепластин больше.
            var easy=new com.mrtgames.core.entities.player.Player();
            easy.resetForNewRun(GameMode.EASY);
            ships.preload(PlayerArt.prepare(easy,false));
            ships.preload(PlayerArt.prepare(easy,true));
        });
    }

    private float arenaScale() {
        return Math.round(GamePanel.fieldWidth()*uiScale)/(float)GamePanel.fieldWidth();
    }

    /** Первая настоящая отрисовка заставляет драйвер подготовить программу до первого боя.
     * Результат закрывается фоном заставки в этом же кадре. */
    private void warmShip() {
        var image=PlayerArt.prepare(GamePanel.player,false);
        ships.hull(image,200,300,26,0,1,0,false);
        ships.playerLights(.7f,.5f);
        ships.shield(200,300,30,0,.8f,true);
        ships.flash(200,270,30,1);
        menuViewport.apply();
        batch.setProjectionMatrix(menuViewport.getCamera().combined);
        batch.begin();
        ships.draw(batch,0,0);
        batch.end();
        ships.beginFrame(GameSettings.detail());
    }

    /** Сетевой экран использует тот же масштаб, шрифты и фон, что и главное меню. */
    public void drawLobby(java.util.function.Consumer<UiCanvas> screen) {
        menuViewport.unproject(pointerPosition.set(Gdx.input.getX(), Gdx.input.getY(), 0f));
        GamePanel.mouseX = Math.round(pointerPosition.x);
        GamePanel.mouseY = Math.round(pointerPosition.y);
        ScreenUtils.clear(.004f, .006f, .016f, 1);
        renderSpaceBackdrop(Gdx.graphics.getDeltaTime());
        beginMenu();
        screen.accept(ui);
        batch.end();
    }

    public boolean canInvite() { return report == null; }

    public void resumeMenu() {
        legacyEngine.restoreSession();
        leftWasDown = Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.LEFT);
        GamePanel.enter = GamePanel.leftMouse = false;
    }

    public void queueShot(double x,double y,double angle,double speed,int kind) {
        projectiles.queue(x,y,angle,speed,kind);
    }

    public FitViewport resizeMatch(int width,int height,int top,int bottom) {
        viewport.setWorldSize(GamePanel.fieldWidth(),GamePanel.HEIGHT+top+bottom);
        viewport.update(width,height,true);
        updateBackdropCamera(Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        return viewport;
    }

    private void beginScene(float delta) {
        ScreenUtils.clear(.004f,.006f,.016f,1);
        renderSpaceBackdrop(delta);
        ships.beginFrame(GameSettings.detail());
    }

    private void presentScene(FitViewport active,java.util.List<com.mrtgames.core.entities.Bullet> shots,
                              int top,int bottom,int shakeX,int shakeY) {
        active.apply();
        batch.setProjectionMatrix(active.getCamera().combined);
        batch.begin();
        if (shots!=null) projectiles.draw(batch,active,shots,top,bottom,shakeX,shakeY,ships);
        batch.setColor(1,1,1,1);
        ui.begin(active.getScreenHeight()*(float)Gdx.graphics.getBackBufferHeight()
                /Gdx.graphics.getHeight()/active.getWorldHeight());
    }

    private void drawDamageFlash(float flash,int top) {
        if (flash > 0) {
            batch.setColor(flash, flash, flash, flash);
            batch.draw(whitePixel, 0, top, GamePanel.fieldWidth(), GamePanel.HEIGHT);
            batch.setColor(1, 1, 1, 1);
        }
    }

    void drawArena(float delta,int top,int bottom,GameFrame.Impact impact,java.util.function.Consumer<ShipAtlas> world,
                          java.util.function.Consumer<UiCanvas> hud) {
        beginScene(delta);
        world.accept(ships);
        presentScene(viewport,java.util.List.of(),top,bottom,impact.x,impact.y);
        hud.accept(ui);
        drawDamageFlash(impact.flash,top);
        batch.end();
    }

    private void beginMenu() {
        menuViewport.apply();
        batch.setProjectionMatrix(menuViewport.getCamera().combined);
        batch.begin();
        ui.begin(menuViewport.getScreenHeight()*(float)Gdx.graphics.getBackBufferHeight()
                /Gdx.graphics.getHeight()/GamePanel.HEIGHT);
    }

    private void resizeMenu(int width,int height) {
        com.mrtgames.core.ui.UiLayout.viewport(width,height);
        menuViewport.setWorldSize(com.mrtgames.core.ui.UiLayout.availableWidth(),GamePanel.HEIGHT);
        menuViewport.update(width,height,false);
        menuViewport.getCamera().position.set(200,300,0);
        menuViewport.getCamera().update();
    }

    private void drawLaunch(float delta) {
        splash.advance(delta);
        ScreenUtils.clear(.004f,.006f,.016f,1);
        renderSpaceBackdrop(delta);
        beginMenu();
        float blend=GamePanel.states==GamePanel.STATES.MENUDEF ? splash.transition() : 0;
        if (blend<1) {
            ui.setOpacity(1-blend);
            splash.draw(ui);
        }
        if (blend>0) {
            ui.setOpacity(blend);
            GamePanel.mainMenu.draw(ui);
        }
        ui.setOpacity(1);
        batch.setColor(1,1,1,1);
        batch.end();
        if (splash.finished()) {
            ui.finishLaunch();
            splash=null;
            leftWasDown=Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.LEFT);
            Gdx.input.setInputProcessor(new LegacyInput());
        }
    }

    @Override
    public void render() {
        if (Gdx.graphics.getWidth() <= 0 || Gdx.graphics.getHeight() <= 0) return;
        if (loading()) {
            drawLaunch(Gdx.graphics.getDeltaTime());
            return;
        }
        if (report != null) {
            updatePointer();
            if (!report.update()) {
                closeReport();
                return;
            }
            ScreenUtils.clear(.004f, .006f, .016f, 1);
            renderSpaceBackdrop(Gdx.graphics.getDeltaTime());
            beginMenu();
            report.draw(batch, ui);
            batch.end();
            return;
        }
        GameSettings.sampleFrame(Gdx.graphics.getDeltaTime(), GamePanel.states == GamePanel.STATES.PLAY);
        updatePointer();
        renderFrame(null, Gdx.graphics.getDeltaTime());
    }

    /** Только стенд измерений передаёт счётчики и может зафиксировать состав сцены. */
    static final class FrameStats {
        long simulation, overlay, uiTime, upload, bytes, textureBytes;
        int calls, resets, misses, fallbacks, commands;
    }

    void renderFrame(FrameStats stats, float delta) {
        long start = stats == null ? 0 : System.nanoTime();
        int calls = batch.totalRenderCalls;
        if (delta >= 0) legacyEngine.advanceFrame(delta);
        if (stats != null) stats.simulation = System.nanoTime() - start;
        boolean playing = GamePanel.states == GamePanel.STATES.PLAY;

        beginScene(stats == null ? delta : 1f/60);
        if (stats != null) start = System.nanoTime();
        legacyEngine.prepareFrame();
        if (stats != null) stats.overlay = System.nanoTime() - start;
        FitViewport activeViewport = playing ? viewport : menuViewport;
        presentScene(activeViewport,playing ? GamePanel.bullets : null,GamePanel.hudTop(),GamePanel.hudBottom(),
                legacyEngine.shakeX(),legacyEngine.shakeY());
        if (stats != null) start = System.nanoTime();
        legacyEngine.drawInterface(ui);
        batch.setColor(1,1,1,1);
        if (stats != null) {
            stats.bytes = ui.bytes();
            stats.upload = ui.uploadNanos();
            stats.uiTime = System.nanoTime() - start - stats.upload;
            stats.overlay += stats.uiTime;
        }
        // Вспышка смешивается на GPU только в пределах арены, без прохода по миллионам пикселей Java2D.
        drawDamageFlash(legacyEngine.damageFlash(),GamePanel.hudTop());
        batch.end();
        if (stats != null) {
            // Объём RGBA8 без служебных буферов драйвера и оконной системы.
            stats.textureBytes = 4L * (ui.texturePixels() + backdropTexture.getWidth() * backdropTexture.getHeight()
                    + 1 + ships.texturePixels() + projectiles.texturePixels() + starFlight.texturePixels());
            stats.calls = batch.totalRenderCalls - calls;
            stats.commands = ships.submitted();
            stats.resets = ships.resets();
            stats.misses = ships.insertions();
            stats.fallbacks = ships.fallbacks();
        }
    }

    /** Сохраняет логические размеры игрового поля при изменении размера окна. */
    @Override
    public void resize(int width, int height) {
        if (viewport != null && width > 0 && height > 0) {
            GamePanel.resizeArena(width, height);
            viewport.setWorldSize(GamePanel.fieldWidth(), GamePanel.frameHeight());
            viewport.update(width, height, true);
            resizeMenu(width,height);
            updateBackdropCamera(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
            uiScale = viewport.getScreenHeight() * (float)Gdx.graphics.getBackBufferHeight() / height / GamePanel.frameHeight();
            legacyEngine.resizeFrame(Math.round(GamePanel.fieldWidth()*uiScale),Math.round(GamePanel.frameHeight()*uiScale));
        }
    }

    /** Сохраняет накопленный рекорд перед приостановкой приложения. */
    @Override
    public void pause() {
        Sfx.stopEngine();
        GameSettings.sampleFrame(0,false);
        legacyEngine.flushProfile();
    }

    /** Освобождает графические и аудиоресурсы при закрытии окна. */
    @Override
    public void dispose() {
        if (report != null) closeReport();
        if (crosshairCursor != null) crosshairCursor.dispose();
        legacyEngine.dispose();
        if (ui != null) ui.dispose();
        if (backdropTexture != null) backdropTexture.dispose();
        if (starFlight != null) starFlight.dispose();
        if (ships != null) ships.dispose();
        if (projectiles != null) projectiles.dispose();
        if (whitePixel != null) whitePixel.dispose();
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

    /** Фон рисуется в физических пикселях экрана независимо от качества слоя Java2D. */
    private void renderSpaceBackdrop(float delta) {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        if (width <= 0 || height <= 0) return;
        Gdx.gl.glViewport(0, 0, width, height);
        batch.setProjectionMatrix(backdropCamera.combined);
        batch.begin();
        batch.setColor(.44f, .62f, .64f, 1f);
        batch.draw(backdropTexture, 0, 0, width, height);
        starFlight.draw(batch, width, height, delta, GameSettings.detail());
        batch.setColor(1, 1, 1, 1);
        batch.end();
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
    private Cursor crosshairCursor;

    /** Создаёт одинаковый прицел для Windows и Linux вместо платформенного системного курсора. */
    private Cursor createCrosshairCursor() {
        // LWJGL3 требует размер курсора, являющийся степенью двойки.
        Pixmap pixmap = new Pixmap(32, 32, Pixmap.Format.RGBA8888);
        pixmap.setColor(0, 0, 0, 0);
        pixmap.fill();
        int c = 16;
        pixmap.setColor(0,0,.03f,.9f);
        pixmap.drawCircle(c,c,8);
        pixmap.drawCircle(c,c,10);
        pixmap.setColor(.25f,.9f,1f,1f);
        pixmap.drawCircle(c,c,9);
        pixmap.setColor(1f, .55f, .12f, 1f);
        pixmap.drawLine(3, c, 14, c);
        pixmap.drawLine(18, c, 29, c);
        pixmap.drawLine(c, 3, c, 14);
        pixmap.drawLine(c, 18, c, 29);
        pixmap.setColor(1f, 1f, 1f, 1f);
        pixmap.drawLine(4, c, 13, c);
        pixmap.drawLine(19, c, 28, c);
        pixmap.drawLine(c, 4, c, 13);
        pixmap.drawLine(c, 19, c, 28);
        Cursor cursor = Gdx.graphics.newCursor(pixmap, c, c);
        pixmap.dispose();
        return cursor;
    }

    public void aimCursor(boolean playing) {
        if (playing != crosshairActive) {
            if (playing) {
                try {
                    if (crosshairCursor == null) crosshairCursor = createCrosshairCursor();
                    Gdx.graphics.setCursor(crosshairCursor);
                } catch (RuntimeException | LinkageError unsupported) {
                    // Драйверы без custom cursor всё равно должны позволить играть.
                    Gdx.app.error("Input", "Custom cursor unavailable; using system crosshair", unsupported);
                    Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Crosshair);
                }
            } else {
                Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
            }
            crosshairActive = playing;
        }
    }
    private boolean leftWasDown, missileHeld;
    private boolean firingWithMouse;

    /** Переводит координаты указателя из размера окна в логические координаты игры. */
    private void updatePointer() {
        pointerPosition.set(Gdx.input.getX(), Gdx.input.getY(), 0f);
        boolean playing = GamePanel.states == GamePanel.STATES.PLAY;
        aimCursor(playing);
        (playing ? viewport : menuViewport).unproject(pointerPosition);
        GamePanel.mouseX = Math.round(pointerPosition.x);
        // Координаты игрового экрана учитывают верхнюю полосу HUD; меню начинается от поля.
        GamePanel.mouseY = Math.round(pointerPosition.y) - (playing ? GamePanel.hudTop() : 0);
        boolean leftDown = Gdx.input.isButtonPressed(com.badlogic.gdx.Input.Buttons.LEFT);
        boolean overField = GamePanel.mouseX >= 0 && GamePanel.mouseX < GamePanel.fieldWidth()
                && GamePanel.mouseY >= 0 && GamePanel.mouseY < GamePanel.HEIGHT;
        if (!playing || !leftDown) firingWithMouse = false;
        else if (!leftWasDown && overField) firingWithMouse = true;
        if (GamePanel.player != null) {
            boolean mouse = overField && (!leftDown || firingWithMouse);
            GamePanel.player.setFiring(playing && Controls.FIRE.held(mouse));
            GamePanel.player.setWorldRelative(Controls.worldRelative());
            GamePanel.player.setUp(playing && Controls.UP.held(mouse));
            GamePanel.player.setDown(playing && Controls.DOWN.held(mouse));
            GamePanel.player.setLeft(playing && Controls.LEFT.held(mouse));
            GamePanel.player.setRight(playing && Controls.RIGHT.held(mouse));
            if (playing) GamePanel.setBoostHeld(Controls.BOOST.held(mouse));
            boolean launch = playing && Controls.MISSILE.held(mouse);
            if (launch && !missileHeld) GamePanel.player.launchMissile();
            missileHeld = launch;
        }
        // Нажатие, начавшее очередь, не активирует паузу при перемещении мыши через HUD.
        // В меню учитываем только новый клик, чтобы удержание не переходило между экранами.
        boolean clickOnly = report != null || GamePanel.states == GamePanel.STATES.CONFIRM_RESTART
                || GamePanel.states == GamePanel.STATES.MENU
                || GamePanel.states == GamePanel.STATES.REPORT
                || GamePanel.states == GamePanel.STATES.PARTS
                || GamePanel.states == GamePanel.STATES.EVOLUTION
                || GamePanel.states == GamePanel.STATES.GAMEOVER
                || GamePanel.states == GamePanel.STATES.MENUDEF;
        GamePanel.leftMouse = leftDown && !firingWithMouse && (!clickOnly || !leftWasDown);
        leftWasDown = leftDown;
    }

    /** Адаптирует клавиатуру и мышь LibGDX к действиям восстановленной игры. */
    private final class LegacyInput extends InputAdapter {
        private final java.util.Set<Integer> debugHeld = new java.util.HashSet<>();

        private static boolean isDebugKey(int keycode) {
            return keycode == Keys.F8 || keycode == Keys.NUMPAD_ADD || keycode == Keys.NUMPAD_SUBTRACT
                    || (keycode >= Keys.NUM_1 && keycode <= Keys.NUM_7)
                    || (keycode >= Keys.NUMPAD_1 && keycode <= Keys.NUMPAD_7);
        }

        private boolean scoresOpen() {
            return GamePanel.scores != null && GamePanel.scores.open()
                    && (GamePanel.states == GamePanel.STATES.GAMEOVER || GamePanel.states == GamePanel.STATES.MENUDEF);
        }

        @Override public boolean keyTyped(char character) {
            return report == null && GameSettings.typeName(character);
        }

        /** Начинает движение/стрельбу при удержании клавиш и обрабатывает команды меню. */
        @Override
        public boolean keyDown(int keycode) {
            if (report != null) return true;
            if (scoresOpen()) return true;
            if (Controls.open) { Controls.capture(keycode); return true; }
            if (GameSettings.open) return true;
            if (GamePanel.player == null) return false;
            if (GamePanel.states == GamePanel.STATES.CONFIRM_RESTART && keycode != Keys.ESCAPE) return true;
            if (GamePanel.states == GamePanel.STATES.PARTS || GamePanel.states == GamePanel.STATES.EVOLUTION) return true;
            // Выполняем Lab-команду на keyDown: некоторые Linux/Windows-драйверы
            // не присылают keyUp для NumPad, а повторное keyDown блокируем.
            if (labDebugAllowed() && isDebugKey(keycode)) {
                if (debugHeld.add(keycode)) debugCommand(keycode);
                return true;
            }
            switch (keycode) {
                case Keys.ESCAPE -> {
                    if (GamePanel.states == GamePanel.STATES.CONFIRM_RESTART) GamePanel.cancelRestart();
                    else if (GamePanel.states == GamePanel.STATES.PLAY) GamePanel.states = GamePanel.STATES.MENU;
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
            if (report != null) {
                if (keycode == Keys.ESCAPE) closeReport();
                return true;
            }
            if (scoresOpen()) { GamePanel.scores.release(keycode); return true; }
            if (Controls.open) return true;
            if (GameSettings.open) {
                GameSettings.onKeyReleased(keycode);
                return true;
            }
            debugHeld.remove(keycode);
            if (GamePanel.player == null) return false;
            if (GamePanel.states == GamePanel.STATES.CONFIRM_RESTART) return true;
            if (GamePanel.states == GamePanel.STATES.PARTS) {
                switch (keycode) {
                    case Keys.NUM_1, Keys.NUM_2, Keys.NUM_3 -> GamePanel.partsMenu.select(keycode - Keys.NUM_1);
                    case Keys.UP, Keys.W -> GamePanel.partsMenu.move(-1);
                    case Keys.DOWN, Keys.S -> GamePanel.partsMenu.move(1);
                    case Keys.ENTER -> GamePanel.confirmPart();
                    default -> { }
                }
                return true;
            }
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
                case Keys.F -> {
                    if (GamePanel.states == GamePanel.STATES.PLAY && GamePanel.player.canSwitchFire()) {
                        GamePanel.player.progress().toggleFire();
                    }
                }
                case Keys.BACKSPACE -> Gdx.app.exit();
                default -> { return false; }
            }
            return true;
        }

        private static boolean labDebugAllowed() {
            return DeveloperAccess.enabled() && GamePanel.states == GamePanel.STATES.PLAY;
        }

        private static void debugCommand(int keycode) {
            GamePanel.activeSimulation().markPractice();
            switch (keycode) {
                case Keys.F8 -> {
                    // Быстрая проверка эволюции доступна только в экспериментальной сборке.
                    var ship = GamePanel.player.progress();
                    ship.earn(ship.xpToEvolution(), GamePanel.activeSeed());
                }
                case Keys.NUMPAD_ADD -> GamePanel.stepDebugWave(1);
                case Keys.NUMPAD_SUBTRACT -> GamePanel.stepDebugWave(-1);
                case Keys.NUM_1, Keys.NUMPAD_1 -> GamePanel.player.progress().debugUpgrade(ShipProgress.SystemType.POWER);
                case Keys.NUM_2, Keys.NUMPAD_2 -> GamePanel.player.progress().debugUpgrade(ShipProgress.SystemType.VOLLEY);
                case Keys.NUM_3, Keys.NUMPAD_3 -> GamePanel.player.progress().debugUpgrade(ShipProgress.SystemType.THRUST);
                case Keys.NUM_4, Keys.NUMPAD_4 -> GamePanel.player.progress().debugUpgrade(ShipProgress.SystemType.HANDLING);
                case Keys.NUM_5, Keys.NUMPAD_5 -> GamePanel.player.progress().debugUpgrade(ShipProgress.SystemType.HULL);
                case Keys.NUM_6, Keys.NUMPAD_6 -> GamePanel.player.progress().debugUpgrade(ShipProgress.SystemType.ARMOR);
                case Keys.NUM_7, Keys.NUMPAD_7 -> {
                    var ship = GamePanel.player.progress();
                    ship.earn(ship.xpToEvolution(), GamePanel.activeSeed());
                }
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

    }
}
