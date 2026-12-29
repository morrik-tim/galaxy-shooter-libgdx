package com.mrtgames.core.screens.settings;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.rendering.VisualQuality;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.Input.Keys;
import com.mrtgames.core.save.ArcadeScores;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.ui.UiTheme;


/** Общие настройки установки хранятся отдельно от контрольной точки забега. */
public final class GameSettings {
    public static boolean open;
    static boolean ignoreEscapeRelease;
    private static Preferences prefs;
    private static com.mrtgames.core.save.Rankings rankings;
    private static boolean publish, publishDraft;
    private static final MenuButton PUBLISH = new MenuButton(200, 320, 278, 34);
    public static void rankings(com.mrtgames.core.save.Rankings service) { rankings=service; }
    public static com.mrtgames.core.save.Rankings rankings() { return rankings; }
    public static boolean publishing() { return publish && rankings!=null; }
    private static String pilot = "", draft;
    private static final MenuButton NAME = new MenuButton(200, 105, 270, 32);
    private static final MenuButton SAVE_NAME = new MenuButton(200, 376, 260, 42);
    private static final MenuButton CANCEL_NAME = new MenuButton(200, 431, 260, 38);

    public static String pilotName() {
        return pilot.isBlank() ? tr("scores.guest") : pilot;
    }

    public static boolean typeName(char c) {
        if (!open || draft == null) return false;
        if (draft.length() < 12 && ArcadeScores.allowed(c) && c != '.') draft += c;
        return true;
    }

    private static void saveName() {
        pilot = draft.strip();
        publish = publishDraft;
        prefs.putString("pilotName", pilot).putBoolean("publishScores",publish).flush();
        if (rankings!=null) rankings.enable(publish);
        draft = null;
    }
    private static final VisualQuality quality = new VisualQuality();

    public static VisualQuality.Detail detail() { return quality.detail(); }
    public static void sampleFrame(float delta, boolean playing) { quality.sample(delta, playing); }
    private static int music, effects;
    private static boolean vsync;
    private GameSettings() {}

    /** Отпускание Esc после выхода из привязок не должно закрыть и настройки. */
    public static void onKeyReleased(int keycode) {
        if (draft != null) {
            if (keycode == Keys.BACKSPACE && !draft.isEmpty()) draft = draft.substring(0, draft.length()-1);
            if (keycode == Keys.ESCAPE) draft = null;
            if (keycode == Keys.ENTER || keycode == Keys.NUMPAD_ENTER) saveName();
            return;
        }
        if (keycode == com.badlogic.gdx.Input.Keys.ESCAPE && !ignoreEscapeRelease && !VersionMenu.back()) open = false;
        ignoreEscapeRelease = false;
    }

    public static void load() {
        prefs = Gdx.app.getPreferences(DisplaySettings.PROFILE);
        pilot = prefs.getString("pilotName", "").strip();
        publish = prefs.getBoolean("publishScores",false);
        if (rankings!=null) rankings.enable(publish);
        draft = null;
        Lang.select(prefs.getString("language", "en"));
        quality.select(prefs.getString("graphicsQuality", "HIGH"));
        music = clamp(prefs.getInteger("music", 100));
        effects = clamp(prefs.getInteger("effects", 100));
        vsync = prefs.getBoolean("vsync", true);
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
                Gdx.graphics.setWindowedMode(DisplaySettings.windowWidth(mode.width),
                        DisplaySettings.windowHeight(mode.height));
    }

    private static final MenuButton DISPLAY = new MenuButton(200, 260, 270, 38);
    private static final MenuButton SYNC = new MenuButton(200, 313, 270, 38);
    private static final MenuButton QUALITY = new MenuButton(200, 366, 270, 38);
    private static final MenuButton LANGUAGE = new MenuButton(271, 471, 128, 32);
    private static final MenuButton BINDINGS = new MenuButton(200, 431, 270, 32);
    private static final MenuButton VERSIONS = new MenuButton(129, 471, 128, 32);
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

    public static void update() { update(false); }

    public static void updatePaused() {
        if (Controls.open) Controls.update();
        else update(true);
    }

    public static void drawPaused(UiCanvas g) {
        if (Controls.open) Controls.draw(g);
        else draw(g,true);
    }

    public static void closePaused() {
        Controls.close();
        open = ignoreEscapeRelease = false;
        GamePanel.leftMouse = GamePanel.enter = false;
    }

