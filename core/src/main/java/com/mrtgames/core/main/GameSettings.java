package com.mrtgames.core.main;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Graphics2D;

/** Общие настройки установки хранятся отдельно от контрольной точки забега. */
public final class GameSettings {
    public static boolean open;
    static boolean ignoreEscapeRelease;
    private static Preferences prefs;
    private static int music, effects;
    private static boolean vsync;
    private GameSettings() {}

    static void load() {
        prefs = Gdx.app.getPreferences("GalaxyShooterSettings");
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
        GamePanel.a_fire.setLevel(effects);
        GamePanel.a_dead.setLevel(effects);
        GamePanel.a_hit.setLevel(effects);
        GamePanel.a_pickup.setLevel(effects);
        GamePanel.a_powerup.setLevel(effects);
    }

    private static boolean setDisplay(boolean fullscreen) {
        var mode = Gdx.graphics.getDisplayMode();
        return fullscreen ? Gdx.graphics.setFullscreenMode(mode) :
                Gdx.graphics.setWindowedMode(Math.min(960, mode.width * 4 / 5),
                        Math.min(768, mode.height * 4 / 5));
    }

    public static void draw(Graphics2D g) {
        UiTheme.drawPanel(g, 200, 300, 360, 530);
        UiTheme.drawTitle(g, "SETTINGS", 200, 99, UiTheme.CYAN);
        int nextMusic = volume(g, "MUSIC", music, 164);
        int nextEffects = volume(g, "EFFECTS", effects, 222);
        if (music != nextMusic || effects != nextEffects) {
            music = nextMusic;
            effects = nextEffects;
            applyAudio();
            prefs.putInteger("music", music).putInteger("effects", effects).flush();
        }
        boolean fullscreen = Gdx.graphics.isFullscreen();
        if (button(g, fullscreen ? "DISPLAY: FULLSCREEN" : "DISPLAY: WINDOWED", 200, 298, 270)) {
            // GLFW может вызвать resize и повторный render прямо из смены режима.
            // Завершаем текущую отрисовку, прежде чем заменять буферы окна.
            Gdx.app.postRunnable(() -> {
                if (setDisplay(!fullscreen)) prefs.putBoolean("fullscreen", !fullscreen).flush();
            });
        }
        if (button(g, vsync ? "V-SYNC: ON" : "V-SYNC: OFF", 200, 357, 270)) {
            vsync = !vsync;
            Gdx.graphics.setVSync(vsync);
            prefs.putBoolean("vsync", vsync).flush();
        }
        if (button(g, "CONTROLS", 200, 431, 270)) Controls.open = true;
        if (button(g, "BACK", 200, 508, 180)) open = false;
    }

    private static int volume(Graphics2D g, String title, int value, int y) {
        UiTheme.drawCenteredText(g, title + "   " + value + "%", 200, y + 6, UiTheme.BUTTON_FONT, UiTheme.TEXT);
        if (button(g, "-", 78, y, 44)) return clamp(value - 10);
        if (button(g, "+", 322, y, 44)) return clamp(value + 10);
        return value;
    }

    private static boolean button(Graphics2D g, String label, int x, int y, int width) {
        boolean hover = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, 38);
        UiTheme.drawButton(g, label, x, y, width, 38, hover, false);
        return hover && GamePanel.leftMouse;
    }
}
