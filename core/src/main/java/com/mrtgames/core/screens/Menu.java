package com.mrtgames.core.screens;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.score.Records;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Graphics2D;

/** Экран паузы со сводкой забега и действиями продолжения, перезапуска и выхода. */
public class Menu {
    private static final int BUTTON_WIDTH = 282;
    private static final int BUTTON_HEIGHT = 52;
    private boolean resumeHovered;
    private boolean restartHovered;
    private boolean exitHovered;

    /** Обрабатывает кнопки паузы и перезапускает забег при выборе соответствующего действия. */
    public void update() {
        int centerX = GamePanel.WIDTH / 2;
        int resumeY = GamePanel.HEIGHT / 2 - 75;
        int restartY = GamePanel.HEIGHT / 2 + 5;
        int exitY = GamePanel.HEIGHT / 2 + 85;
        resumeHovered = GamePanel.enter
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, resumeY, BUTTON_WIDTH, BUTTON_HEIGHT);
        restartHovered = GamePanel.res
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, restartY, BUTTON_WIDTH, BUTTON_HEIGHT);
        exitHovered = GamePanel.bksp
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, exitY, BUTTON_WIDTH, BUTTON_HEIGHT);

        if (resumeHovered && GamePanel.leftMouse) {
            GamePanel.states = GamePanel.STATES.PLAY;
        } else if (restartHovered && GamePanel.leftMouse) {
            GamePanel.restartRun();
        } else if (exitHovered && GamePanel.leftMouse) {
            Gdx.app.exit();
        }
    }

    /** Показывает счёт, волну и кнопки управления паузой. */
    public void draw(Graphics2D g) {
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 360, 460);
        UiTheme.drawTitle(g, "PAUSED", centerX, 122, UiTheme.CYAN);
        UiTheme.drawStatCard(g, "SCORE", Integer.toString(GamePanel.player.getScore()),
                centerX - 76, 165, 136, 58, UiTheme.CYAN);
        UiTheme.drawStatCard(g, "WAVE", Integer.toString(GamePanel.getWaveNumber()),
                centerX + 76, 165, 136, 58, UiTheme.BLUE);
        UiTheme.drawButton(g, "RESUME", centerX, GamePanel.HEIGHT / 2 - 75,
                BUTTON_WIDTH, BUTTON_HEIGHT, resumeHovered, true);
        UiTheme.drawButton(g, "RESTART RUN", centerX, GamePanel.HEIGHT / 2 + 5,
                BUTTON_WIDTH, BUTTON_HEIGHT, restartHovered, false);
        UiTheme.drawButton(g, "EXIT TO DESKTOP", centerX, GamePanel.HEIGHT / 2 + 85,
                BUTTON_WIDTH, BUTTON_HEIGHT, exitHovered, false);
        UiTheme.drawBadge(g, "BEST  " + Records.getBestScore(), centerX, GamePanel.HEIGHT - 91);
    }

}
