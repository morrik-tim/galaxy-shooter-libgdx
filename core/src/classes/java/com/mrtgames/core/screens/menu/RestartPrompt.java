package com.mrtgames.core.screens.menu;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;


/** Подтверждение замены забега доступно только отдельным кликом. */
public final class RestartPrompt {
    private static final int CENTER = GamePanel.WIDTH / 2;
    private static final int CANCEL = 307, CONFIRM = 369, WIDTH = 264, HEIGHT = 46;

    private RestartPrompt() {}

    public static boolean overCancel() { return over(CANCEL); }
    public static boolean overConfirm() { return over(CONFIRM); }

    private static boolean over(int y) {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, CENTER, y, WIDTH, HEIGHT);
    }

    public static void draw(UiCanvas g) {
        UiTheme.drawPanel(g, CENTER, 300, 348, 268);
        UiTheme.drawTitle(g, tr("new_run"), CENTER, 218, UiTheme.CYAN);
        UiTheme.drawCenteredText(g, tr("current_progress_will_be_lost"), CENTER, 254,
                UiTheme.SMALL_FONT, UiTheme.GOLD);
        UiTheme.drawButton(g, tr("cancel"), CENTER, CANCEL, WIDTH, HEIGHT, overCancel(), true);
        UiTheme.drawButton(g, tr("start_over"), CENTER, CONFIRM, WIDTH, HEIGHT, overConfirm(), false);
    }
}
