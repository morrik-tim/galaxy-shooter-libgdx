package com.mrtgames.core.screens.menu;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.coop.GameVersion;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.ui.UiTheme;

import java.awt.Color;

/** Стартовый экран игры с рекордом, управлением и кнопками запуска. */
public class MainMenu {
    private static final int BUTTON_WIDTH = 260;
    private static final int BUTTON_HEIGHT = 56;
    private static final int SAVED_BUTTON_HEIGHT = 46;
    private static final int MODE_BUTTON_WIDTH = 260;
    private static final int MODE_BUTTON_HEIGHT = 32;
    private static final int MODE_CENTER_Y = 246;
    private static final int CONTROLS_CENTER_Y = 284;
    private static final int CHECKPOINT_DESCRIPTION_Y = 319;
    private static final int CONTINUE_BUTTON_Y = 352;
    private static final int NEW_GAME_BUTTON_Y = 408;
    private static final int SAVED_EXIT_BUTTON_Y = 464;
    public static boolean coopRequested;
    /** Кооператив входит в текущую Lab-сборку и доступен без JVM-флага. */
    private static boolean coopEnabled() { return true; }
    private static boolean coopHovered() {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, GamePanel.WIDTH / 2, 510, BUTTON_WIDTH, 32);
    }
    private boolean startHovered;
    private boolean continueHovered;
    private boolean newGameHovered;
    private boolean exitHovered;
    private boolean controlsHovered;
    private boolean modeHovered;

    /** Обрабатывает наведение, запуск игры и выход из главного меню. */
    public void update() {
        if (GamePanel.scores.open()) { GamePanel.scores.update(); return; }
        if (Controls.open) { Controls.update(); return; }
        if (GameSettings.open) { GameSettings.update(); return; }
        int centerX = GamePanel.WIDTH / 2;
        int startY = 342;
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        boolean hasCheckpoint = checkpoint != null;
        boolean mouseClicked = GamePanel.leftMouse;
        int exitY = 422;
        modeHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                MODE_CENTER_Y, MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT);
        controlsHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                CONTROLS_CENTER_Y, MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT);
        startHovered = GamePanel.profileReady() && !hasCheckpoint && (GamePanel.enter
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, startY, BUTTON_WIDTH, BUTTON_HEIGHT));
        continueHovered = hasCheckpoint
                && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, CONTINUE_BUTTON_Y, BUTTON_WIDTH, SAVED_BUTTON_HEIGHT);
        newGameHovered = hasCheckpoint
                && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, NEW_GAME_BUTTON_Y, BUTTON_WIDTH, SAVED_BUTTON_HEIGHT);
        exitHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                        hasCheckpoint ? SAVED_EXIT_BUTTON_Y : exitY, BUTTON_WIDTH,
                        hasCheckpoint ? SAVED_BUTTON_HEIGHT : BUTTON_HEIGHT);

        Sfx.hover(modeHovered ? 1 : controlsHovered ? 2 : startHovered || continueHovered ? 3
                : newGameHovered ? 4 : exitHovered ? 5 : 0);
        if (mouseClicked && coopEnabled() && coopHovered()) {
            GamePanel.leftMouse = false;
            coopRequested = true;
            return;
        }
        if (mouseClicked && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, 265, 192, 130, 54)) {
            GamePanel.scores.browse(GamePanel.getSelectedMode());
        } else if (modeHovered && mouseClicked) {
            Sfx.CLICK.play();
            GamePanel.toggleSelectedMode();
        } else if (controlsHovered && mouseClicked) {
            Sfx.CLICK.play();
            GameSettings.open = true;
            GamePanel.leftMouse = false;
        } else if (hasCheckpoint && continueHovered && mouseClicked) {
            GamePanel.continueSavedRun();
        } else if (hasCheckpoint && newGameHovered && mouseClicked) {
            GamePanel.requestRestart();
        } else if (startHovered && mouseClicked) {
            GamePanel.requestRestart();
        } else if (exitHovered && mouseClicked) {
            Gdx.app.exit();
        }
    }

    /** Рисует главное меню в едином стиле с остальными экранами игры. */
    public void draw(UiCanvas g) {
        if (GamePanel.scores.open()) { GamePanel.scores.draw(g); return; }
        if (Controls.open) { Controls.draw(g); return; }
        if (GameSettings.open) { GameSettings.draw(g); return; }
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 340, 480);
        UiTheme.drawTitle(g, tr("galaxy_shooter"), centerX, 115, UiTheme.CYAN);
        UiTheme.drawBadge(g, tr("version") + " " + GameVersion.VERSION, centerX, 142);
        GameMode selectedMode = GamePanel.getSelectedMode();
        String difficulty = tr(selectedMode.name().toLowerCase(java.util.Locale.ROOT));
        UiTheme.drawStatCard(g, tr("best") + " · " + difficulty, GamePanel.scores.bestScore(selectedMode),
                130, 192, 120, 56, UiTheme.GOLD);
        UiTheme.drawButton(g, tr("scores.title"), 265, 192, 130, 54,
                UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, 265, 192, 130, 54), false);
        UiTheme.drawButton(g, tr("mode") + " " + difficulty, centerX, MODE_CENTER_Y,
                MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT, modeHovered, false);
        UiTheme.drawButton(g, tr("settings"),
                centerX, CONTROLS_CENTER_Y, MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT, controlsHovered, false);
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        if (checkpoint == null) {
            UiTheme.drawButton(g, GamePanel.profileReady() ? tr("start_game") : GamePanel.profileMessage(), centerX, 342, BUTTON_WIDTH, BUTTON_HEIGHT,
                    startHovered, true);
            UiTheme.drawButton(g, tr("exit"), centerX, 422, BUTTON_WIDTH, BUTTON_HEIGHT,
                    exitHovered, false);
        } else {
            UiTheme.drawCenteredText(g, tr("checkpoint_wave") + " " + checkpoint.waveNumber()
                    + " · " + tr(checkpoint.gameMode().name().toLowerCase(java.util.Locale.ROOT)), centerX, CHECKPOINT_DESCRIPTION_Y,
                    UiTheme.SMALL_FONT, UiTheme.CYAN);
            UiTheme.drawButton(g, tr("continue_wave") + " " + checkpoint.waveNumber(), centerX, CONTINUE_BUTTON_Y,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, continueHovered, true);
            UiTheme.drawButton(g, tr("new_game"), centerX, NEW_GAME_BUTTON_Y,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, newGameHovered, false);
            UiTheme.drawButton(g, tr("exit"), centerX, SAVED_EXIT_BUTTON_Y,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, exitHovered, false);
        }
        if (coopEnabled()) {
            UiTheme.drawButton(g, tr("coop.online"), centerX, 510, BUTTON_WIDTH, 32, coopHovered(), false);
        } else {
            UiTheme.drawCenteredText(g, tr("mouse_aim_settings_for_controls"), centerX, 512,
                    UiTheme.SMALL_FONT, UiTheme.MUTED);
        }
        UiTheme.drawCenteredText(g, tr("developed_by_marat"), centerX, GamePanel.HEIGHT - 43,
                UiTheme.SMALL_FONT, new Color(205, 220, 237));
        UiTheme.drawCenteredText(g, tr("music_zarina_nugmanova"), centerX, GamePanel.HEIGHT - 22,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
    }
}
