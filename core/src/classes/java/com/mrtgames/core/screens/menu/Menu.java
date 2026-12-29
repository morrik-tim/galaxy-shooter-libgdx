package com.mrtgames.core.screens.menu;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;


/** Экран паузы со сводкой забега, возвратом в главное меню, перезапуском и выходом. */
public class Menu {
    private static final int BUTTON_WIDTH = 282;
    private static final int BUTTON_HEIGHT = 48;
    private boolean resumeHovered;
    private boolean restartHovered;
    private boolean mainMenuHovered;
    private boolean exitHovered;

    /** Обрабатывает кнопки паузы и возврат в главное меню, сохраняя контрольную точку. */
    public void update() {
        if (GamePanel.shipReport.openIfClicked(493)) return;
        int centerX = GamePanel.WIDTH / 2;
        int resumeY = GamePanel.HEIGHT / 2 - 63;
        int restartY = GamePanel.HEIGHT / 2 + 1;
        int mainMenuY = GamePanel.HEIGHT / 2 + 65;
        int exitY = GamePanel.HEIGHT / 2 + 129;
        resumeHovered = GamePanel.enter
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, resumeY, BUTTON_WIDTH, BUTTON_HEIGHT);
        restartHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, restartY, BUTTON_WIDTH, BUTTON_HEIGHT);
        mainMenuHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                mainMenuY, BUTTON_WIDTH, BUTTON_HEIGHT);
        exitHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, exitY, BUTTON_WIDTH, BUTTON_HEIGHT);

        Sfx.hover(resumeHovered ? 1 : restartHovered ? 2 : mainMenuHovered ? 3 : exitHovered ? 4 : 0);
        if (resumeHovered && GamePanel.leftMouse) {
            GamePanel.states = GamePanel.STATES.PLAY;
        } else if (restartHovered && GamePanel.leftMouse) {
            GamePanel.requestRestart();
        } else if (mainMenuHovered && GamePanel.leftMouse) {
            GamePanel.states = GamePanel.STATES.MENUDEF;
        } else if (exitHovered && GamePanel.leftMouse) {
            Gdx.app.exit();
        }
    }

    /** Показывает счёт, волну и кнопки управления паузой. */
    public void draw(UiCanvas g) {
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, 360, 460);
        UiTheme.drawTitle(g, tr("paused"), centerX, 110, UiTheme.CYAN);
        UiTheme.drawCenteredText(g, tr("best") + "  " + GamePanel.getBestScore(), centerX, 131, UiTheme.SMALL_FONT, UiTheme.GOLD);
        UiTheme.drawStatCard(g, tr("score"), Integer.toString(GamePanel.player.getScore()),
                centerX - 76, 172, 136, 58, UiTheme.CYAN);
        UiTheme.drawStatCard(g, tr("wave"), Integer.toString(GamePanel.getWaveNumber()),
                centerX + 76, 172, 136, 58, UiTheme.BLUE);
        UiTheme.drawButton(g, tr("resume"), centerX, GamePanel.HEIGHT / 2 - 63,
                BUTTON_WIDTH, BUTTON_HEIGHT, resumeHovered, true);
        UiTheme.drawButton(g, tr("restart_run"), centerX, GamePanel.HEIGHT / 2 + 1,
                BUTTON_WIDTH, BUTTON_HEIGHT, restartHovered, false);
        UiTheme.drawButton(g, tr("main_menu"), centerX, GamePanel.HEIGHT / 2 + 65,
                BUTTON_WIDTH, BUTTON_HEIGHT, mainMenuHovered, false);
        UiTheme.drawButton(g, tr("exit_to_desktop"), centerX, GamePanel.HEIGHT / 2 + 129,
                BUTTON_WIDTH, BUTTON_HEIGHT, exitHovered, false);
        GamePanel.shipReport.drawOpenButton(g, 493);
    }

}
