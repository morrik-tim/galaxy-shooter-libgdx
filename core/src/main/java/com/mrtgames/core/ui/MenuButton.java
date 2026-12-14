package com.mrtgames.core.ui;

import com.mrtgames.core.main.GamePanel;
import java.awt.Graphics2D;

/** Общие границы для отрисовки кнопки и обработки клика. */
public record MenuButton(int x, int y, int width, int height) {
    private boolean hovered() {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, height);
    }

    public boolean clicked() { return GamePanel.leftMouse && hovered(); }

    public void draw(Graphics2D g, String title) {
        UiTheme.drawButton(g, title, x, y, width, height, hovered(), false);
    }
}
