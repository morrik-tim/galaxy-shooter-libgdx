package com.mrtgames.core.screens;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.score.Records;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Graphics2D;

/** Экран завершения игры с итоговым счётом и поздравлением. */
public class GameEnd {
    private static final int BUTTON_WIDTH = 270;
    private static final int BUTTON_HEIGHT = 54;
    private boolean restartHovered;
    private boolean exitHovered;

    /** Обрабатывает перезапуск после победы или выход из игры. */
    public void update() {
        int centerX = GamePanel.WIDTH / 2;
        int restartY = GamePanel.HEIGHT / 2;
        int exitY = restartY + 88;
        restartHovered = GamePanel.enter || GamePanel.res
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, restartY, BUTTON_WIDTH, BUTTON_HEIGHT);
        exitHovered = GamePanel.bksp
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, exitY, BUTTON_WIDTH, BUTTON_HEIGHT);

        if (restartHovered && GamePanel.leftMouse) {
            GamePanel.restartRun();
        } else if (exitHovered && GamePanel.leftMouse) {
            Gdx.app.exit();
        }
    }

    /** Рисует экран победы, результаты и действия игрока. */
    public void draw(Graphics2D g) {
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        int restartY = centerY;
        int exitY = restartY + 88;
        UiTheme.drawPanel(g, centerX, centerY, 340, 420);
        UiTheme.drawTitle(g, "MISSION COMPLETE", centerX, 145, UiTheme.GOLD);
        UiTheme.drawStatCard(g, "TOTAL SCORE", Integer.toString(GamePanel.player.getScore()),
                centerX, 204, 220, 66, UiTheme.GOLD);
        UiTheme.drawCenteredText(g, "BEST SCORE  " + Records.getBestScore(), centerX, 263,
                UiTheme.BODY_FONT, UiTheme.CYAN);
        UiTheme.drawButton(g, "PLAY AGAIN", centerX, restartY, BUTTON_WIDTH, BUTTON_HEIGHT,
                restartHovered, true);
        UiTheme.drawButton(g, "EXIT TO DESKTOP", centerX, exitY, BUTTON_WIDTH, BUTTON_HEIGHT,
                exitHovered, false);
        UiTheme.drawBadge(g, "THANKS FOR PLAYING", centerX, GamePanel.HEIGHT - 74);
    }
}
