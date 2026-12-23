package com.mrtgames.core.screens.settings;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.rendering.VisualQuality;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.ui.UiTheme;


/** Общие настройки установки хранятся отдельно от контрольной точки забега. */
public final class GameSettings {
    public static boolean open;
    static boolean ignoreEscapeRelease;
    private static Preferences prefs;
    private static final VisualQuality quality = new VisualQuality();

    public static VisualQuality.Detail detail() { return quality.detail(); }
    public static void sampleFrame(float delta, boolean playing) { quality.sample(delta, playing); }
    private static int music, effects;
    private static boolean vsync;
    private GameSettings() {}

    /** Отпускание Esc после выхода из привязок не должно закрыть и настройки. */
    public static void onKeyReleased(int keycode) {
        if (keycode == com.badlogic.gdx.Input.Keys.ESCAPE && !ignoreEscapeRelease && !VersionMenu.back()) open = false;
        ignoreEscapeRelease = false;
    }

    public static void load() {
        prefs = Gdx.app.getPreferences("GalaxyShooterSettings");
        quality.select(prefs.getString("graphicsQuality", "HIGH"));
        music = clamp(prefs.getInteger("music", 100));
        effects = clamp(prefs.getInteger("effects", 100));
        vsync = prefs.getBoolean("vsync", true);
        boolean fullscreen = prefs.getBoolean("fullscreen", true);
        if (fullscreen != Gdx.graphics.isFullscreen()) setDisplay(fullscreen);
        Gdx.graphics.setVSync(vsync);
        applyAudio();
    }

    private static int clamp(int value) { return Math.max(0, Math.min(100, value)); }

    private static void applyAudio() {
        GamePanel.a_msc.setLevel(music);
        Sfx.volume(effects);
    }

    private static boolean setDisplay(boolean fullscreen) {
        var mode = Gdx.graphics.getDisplayMode();
        return fullscreen ? Gdx.graphics.setFullscreenMode(mode) :
                Gdx.graphics.setWindowedMode(Math.min(960, mode.width * 4 / 5),
                        Math.min(768, mode.height * 4 / 5));
    }

    private static final MenuButton DISPLAY = new MenuButton(200, 260, 270, 38);
    private static final MenuButton SYNC = new MenuButton(200, 313, 270, 38);
    private static final MenuButton QUALITY = new MenuButton(200, 366, 270, 38);
    private static final MenuButton BINDINGS = new MenuButton(200, 431, 270, 32);
    private static final MenuButton VERSIONS = new MenuButton(200, 471, 270, 32);
    private static final MenuButton BACK = new MenuButton(281, 515, 110, 38);
    private static final MenuButton REPORT = new MenuButton(139, 515, 150, 38);
    private static boolean reportRequested;

    public static boolean takeReportRequest() {
        boolean requested = reportRequested;
        reportRequested = false;
        return requested;
    }
    private static final VolumeControl MUSIC = new VolumeControl(147);
    private static final VolumeControl EFFECTS = new VolumeControl(200);

    private record VolumeControl(MenuButton minus, MenuButton plus) {
        VolumeControl(int y) {
            this(new MenuButton(78, y, 44, 38), new MenuButton(322, y, 44, 38));
        }

        int update(int value) {
            if (minus.clicked()) return clamp(value - 10);
            if (plus.clicked()) return clamp(value + 10);
            return value;
        }

        void draw(UiCanvas g, String title, int value) {
            UiTheme.drawCenteredText(g, title + "   " + value + "%", 200, minus.y() + 6, UiTheme.BUTTON_FONT, UiTheme.TEXT);
            minus.draw(g, "-");
            plus.draw(g, "+");
        }
    }

    public static void update() {
        if (!GamePanel.leftMouse) return;
        Sfx.CLICK.play();
        if (VersionMenu.open) { VersionMenu.update(); return; }
        if (VERSIONS.clicked()) { VersionMenu.show(); return; }
        int nextMusic = MUSIC.update(music);
        int nextEffects = EFFECTS.update(effects);
        if (music != nextMusic || effects != nextEffects) {
            music = nextMusic;
            effects = nextEffects;
            applyAudio();
            Sfx.PICKUP.play();
            prefs.putInteger("music", music).putInteger("effects", effects).flush();
        }
        boolean fullscreen = Gdx.graphics.isFullscreen();
        if (DISPLAY.clicked()) {
            // GLFW может вызвать resize и повторный render прямо из смены режима.
            // Завершаем текущую отрисовку, прежде чем заменять буферы окна.
            Gdx.app.postRunnable(() -> {
                if (setDisplay(!fullscreen)) prefs.putBoolean("fullscreen", !fullscreen).flush();
            });
        }
        if (SYNC.clicked()) {
            vsync = !vsync;
            Gdx.graphics.setVSync(vsync);
            prefs.putBoolean("vsync", vsync).flush();
        }
        if (QUALITY.clicked()) {
            quality.next();
            prefs.putString("graphicsQuality", quality.mode().name()).flush();
        }
        if (BINDINGS.clicked()) Controls.open = true;
        if (REPORT.clicked()) reportRequested = true;
        if (BACK.clicked()) open = false;
    }

    public static void draw(UiCanvas g) {
        if (VersionMenu.open) { VersionMenu.draw(g); return; }
        UiTheme.drawPanel(g, 200, 300, 360, 530);
        UiTheme.drawTitle(g, "SETTINGS", 200, 99, UiTheme.CYAN);
        MUSIC.draw(g, "MUSIC", music);
        EFFECTS.draw(g, "EFFECTS", effects);
        DISPLAY.draw(g, Gdx.graphics.isFullscreen() ? "DISPLAY: FULLSCREEN" : "DISPLAY: WINDOWED");
        SYNC.draw(g, vsync ? "V-SYNC: ON" : "V-SYNC: OFF");
        String active = quality.mode() == VisualQuality.Mode.AUTO ? "AUTO / " + quality.detail() : quality.mode().name();
        QUALITY.draw(g, "GRAPHICS: " + active);
        String materials = switch (quality.detail()) {
            case LOW -> "BASIC SPRITES";
            case MEDIUM -> "SURFACE LIGHTING + GLOW";
            case HIGH -> "SURFACE LIGHTING + GLOW + EXPLOSIONS";
        };
        UiTheme.drawCenteredText(g, materials, 200, 404, UiTheme.LABEL_FONT, UiTheme.MUTED);
        BINDINGS.draw(g, "CONTROLS");
        VERSIONS.draw(g, "VERSIONS");
        REPORT.draw(g, "REPORT BUG");
        BACK.draw(g, "BACK");
    }
}
