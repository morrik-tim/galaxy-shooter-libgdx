package com.mrtgames.core.screens.menu;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.coop.GameVersion;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.ui.UiLayout;

import java.awt.Color;

/** Стартовый экран игры с рекордом, управлением и кнопками запуска. */
public class MainMenu {
    private static int buttonWidth() { return UiLayout.wide() ? Math.min(260,dashboardSpread()-24) : 260; }
    private static int dashboardSpread() { return Math.min(360,(UiLayout.availableWidth()-64)/3); }
    private static int dashboardWidth() { return dashboardSpread()-20; }
    private static int profileY() { return UiLayout.wide()?152:182; }
    private static int scoreWidth() { return (buttonWidth()-12)/2; }
    private static int scoreOffset() { return (buttonWidth()+12)/4; }
    private static final int BUTTON_HEIGHT = 56;
    private static final int SAVED_BUTTON_HEIGHT = 46;
    private static final int MODE_BUTTON_HEIGHT = 32;
    private static final int MODE_CENTER_Y = 246;
    private static final int CONTROLS_CENTER_Y = 284;
    private static final int CHECKPOINT_DESCRIPTION_Y = 319;
    private static final int[] SAVED_ROWS = UiLayout.stack(330, 488, 3, SAVED_BUTTON_HEIGHT, 8);
    private static final int CONTINUE_BUTTON_Y = SAVED_ROWS[0];
    private static final int NEW_GAME_BUTTON_Y = SAVED_ROWS[1];
    private static final int EXIT_Y = 512;
    private static int coopY() { return GamePanel.getSavedProgress()==null?424:SAVED_ROWS[2]; }
    private static final int[] FRESH_ROWS = UiLayout.stack(342, 478, 2, BUTTON_HEIGHT, 24);
    public static boolean coopRequested;
    /** Кооператив входит в текущую Lab-сборку и доступен без JVM-флага. */
    private static boolean coopEnabled() { return true; }
    private static boolean coopHovered() {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, GamePanel.WIDTH / 2, coopY(), buttonWidth(), 36);
    }
    private boolean startHovered;
    private boolean continueHovered;
    private boolean newGameHovered;
    private boolean exitHovered;
    private boolean controlsHovered;
    private boolean modeHovered;

    /** Обрабатывает наведение, запуск игры и выход из главного меню. */
    public void update() {
        if (GamePanel.scores.open()) { GamePanel.scores.update(); return; }
        if (Controls.open) { Controls.update(); return; }
        if (GameSettings.open) { GameSettings.update(); return; }
        com.mrtgames.core.screens.settings.CareerScreen.refreshDashboard(GamePanel.getSelectedMode());
        GamePanel.scores.prepareDashboard(GamePanel.getSelectedMode());
        if(UiLayout.wide() && GamePanel.leftMouse &&
                (GamePanel.scores.dashboardClick(200-dashboardSpread(),120,dashboardWidth())
                || com.mrtgames.core.screens.settings.CareerScreen.dashboardClick(200+dashboardSpread(),120,dashboardWidth()))) {
            GamePanel.leftMouse=false; return;
        }
        int centerX = GamePanel.WIDTH / 2;
        int startY = FRESH_ROWS[0];
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        boolean hasCheckpoint = checkpoint != null;
        boolean mouseClicked = GamePanel.leftMouse;

        modeHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                MODE_CENTER_Y, buttonWidth(), MODE_BUTTON_HEIGHT);
        controlsHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                CONTROLS_CENTER_Y, buttonWidth(), MODE_BUTTON_HEIGHT);
        startHovered = GamePanel.profileReady() && !hasCheckpoint && (GamePanel.enter
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, startY, buttonWidth(), BUTTON_HEIGHT));
        continueHovered = hasCheckpoint
                && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, CONTINUE_BUTTON_Y, buttonWidth(), SAVED_BUTTON_HEIGHT);
        newGameHovered = hasCheckpoint
                && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, NEW_GAME_BUTTON_Y, buttonWidth(), SAVED_BUTTON_HEIGHT);
        exitHovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX,
                        EXIT_Y, buttonWidth(), 32);

        Sfx.hover(modeHovered ? 1 : controlsHovered ? 2 : startHovered || continueHovered ? 3
                : newGameHovered ? 4 : exitHovered ? 5 : 0);
        if (mouseClicked && coopEnabled() && coopHovered()) {
            GamePanel.leftMouse = false;
            coopRequested = true;
            return;
        }
        if(mouseClicked && UiTheme.contains(GamePanel.mouseX,GamePanel.mouseY,200-scoreOffset(),profileY(),scoreWidth(),36)) {
            GameSettings.showCareerFromMenu(); GamePanel.leftMouse=false;
        } else if (mouseClicked && UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, 200+scoreOffset(), profileY(), scoreWidth(), 36)) {
            GamePanel.scores.browse(GamePanel.getSelectedMode());
        } else if (modeHovered && mouseClicked) {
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
        if (GamePanel.scores.open()) { GamePanel.scores.draw(g); return; }
        if (Controls.open) { Controls.draw(g); return; }
        if (GameSettings.open) { GameSettings.draw(g); return; }
        int centerX = GamePanel.WIDTH / 2;
        int centerY = GamePanel.HEIGHT / 2;
        UiTheme.drawPanel(g, centerX, centerY, UiLayout.wide() ? UiLayout.availableWidth()-32 : 380, UiLayout.wide()?570:480);
        UiTheme.drawTitle(g, tr("galaxy_shooter"), centerX, UiLayout.wide()?65:115, UiTheme.CYAN);
        UiTheme.drawBadge(g, tr("version") + " " + GameVersion.displayVersion(), centerX, UiLayout.wide()?94:142);
        if(UiLayout.wide()) {
            GamePanel.scores.dashboard(g,200-dashboardSpread(),120,dashboardWidth());
            com.mrtgames.core.screens.settings.CareerScreen.dashboard(g,200+dashboardSpread(),120,dashboardWidth());
        }
        GameMode selectedMode = GamePanel.getSelectedMode();
        String difficulty = tr(selectedMode.name().toLowerCase(java.util.Locale.ROOT));
        UiTheme.drawButton(g,tr("career.title"),200-scoreOffset(),profileY(),scoreWidth(),36,
                UiTheme.contains(GamePanel.mouseX,GamePanel.mouseY,200-scoreOffset(),profileY(),scoreWidth(),36),false);
        UiTheme.drawFitted(g,tr("best")+" · "+difficulty+" · "+GamePanel.scores.bestScore(selectedMode),200,UiLayout.wide()?204:222,UiTheme.LABEL_FONT,UiTheme.GOLD,buttonWidth());
        UiTheme.drawButton(g, tr("scores.title"), 200+scoreOffset(), profileY(), scoreWidth(), 36,
                UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, 200+scoreOffset(), profileY(), scoreWidth(), 36), false);
        UiTheme.drawButton(g, tr("mode") + " " + difficulty, centerX, MODE_CENTER_Y,
                buttonWidth(), MODE_BUTTON_HEIGHT, modeHovered, false);
        UiTheme.drawButton(g, tr("settings"),
                centerX, CONTROLS_CENTER_Y, buttonWidth(), MODE_BUTTON_HEIGHT, controlsHovered, false);
        ProgressSave.Checkpoint checkpoint = GamePanel.getSavedProgress();
        if (checkpoint == null) {
            UiTheme.drawButton(g, GamePanel.profileReady() ? tr("start_game") : GamePanel.profileMessage(), centerX, FRESH_ROWS[0], buttonWidth(), BUTTON_HEIGHT,
                    startHovered, true);

        } else {
            UiTheme.drawCenteredText(g, tr("checkpoint_wave") + " " + checkpoint.waveNumber()
                    + " · " + tr(checkpoint.gameMode().name().toLowerCase(java.util.Locale.ROOT)), centerX, CHECKPOINT_DESCRIPTION_Y,
                    UiTheme.SMALL_FONT, UiTheme.CYAN);
            UiTheme.drawButton(g, tr("continue_wave") + " " + checkpoint.waveNumber(), centerX, CONTINUE_BUTTON_Y,
                    buttonWidth(), SAVED_BUTTON_HEIGHT, continueHovered, true);
            UiTheme.drawButton(g, tr("new_game"), centerX, NEW_GAME_BUTTON_Y,
                    buttonWidth(), SAVED_BUTTON_HEIGHT, newGameHovered, false);

        }
        UiTheme.drawButton(g,tr("exit"),centerX,EXIT_Y,buttonWidth(),32,exitHovered,false);
        if (coopEnabled()) {
            UiTheme.drawButton(g, tr("coop.online"), centerX, coopY(), buttonWidth(), 36, coopHovered(), false);
        } else {
            UiTheme.drawCenteredText(g, tr("mouse_aim_settings_for_controls"), centerX, 512,
                    UiTheme.SMALL_FONT, UiTheme.MUTED);
        }
        UiTheme.drawCenteredText(g, tr("developed_by_marat"), centerX, GamePanel.HEIGHT - 47,
                UiTheme.SMALL_FONT, new Color(205, 220, 237));
        UiTheme.drawCenteredText(g, tr("music_credit"), centerX, GamePanel.HEIGHT - 31,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
    }
}
