package com.mrtgames.core.screens.menu;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.screens.settings.GameSettings;


/** Экран паузы со сводкой забега, возвратом в главное меню, перезапуском и выходом. */
public class Menu {
    private static final int BUTTON_WIDTH = 282;
    private static final int BUTTON_HEIGHT = 40;
    private static MenuButton SETTINGS = new MenuButton(200, 276, BUTTON_WIDTH, BUTTON_HEIGHT);
    private static int spread() {
        return com.mrtgames.core.ui.UiLayout.wide() ? Math.min(240,com.mrtgames.core.ui.UiLayout.availableWidth()/4) : 0;
    }
    private static void layout() {
        SETTINGS=new MenuButton(200+spread(),276,BUTTON_WIDTH,BUTTON_HEIGHT);
    }
    // Верхняя строка отделена от настроек; нижние строки идут с гарантированным gap.
    private static final int[] ACTION_ROWS = {226, 326, 376, 426};
    private boolean resumeHovered;
    private boolean restartHovered;
    private boolean mainMenuHovered;
    private boolean exitHovered;

    /** Обрабатывает кнопки паузы и возврат в главное меню, сохраняя контрольную точку. */
    public void update() {
        layout();
        if (GameSettings.open) { GameSettings.updatePaused(); return; }
        if (SETTINGS.clicked()) {
            GameSettings.open = true;
            GamePanel.enter = GamePanel.leftMouse = false;
            Sfx.CLICK.play();
            return;
        }
        if (GamePanel.shipReport.openIfClicked(493)) return;
        int centerX = GamePanel.WIDTH / 2+spread();
        int resumeY = ACTION_ROWS[0];
        int restartY = ACTION_ROWS[1];
        int mainMenuY = ACTION_ROWS[2];
        int exitY = ACTION_ROWS[3];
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
        layout();
        if (GameSettings.open) { GameSettings.drawPaused(g); return; }
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, spread()>0?Math.min(1040,com.mrtgames.core.ui.UiLayout.availableWidth()-48):360, 510);
        UiTheme.drawTitle(g, tr("paused"), centerX, 110, UiTheme.CYAN);
        UiTheme.drawCenteredText(g, tr("best") + "  " + GamePanel.getBestScore(), centerX, 131, UiTheme.SMALL_FONT, UiTheme.GOLD);
        UiTheme.drawStatCard(g, tr("score"), Integer.toString(GamePanel.player.getScore()),
                centerX-spread() - 76, spread()>0?300:172, 136, 58, UiTheme.CYAN);
        UiTheme.drawStatCard(g, tr("wave"), Integer.toString(GamePanel.getWaveNumber()),
                centerX-spread() + 76, spread()>0?300:172, 136, 58, UiTheme.BLUE);
        centerX+=spread();
        SETTINGS.draw(g,tr("settings"));
        UiTheme.drawButton(g, tr("resume"), centerX, ACTION_ROWS[0],
                BUTTON_WIDTH, BUTTON_HEIGHT, resumeHovered, true);
        UiTheme.drawButton(g, tr("restart_run"), centerX, ACTION_ROWS[1],
                BUTTON_WIDTH, BUTTON_HEIGHT, restartHovered, false);
        UiTheme.drawButton(g, tr("main_menu"), centerX, ACTION_ROWS[2],
                BUTTON_WIDTH, BUTTON_HEIGHT, mainMenuHovered, false);
        UiTheme.drawButton(g, tr("exit_to_desktop"), centerX, ACTION_ROWS[3],
                BUTTON_WIDTH, BUTTON_HEIGHT, exitHovered, false);
        GamePanel.shipReport.drawOpenButton(g, 493);
    }

}
