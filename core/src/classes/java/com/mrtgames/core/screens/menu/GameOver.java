package com.mrtgames.core.screens.menu;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.ui.UiLayout;


/** Экран поражения с итоговым счётом и действиями нового забега. */
public class GameOver {
    private static final int BUTTON_WIDTH = 270;
    private static final int BUTTON_HEIGHT = 48;
    private static final int[] ACTION_ROWS = UiLayout.stack(286, 462, 3, BUTTON_HEIGHT, 16);
    private static final int RESTART_Y = ACTION_ROWS[0];
    private static final int MENU_Y = ACTION_ROWS[1];
    private static final int EXIT_Y = ACTION_ROWS[2];
    private boolean mainMenuHovered;
    private boolean restartHovered;
    private boolean exitHovered;

    /** Обрабатывает перезапуск, возврат в меню или выход после завершения забега. */
    public void update() {
        if (GamePanel.scores.open()) { GamePanel.scores.update(); return; }
        if (GamePanel.shipReport.openIfClicked(494)) return;
        int centerX = GamePanel.WIDTH / 2;
        restartHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, RESTART_Y, BUTTON_WIDTH, BUTTON_HEIGHT);
        mainMenuHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, MENU_Y,
                BUTTON_WIDTH, BUTTON_HEIGHT);
        exitHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, EXIT_Y, BUTTON_WIDTH, BUTTON_HEIGHT);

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
    public void draw(UiCanvas g) {
        if (GamePanel.scores.open()) { GamePanel.scores.draw(g); return; }
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 340, 460);
        UiTheme.drawTitle(g, tr("game_over"), centerX, 145, UiTheme.DANGER);
        UiTheme.drawStatCard(g, tr("final_score"), Integer.toString(GamePanel.player.getScore()),
                centerX, 198, 220, 66, UiTheme.DANGER);
        UiTheme.drawCenteredText(g, tr("best_score") + "  " + GamePanel.getBestScore(), centerX, 253,
                UiTheme.BODY_FONT, UiTheme.GOLD);
        UiTheme.drawCenteredText(g, tr("wave") + " " + GamePanel.getWaveNumber() + "   " + tr("lv") + " " + GamePanel.player.progress().level()
                + "   ·   " + GamePanel.player.progress().evolution().label() + "   " + tr("bosses") + " " + GamePanel.player.progress().bosses(),
                centerX, 273, UiTheme.LABEL_FONT, UiTheme.CYAN);
        UiTheme.drawButton(g, tr("try_again"), centerX, RESTART_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                restartHovered, true);
        UiTheme.drawButton(g, tr("main_menu"), centerX, MENU_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                mainMenuHovered, false);
        UiTheme.drawButton(g, tr("exit_to_desktop"), centerX, EXIT_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                exitHovered, false);
        GamePanel.shipReport.drawOpenButton(g, 494);
    }
}
