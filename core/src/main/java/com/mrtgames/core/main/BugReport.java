package com.mrtgames.core.main;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.ui.UiTheme;
import java.io.IOException;
import java.nio.file.Path;

/** Кадр читается с GPU один раз по запросу игрока. Сеть для создания ZIP не нужна. */
final class BugReport {
    private static final MenuButton SAVE = new MenuButton(200, 378, 284, 40);
    private static final MenuButton ISSUE = new MenuButton(200, 428, 284, 40);
    private static final MenuButton BACK = new MenuButton(200, 520, 158, 36);
    private static final String URL = "https://github.com/morrik-tim/galaxy-shooter-libgdx/issues/new"
            + "?title=Bug%20in%20Galaxy%20Shooter%20" + GameVersion.VERSION
            + "&body=Steps%20to%20reproduce%3A%0A%0AExpected%3A%0A%0AActual%3A%0A%0AOptional%3A%20attach%20reviewed%20ZIP.";
    private final String snapshot = Diagnostics.snapshot();
    private final Pixmap pixels;
    private final Texture preview;
    private Path saved;
    private String status = "LOCAL ONLY   /   NOTHING SENT";

    BugReport() {
        pixels = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        try {
            preview = new Texture(pixels);
            preview.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        } catch (RuntimeException error) {
            pixels.dispose();
            throw error;
        }
    }

    boolean update() {
        if (BACK.clicked()) return false;
        try {
            if (SAVE.clicked()) {
                if (saved == null) {
                    saved = Diagnostics.archive(snapshot, pixels);
                    status = "SAVED IN REPORTS   /   ATTACH MANUALLY";
                } else {
                    java.awt.Desktop.getDesktop().open(saved.getParent().toFile());
                }
            }
            if (ISSUE.clicked() && !Gdx.net.openURI(URL)) status = "BROWSER UNAVAILABLE";
        } catch (IOException | RuntimeException error) {
            status = saved == null ? "ACTION FAILED" : "CHECK THE REPORTS FOLDER";
        }
        return true;
    }

    void draw(SpriteBatch batch, UiCanvas ui) {
        UiTheme.drawPanel(ui, 200, 300, 360, 540);
        UiTheme.drawTitle(ui, "BUG REPORT", 200, 85, UiTheme.CYAN);
        float scale = Math.min(300f / pixels.getWidth(), 170f / pixels.getHeight());
        float w = pixels.getWidth() * scale, h = pixels.getHeight() * scale;
        batch.setColor(1, 1, 1, 1);
        batch.draw(preview, 200 - w / 2, 195 - h / 2, w, h);
        UiTheme.drawCenteredText(ui, "GAME FRAME + SYSTEM AND RUN INFO", 200, 306, UiTheme.LABEL_FONT, UiTheme.TEXT);
        UiTheme.drawCenteredText(ui, "NO SAVE FILES OR ACCOUNT DATA", 200, 329, UiTheme.LABEL_FONT, UiTheme.MUTED);
        SAVE.draw(ui, saved == null ? "SAVE ZIP" : "OPEN REPORTS FOLDER");
        ISSUE.draw(ui, "OPEN GITHUB DRAFT");
        UiTheme.drawCenteredText(ui, status, 200, 476, UiTheme.LABEL_FONT, UiTheme.CYAN);
        BACK.draw(ui, "BACK");
    }

    void dispose() {
        preview.dispose();
        pixels.dispose();
    }
}
