package com.mrtgames.core.main;

import com.badlogic.gdx.Gdx;

/** Передаёт старым игровым классам запрос на изменение заголовка окна LibGDX. */
public final class Game {
    private Game() {
    }

    public static void setTitle(String title) {
        // Проверка нужна, потому что старые классы могут вызвать метод до создания окна LibGDX.
        if (Gdx.graphics != null) Gdx.graphics.setTitle(title);
    }
}
