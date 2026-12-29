package com.mrtgames.core.screens.settings;

import static com.mrtgames.core.ui.Lang.tr;
import com.badlogic.gdx.Gdx;
import com.mrtgames.core.coop.GameVersion;
import com.mrtgames.core.ui.MenuButton;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.ui.UiTheme;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

/** Сеть и установка работают вне игрового потока. Номер запроса защищает от запоздалых ответов. */
public final class VersionMenu {
    public interface Source {
        List<Build> releases(boolean experimental) throws Exception;
        boolean installed();
    }
    public interface Install { void start(IntConsumer progress) throws Exception; }
    public record Build(String version, boolean experimental, Install install) {}
    private static final MenuButton CHANNEL = new MenuButton(200, 149, 290, 40);
    private static final MenuButton PREV = new MenuButton(77, 291, 46, 38);
    private static final MenuButton NEXT = new MenuButton(323, 291, 46, 38);
    private static final MenuButton APPLY = new MenuButton(200, 417, 290, 42);
    private static final MenuButton BACK = new MenuButton(200, 513, 240, 38);
    static boolean open;
    private static Source source;
    private static Runnable switchChannel;
    private static boolean confirm, busy;
    private static int request, index;
    private static List<Build> builds = List.of();
    private static String message;
    private static volatile int percent;

    private VersionMenu() {}
    public static void configure(Source backend) { source = backend; }
    static boolean available() { return source != null; }
    public static void onSwitch(Runnable handler) { switchChannel = handler; }
    private static boolean lab() { return Boolean.getBoolean("galaxy.experimental"); }

    private static boolean browsingLab;

    static void show() { browse(lab()); }

    private static void browse(boolean experimental) {
        browsingLab = experimental;
        open = true;
        confirm = false;
        index = 0;
        builds = List.of();
        int id = ++request;
        message = "checking_github";
        if (source == null) { message = "desktop_launcher_required"; return; }
        CompletableFuture.supplyAsync(() -> {
            try { return source.releases(experimental); }
            catch (Exception e) { throw new java.util.concurrent.CompletionException(e); }
        }).whenComplete((list, error) -> Gdx.app.postRunnable(() -> {
            if (request != id) return;
            if (error != null) { message = "github_offline_reopen_to_retry"; return; }
            builds = list;
            message = builds.isEmpty() ? "no_compatible_releases" : "";
        }));
    }

    static boolean back() {
        if (!open) return false;
        if (busy) return true;
        if (confirm) confirm = false;
        else { open = false; request++; }
        return true;
    }

    static void update() {
        if (busy) return;
        if (BACK.clicked()) { back(); return; }
        if (!confirm && CHANNEL.clicked()) {
            try {
                // Просмотр другой ветки не должен открывать её профиль в старой версии игры.
                if (source != null && source.installed()) browse(!browsingLab);
                else { switchChannel.run(); show(); }
            }

            catch (RuntimeException e) { message = "cannot_switch_check_save_folder"; }

            return;
        }
        if (builds.isEmpty()) return;
        if (!confirm && PREV.clicked()) index = Math.floorMod(index - 1, builds.size());
        if (!confirm && NEXT.clicked()) index = (index + 1) % builds.size();
        if (!APPLY.clicked()) return;
        var build = builds.get(index);
        if (!confirm) { confirm = true; return; }
        busy = true;
        percent = 0;
        CompletableFuture.runAsync(() -> {
            try {
                build.install().start(n -> percent = n);
                Gdx.app.postRunnable(() -> Gdx.app.exit());
            } catch (Exception e) {
                System.err.println("Установка версии: " + e);
                Gdx.app.postRunnable(() -> {
                    busy = confirm = false;
                    message = "install_failed_current_build_kept";
                });
            }
        });
    }

    private static void line(UiCanvas g, int y, String text) {
        UiTheme.drawCenteredText(g, text, 200, y, UiTheme.LABEL_FONT, UiTheme.MUTED);
    }

    static void draw(UiCanvas g) {
        UiTheme.drawPanel(g, 200, 300, 366, 540);

        UiTheme.drawTitle(g, tr("versions"), 200, 84, UiTheme.CYAN);
        line(g, 111, tr("current_build") + "   " + GameVersion.VERSION + (lab() ? " LAB" : ""));
        if (!confirm) CHANNEL.draw(g, browsingLab ? tr("channel_experimental") : tr("channel_stable"));
        else line(g, 153, source.installed() ? tr("game_will_close_and_restart") : tr("opens_windows_setup_lab_unchanged"));
        line(g, 194, confirm ? (source.installed() ? tr("save_backup_before_install") : tr("may_replace_your_installed_game")) : tr("switch_channel_separate_saves"));

        if (!builds.isEmpty()) {
            var build = builds.get(index);
            line(g, 247, (build.experimental() ? tr("pre_release") : tr("release")) + "   /   " + (index + 1) + " " + tr("of") + " " + builds.size());
            if (!confirm) { PREV.draw(g, "<"); NEXT.draw(g, ">"); }
            UiTheme.drawCenteredText(g, build.version(), 200, 300, UiTheme.VALUE_FONT, UiTheme.GOLD);
            line(g, 345, tr("older_builds_may_not_read_new_saves"));
            if (!busy) APPLY.draw(g, confirm ? tr("confirm_install") : source.installed() ? tr("install_version") : tr("windows_setup"));
            else line(g, 420, tr("downloading") + "   " + percent + "%");
        }
        if (!message.isEmpty()) line(g, 376, tr(message));
        if (!busy) BACK.draw(g, confirm ? tr("cancel") : tr("back"));
    }
}
