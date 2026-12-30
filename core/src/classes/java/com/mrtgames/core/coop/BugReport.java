package com.mrtgames.core.coop;

import static com.mrtgames.core.ui.Lang.tr;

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
    private static final MenuButton AUTO = new MenuButton(200, 493, 300, 32);
    private static final MenuButton BACK = new MenuButton(200, 544, 158, 32);
    private static final String URL = "https://github.com/morrik-tim/galaxy-shooter-libgdx/issues/new"
            + "?title=Bug%20in%20Galaxy%20Shooter%20" + GameVersion.VERSION
            + "&body=Steps%20to%20reproduce%3A%0A%0AExpected%3A%0A%0AActual%3A%0A%0AOptional%3A%20attach%20reviewed%20ZIP.";
    private final String snapshot = Diagnostics.snapshot();
    private final Pixmap pixels;
    private final Texture preview;
    private Path saved;
    private String status = tr("bugreport.local_only_nothing_sent");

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
        if (AUTO.clicked()) {
            Diagnostics.automatic=!Diagnostics.automatic;
            Gdx.app.getPreferences(com.mrtgames.core.screens.settings.DisplaySettings.PROFILE)
                    .putBoolean("automaticReports",Diagnostics.automatic).flush();
            return true;
        }
        try {
            if (SAVE.clicked()) {
                if (saved == null) {
                    saved = Diagnostics.archive(snapshot, pixels);
                    status = tr("bugreport.saved_in_reports_attach_manually");
                } else {
                    java.awt.Desktop.getDesktop().open(saved.getParent().toFile());
                }
            }
            if (ISSUE.clicked() && !Gdx.net.openURI(URL)) status = tr("bugreport.browser_unavailable");
        } catch (IOException | RuntimeException error) {
            status = saved == null ? tr("bugreport.action_failed") : tr("bugreport.check_the_reports_folder");
        }
        return true;
    }

    void draw(SpriteBatch batch, UiCanvas ui) {
        UiTheme.drawPanel(ui, 200, 300, 360, 540);
        UiTheme.drawTitle(ui, tr("bugreport.bug_report"), 200, 85, UiTheme.CYAN);
        float scale = Math.min(300f / pixels.getWidth(), 170f / pixels.getHeight());
        float w = pixels.getWidth() * scale, h = pixels.getHeight() * scale;
        batch.setColor(1, 1, 1, 1);
        batch.draw(preview, 200 - w / 2, 195 - h / 2, w, h);
        UiTheme.drawCenteredText(ui, tr("bugreport.game_frame_system_and_run_info"), 200, 306, UiTheme.LABEL_FONT, UiTheme.TEXT);
        UiTheme.drawCenteredText(ui, tr("bugreport.no_save_files_or_account_data"), 200, 329, UiTheme.LABEL_FONT, UiTheme.MUTED);
        SAVE.draw(ui, saved == null ? tr("bugreport.save_zip") : tr("bugreport.open_reports_folder"));
        ISSUE.draw(ui, tr("bugreport.open_github_draft"));
        UiTheme.drawFitted(ui, status, 200, 467, UiTheme.LABEL_FONT, UiTheme.CYAN,320);
        AUTO.draw(ui,tr(Diagnostics.automatic?"reports.on":"reports.off"));
        UiTheme.drawFitted(ui,tr("reports.notice"),200,522,UiTheme.SMALL_FONT,UiTheme.MUTED,325);
        BACK.draw(ui, tr("bugreport.back"));
    }

    void dispose() {
        preview.dispose();
        pixels.dispose();
    }
}
