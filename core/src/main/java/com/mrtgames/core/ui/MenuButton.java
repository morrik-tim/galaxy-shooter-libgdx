package com.mrtgames.core.ui;

import com.mrtgames.core.main.GamePanel;

/** Общие границы для отрисовки кнопки и обработки клика. */
public record MenuButton(int x, int y, int width, int height) {
    private boolean hovered() {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, x, y, width, height);
    }

    public boolean clicked() { return GamePanel.leftMouse && hovered(); }

    public void draw(UiCanvas g, String title) {
        UiTheme.drawButton(g, title, x, y, width, height, hovered(), false);
    }
}