    private static void update(boolean paused) {
        if (!GamePanel.leftMouse) return;
        Sfx.CLICK.play();
        if (VersionMenu.open) { VersionMenu.update(); return; }
        if (draft != null) {
            if (SAVE_NAME.clicked()) saveName();
            else if (CANCEL_NAME.clicked()) draft = null;
            else if (rankings!=null && PUBLISH.clicked()) {
                publishDraft=!publishDraft;
            }
            return;
        }
        if (!paused && NAME.clicked()) { draft = pilot; publishDraft=publish; return; }
        if (!paused && LANGUAGE.clicked()) {
            Lang.select(Lang.code().equals("en") ? "ru" : "en");
            prefs.putString("language", Lang.code()).flush();
            return;
        }
        if (!paused && VersionMenu.available() && VERSIONS.clicked()) { VersionMenu.show(); return; }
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
        if (paused && DISPLAY.clicked()) {
            // Сохраняем выбор, не меняя размеры активной арены и не вызывая вложенный render().
            prefs.putBoolean("fullscreen", !prefs.getBoolean("fullscreen", fullscreen)).flush();
        } else if (DISPLAY.clicked()) {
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
        if (!paused && REPORT.clicked()) reportRequested = true;
        if ((paused ? PAUSE_BACK : BACK).clicked()) open = false;
    }

    private static final MenuButton PAUSE_BACK = new MenuButton(200, 509, 180, 38);

    public static void draw(UiCanvas g) { draw(g,false); }

    private static void draw(UiCanvas g, boolean paused) {
        if (VersionMenu.open) { VersionMenu.draw(g); return; }
        if (draft != null) {
            UiTheme.drawPanel(g, 200, 300, 348, 380);
            UiTheme.drawTitle(g, tr("coop.nick"), 200, 168, UiTheme.CYAN);
            UiTheme.drawPanel(g, 200, 210, 270, 46);
            UiTheme.drawFitted(g, draft + "_", 200, 217, UiTheme.BUTTON_FONT, UiTheme.TEXT, 250);
            UiTheme.drawFitted(g, draft.length() + " / 12   ·   " + tr("pilot.fallback"),
                    200, 255, UiTheme.LABEL_FONT, UiTheme.MUTED, 320);
            if (rankings!=null) {
                String publicName=draft.isBlank()?tr("scores.guest"):draft.strip();
                UiTheme.drawFitted(g,tr("scores.publicName")+" "+publicName,200,284,UiTheme.LABEL_FONT,UiTheme.CYAN,310);
                PUBLISH.draw(g,tr(publishDraft?"scores.enabled":"scores.disabled"));
            }
            SAVE_NAME.draw(g, tr("scores.save"));
            CANCEL_NAME.draw(g, tr("back"));
            return;
        }
        UiTheme.drawPanel(g, 200, 300, 360, 530);
        UiTheme.drawTitle(g, tr("settings"), 200, 77, UiTheme.CYAN);
        if (!paused) NAME.draw(g, tr("coop.nick") + "   " + pilotName());
        MUSIC.draw(g, tr("music"), music);
        EFFECTS.draw(g, tr("effects"), effects);
        boolean fullscreen=Gdx.graphics.isFullscreen();
        if (paused) {
            fullscreen=prefs.getBoolean("fullscreen",fullscreen);
            UiTheme.drawFitted(g,tr("pause.display"),200,236,UiTheme.LABEL_FONT,UiTheme.MUTED,312);
        }
        DISPLAY.draw(g, tr(fullscreen ? "display_fullscreen" : "display_windowed"));
        SYNC.draw(g, vsync ? tr("v_sync_on") : tr("v_sync_off"));
        String active = quality.mode() == VisualQuality.Mode.AUTO ? tr("auto") + " " + tr(quality.detail().name().toLowerCase(java.util.Locale.ROOT)) : tr(quality.mode().name().toLowerCase(java.util.Locale.ROOT));
        QUALITY.draw(g, tr("graphics") + " " + active);
        String materials = switch (quality.detail()) {
            case LOW -> tr("basic_sprites");
            case MEDIUM -> tr("surface_lighting_glow");
            case HIGH -> tr("surface_lighting_glow_explosions");
        };
        UiTheme.drawCenteredText(g, materials, 200, 404, UiTheme.LABEL_FONT, UiTheme.MUTED);
        BINDINGS.draw(g, tr("controls"));
        if (paused) {
            PAUSE_BACK.draw(g,tr("back"));
            return;
        }
        if (VersionMenu.available()) VERSIONS.draw(g, tr("versions"));
        LANGUAGE.draw(g, tr("language_en"));
        REPORT.draw(g, tr("report_bug"));
        BACK.draw(g, tr("back"));
    }
}
