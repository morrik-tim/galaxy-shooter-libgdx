package com.mrtgames.core.screens;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GameVersion;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.score.Records;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Color;
import java.awt.Graphics2D;

/** Стартовый экран игры с рекордом, управлением и кнопками запуска. */
public class MenuDef {
    private static final int BUTTON_WIDTH = 260;
    private static final int BUTTON_HEIGHT = 56;
    private boolean startHovered;
    private boolean exitHovered;

    /** Обрабатывает наведение, запуск игры и выход из главного меню. */
    public void update() {
        int centerX = GamePanel.WIDTH / 2;
        int startY = GamePanel.HEIGHT / 2;
        int exitY = startY + 90;
        startHovered = GamePanel.enter
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, startY, BUTTON_WIDTH, BUTTON_HEIGHT);
        exitHovered = GamePanel.bksp
                || UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, centerX, exitY, BUTTON_WIDTH, BUTTON_HEIGHT);

        if (startHovered && GamePanel.leftMouse) {
            GamePanel.states = GamePanel.STATES.PLAY;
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
        UiTheme.drawButton(g, "START GAME", centerX, centerY, BUTTON_WIDTH, BUTTON_HEIGHT,
                startHovered, true);
        UiTheme.drawButton(g, "EXIT", centerX, centerY + 90, BUTTON_WIDTH, BUTTON_HEIGHT,
                exitHovered, false);
        UiTheme.drawCenteredText(g, "WASD / ARROWS   ·   SPACE TO FIRE", centerX, 470,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, "DEVELOPED BY MARAT", centerX, GamePanel.HEIGHT - 43,
                UiTheme.SMALL_FONT, new Color(205, 220, 237));
        UiTheme.drawCenteredText(g, "MUSIC  ·  ZARINA NUGMANOVA", centerX, GamePanel.HEIGHT - 22,
                UiTheme.SMALL_FONT, UiTheme.MUTED);
    }
}
