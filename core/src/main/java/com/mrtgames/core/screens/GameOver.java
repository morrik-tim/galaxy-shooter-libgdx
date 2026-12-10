package com.mrtgames.core.screens;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Graphics2D;

/** Экран поражения с итоговым счётом и действиями нового забега. */
public class GameOver {
    private static final int BUTTON_WIDTH = 270;
    private static final int BUTTON_HEIGHT = 48;
    private static final int RESTART_Y = GamePanel.HEIGHT / 2 + 10;
    private static final int MENU_Y = RESTART_Y + 64;
    private static final int EXIT_Y = MENU_Y + 64;
    private boolean mainMenuHovered;
    private boolean restartHovered;
    private boolean exitHovered;

    /** Обрабатывает перезапуск, возврат в меню или выход после завершения забега. */
    public void update() {
        if (GamePanel.shipReport.openIfClicked(494)) return;
        int centerX = GamePanel.WIDTH / 2;
        restartHovered = GamePanel.enter || GamePanel.res
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, RESTART_Y, BUTTON_WIDTH, BUTTON_HEIGHT);
        mainMenuHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, MENU_Y,
                BUTTON_WIDTH, BUTTON_HEIGHT);
        exitHovered = GamePanel.bksp
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, EXIT_Y, BUTTON_WIDTH, BUTTON_HEIGHT);

        if (restartHovered && GamePanel.leftMouse) {
            GamePanel.restartRun();
        } else if (mainMenuHovered && GamePanel.leftMouse) {
            // Не передаём тот же клик кнопке под курсором в главном меню.
            GamePanel.leftMouse = false;
            GamePanel.states = GamePanel.STATES.MENUDEF;
        } else if (exitHovered && GamePanel.leftMouse) {
            Gdx.app.exit();
        }
    }

    /** Рисует поражение, счёт и три доступные кнопки. */
    public void draw(Graphics2D g) {
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 340, 460);
        UiTheme.drawTitle(g, "GAME OVER", centerX, 145, UiTheme.DANGER);
        UiTheme.drawStatCard(g, "FINAL SCORE", Integer.toString(GamePanel.player.getScore()),
                centerX, 204, 220, 66, UiTheme.DANGER);
        UiTheme.drawCenteredText(g, "BEST SCORE  " + GamePanel.getBestScore(), centerX, 263,
                UiTheme.BODY_FONT, UiTheme.GOLD);
        UiTheme.drawCenteredText(g, "WAVE " + GamePanel.getWaveNumber() + "   ·   LV " + GamePanel.player.progress().level()
                + "   ·   " + GamePanel.player.progress().evolution().label() + "   ·   BOSSES " + GamePanel.player.progress().bosses(),
                centerX, 282, UiTheme.LABEL_FONT, UiTheme.CYAN);
        UiTheme.drawButton(g, "TRY AGAIN", centerX, RESTART_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                restartHovered, true);
        UiTheme.drawButton(g, "MAIN MENU", centerX, MENU_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                mainMenuHovered, false);
        UiTheme.drawButton(g, "EXIT TO DESKTOP", centerX, EXIT_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                exitHovered, false);
        GamePanel.shipReport.drawOpenButton(g, 494);
    }
}
