package com.mrtgames.core.screens;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GameVersion;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.score.Records;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Color;
import java.awt.Graphics2D;

/** Стартовый экран игры с рекордом, управлением и кнопками запуска. */
public class MainMenu {
    private static final int BUTTON_WIDTH = 260;
    private static final int BUTTON_HEIGHT = 56;
    private static final int SAVED_BUTTON_HEIGHT = 48;
    private boolean startHovered;
    private boolean continueHovered;
    private boolean newGameHovered;
    private boolean exitHovered;

    /** Обрабатывает наведение, запуск игры и выход из главного меню. */
    public void update() {
        int centerX = GamePanel.WIDTH / 2;
        int startY = GamePanel.HEIGHT / 2;
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        boolean hasCheckpoint = checkpoint != null;
        int continueY = startY - 22;
        int newGameY = startY + 42;
        int savedExitY = startY + 106;
        int exitY = startY + 90;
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

        if (hasCheckpoint && continueHovered && GamePanel.leftMouse) {
            GamePanel.continueSavedRun();
        } else if (hasCheckpoint && newGameHovered && GamePanel.leftMouse) {
            GamePanel.restartRun();
        } else if (startHovered && GamePanel.leftMouse) {
            GamePanel.restartRun();
        } else if (exitHovered && GamePanel.leftMouse) {
            Gdx.app.exit();
        }
    }

    /** Рисует главное меню в едином стиле с остальными экранами игры. */
    public void draw(Graphics2D g) {
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 340, 440);
        UiTheme.drawTitle(g, "GALAXY SHOOTER", centerX, 126, UiTheme.CYAN);
        UiTheme.drawBadge(g, "VERSION " + GameVersion.VERSION, centerX, 153);
        UiTheme.drawStatCard(g, "BEST SCORE", Records.getBestScore(),
                centerX, 205, 220, 58, UiTheme.GOLD);
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        if (checkpoint == null) {
            UiTheme.drawButton(g, "START GAME", centerX, centerY, BUTTON_WIDTH, BUTTON_HEIGHT,
                    startHovered, true);
            UiTheme.drawButton(g, "EXIT", centerX, centerY + 90, BUTTON_WIDTH, BUTTON_HEIGHT,
                    exitHovered, false);
        } else {
            UiTheme.drawCenteredText(g, "CHECKPOINT · WAVE " + checkpoint.waveNumber(), centerX, 250,
                    UiTheme.SMALL_FONT, UiTheme.CYAN);
            UiTheme.drawButton(g, "CONTINUE WAVE " + checkpoint.waveNumber(), centerX, centerY - 22,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, continueHovered, true);
            UiTheme.drawButton(g, "NEW GAME", centerX, centerY + 42,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, newGameHovered, false);
            UiTheme.drawButton(g, "EXIT", centerX, centerY + 106,
                    BUTTON_WIDTH, SAVED_BUTTON_HEIGHT, exitHovered, false);
        }
        UiTheme.drawCenteredText(g, "WASD / ARROWS   ·   SPACE TO FIRE", centerX, 470,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, "DEVELOPED BY MARAT", centerX, GamePanel.HEIGHT - 43,
                UiTheme.SMALL_FONT, new Color(205, 220, 237));
        UiTheme.drawCenteredText(g, "MUSIC  ·  ZARINA NUGMANOVA", centerX, GamePanel.HEIGHT - 22,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
    }
}
