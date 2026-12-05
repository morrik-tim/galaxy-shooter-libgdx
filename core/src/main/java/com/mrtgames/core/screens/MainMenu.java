package com.mrtgames.core.screens;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GameVersion;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.score.Records;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Color;
import java.awt.Graphics2D;

/** Стартовый экран игры с рекордом, управлением и кнопками запуска. */
public class MainMenu {
    private static final int BUTTON_WIDTH = 260;
    private static final int BUTTON_HEIGHT = 56;
    private static final int SAVED_BUTTON_HEIGHT = 46;
    private static final int MODE_BUTTON_WIDTH = 260;
    private static final int MODE_BUTTON_HEIGHT = 40;
    private static final int MODE_CENTER_Y = 246;
    private static final int MODE_DESCRIPTION_Y = 286;
    private static final int CHECKPOINT_DESCRIPTION_Y = 309;
    private static final int CONTINUE_BUTTON_Y = 345;
    private static final int NEW_GAME_BUTTON_Y = 401;
    private static final int SAVED_EXIT_BUTTON_Y = 457;
    private boolean startHovered;
    private boolean continueHovered;
    private boolean newGameHovered;
    private boolean exitHovered;
    private boolean modeHovered;
    private boolean mouseWasDown;

    /** Обрабатывает наведение, запуск игры и выход из главного меню. */
    public void update() {
        int centerX = GamePanel.WIDTH / 2;
        int startY = 342;
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        boolean hasCheckpoint = checkpoint != null;
        boolean mouseClicked = GamePanel.leftMouse && !mouseWasDown;
        mouseWasDown = GamePanel.leftMouse;
        int continueY = CONTINUE_BUTTON_Y;
        int newGameY = NEW_GAME_BUTTON_Y;
        int savedExitY = SAVED_EXIT_BUTTON_Y;
        int exitY = 422;
        modeHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                MODE_CENTER_Y, MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT);
        startHovered = !hasCheckpoint && (GamePanel.enter
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, startY, BUTTON_WIDTH, BUTTON_HEIGHT));
        continueHovered = hasCheckpoint
                && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, continueY, BUTTON_WIDTH, SAVED_BUTTON_HEIGHT);
        newGameHovered = hasCheckpoint
                && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, newGameY, BUTTON_WIDTH, SAVED_BUTTON_HEIGHT);
        exitHovered = GamePanel.bksp
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                        hasCheckpoint ? savedExitY : exitY, BUTTON_WIDTH,
                        hasCheckpoint ? SAVED_BUTTON_HEIGHT : BUTTON_HEIGHT);

        if (modeHovered && mouseClicked) {
            GamePanel.toggleSelectedMode();
        } else if (hasCheckpoint && continueHovered && mouseClicked) {
            GamePanel.continueSavedRun();
        } else if (hasCheckpoint && newGameHovered && mouseClicked) {
            GamePanel.restartRun();
        } else if (startHovered && mouseClicked) {
            GamePanel.restartRun();
        } else if (exitHovered && mouseClicked) {
            Gdx.app.exit();
        }
    }

    /** Рисует главное меню в едином стиле с остальными экранами игры. */
    public void draw(Graphics2D g) {
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 340, 480);
        UiTheme.drawTitle(g, "GALAXY SHOOTER", centerX, 115, UiTheme.CYAN);
        UiTheme.drawBadge(g, "VERSION " + GameVersion.VERSION, centerX, 142);
        UiTheme.drawStatCard(g, "BEST SCORE", Records.getBestScore(),
                centerX, 192, 220, 56, UiTheme.GOLD);
        GameMode selectedMode = GamePanel.getSelectedMode();
        UiTheme.drawButton(g, "MODE: " + selectedMode.getDisplayName(), centerX, MODE_CENTER_Y,
                MODE_BUTTON_WIDTH, MODE_BUTTON_HEIGHT, modeHovered, false);
        String modeDescription;
        Color modeDescriptionColor;
        if (selectedMode == GameMode.EASY) {
            modeDescription = "CLASSIC WASD  ·  INERTIA";
            modeDescriptionColor = UiTheme.CYAN;
        } else if (selectedMode == GameMode.MOUSE_TEST) {
            modeDescription = "MOUSE AIM  ·  UNLIMITED AMMO";
            modeDescriptionColor = UiTheme.CYAN;
        } else if (selectedMode == GameMode.HARDCORE) {
            modeDescription = "160 AMMO  ·  1 ARMOR";
            modeDescriptionColor = UiTheme.GOLD;
        } else {
            modeDescription = "CLASSIC WASD  ·  UNLIMITED AMMO";
            modeDescriptionColor = UiTheme.MUTED;
        }
        UiTheme.drawCenteredText(g, modeDescription, centerX, MODE_DESCRIPTION_Y, UiTheme.SMALL_FONT,
                modeDescriptionColor);
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        if (checkpoint == null) {
            UiTheme.drawButton(g, "START GAME", centerX, 342, BUTTON_WIDTH, BUTTON_HEIGHT,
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
        String controls = selectedMode != GameMode.MOUSE_TEST
                ? "WASD MOVE   ·   SHIFT BOOST   ·   SPACE FIRE"
                : "MOUSE AIM  ·  W THRUST  ·  S BRAKE  ·  SPACE FIRE";
        UiTheme.drawCenteredText(g, controls, centerX, 512,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, "DEVELOPED BY MARAT", centerX, GamePanel.HEIGHT - 43,
                UiTheme.SMALL_FONT, new Color(205, 220, 237));
        UiTheme.drawCenteredText(g, "MUSIC  ·  ZARINA NUGMANOVA", centerX, GamePanel.HEIGHT - 22,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
    }
}
