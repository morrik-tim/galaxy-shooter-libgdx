package com.mrtgames.core.screens.menu;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.main.GameVersion;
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
    private boolean startHovered;
    private boolean continueHovered;
    private boolean newGameHovered;
    private boolean exitHovered;
    private boolean controlsHovered;
    private boolean modeHovered;

    /** Обрабатывает наведение, запуск игры и выход из главного меню. */
    public void update() {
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
        if (modeHovered && mouseClicked) {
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
        if (Controls.open) { Controls.draw(g); return; }
        if (GameSettings.open) { GameSettings.draw(g); return; }
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 340, 480);
        UiTheme.drawTitle(g, "GALAXY SHOOTER", centerX, 115, UiTheme.CYAN);
        UiTheme.drawBadge(g, "VERSION " + GameVersion.VERSION, centerX, 142);
        UiTheme.drawStatCard(g, "BEST SCORE", GamePanel.getBestScore(),
                centerX, 192, 220, 56, UiTheme.GOLD);
        GameMode selectedMode = GamePanel.getSelectedMode();
        UiTheme.drawButton(g, "MODE: " + selectedMode.getDisplayName(), centerX, MODE_CENTER_Y,
                MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT, modeHovered, false);
        UiTheme.drawButton(g, "SETTINGS",
                centerX, CONTROLS_CENTER_Y, MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT, controlsHovered, false);
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        if (checkpoint == null) {
            UiTheme.drawButton(g, GamePanel.profileReady() ? "START GAME" : GamePanel.profileMessage(), centerX, 342, BUTTON_WIDTH, BUTTON_HEIGHT,
                    startHovered, true);
            UiTheme.drawButton(g, "EXIT", centerX, 422, BUTTON_WIDTH, BUTTON_HEIGHT,
                    exitHovered, false);
        } else {
            UiTheme.drawCenteredText(g, "CHECKPOINT · WAVE " + checkpoint.waveNumber()
                    + " · " + checkpoint.gameMode().getDisplayName(), centerX, CHECKPOINT_DESCRIPTION_Y,
                    UiTheme.SMALL_FONT, UiTheme.CYAN);
            UiTheme.drawButton(g, "CONTINUE WAVE " + checkpoint.waveNumber(), centerX, CONTINUE_BUTTON_Y,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, continueHovered, true);
            UiTheme.drawButton(g, "NEW GAME", centerX, NEW_GAME_BUTTON_Y,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, newGameHovered, false);
            UiTheme.drawButton(g, "EXIT", centerX, SAVED_EXIT_BUTTON_Y,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, exitHovered, false);
        }
        String controls = "MOUSE AIM   ·   SETTINGS FOR CONTROLS";
        UiTheme.drawCenteredText(g, controls, centerX, 512,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, "DEVELOPED BY MARAT", centerX, GamePanel.HEIGHT - 43,
                UiTheme.SMALL_FONT, new Color(205, 220, 237));
        UiTheme.drawCenteredText(g, "MUSIC  ·  ZARINA NUGMANOVA", centerX, GamePanel.HEIGHT - 22,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
    }
}
