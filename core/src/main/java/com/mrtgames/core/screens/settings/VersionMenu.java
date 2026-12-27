package com.mrtgames.core.screens.settings;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GameVersion;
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
        message = "CHECKING GITHUB...";
        if (source == null) { message = "DESKTOP LAUNCHER REQUIRED"; return; }
        CompletableFuture.supplyAsync(() -> {
            try { return source.releases(experimental); }
            catch (Exception e) { throw new java.util.concurrent.CompletionException(e); }
        }).whenComplete((list, error) -> Gdx.app.postRunnable(() -> {
            if (request != id) return;
            if (error != null) { message = "GITHUB OFFLINE / REOPEN TO RETRY"; return; }
            builds = list;
            message = builds.isEmpty() ? "NO COMPATIBLE RELEASES" : "";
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
            catch (RuntimeException e) { message = "CANNOT SWITCH / CHECK SAVE FOLDER"; }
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
                    message = "INSTALL FAILED / CURRENT BUILD KEPT";
                });
            }
        });
    }

    private static void line(UiCanvas g, int y, String text) {
        UiTheme.drawCenteredText(g, text, 200, y, UiTheme.LABEL_FONT, UiTheme.MUTED);
    }

    static void draw(UiCanvas g) {
        UiTheme.drawPanel(g, 200, 300, 366, 540);
        UiTheme.drawTitle(g, "VERSIONS", 200, 84, UiTheme.CYAN);
        line(g, 111, "CURRENT BUILD   /   " + GameVersion.VERSION + (lab() ? " LAB" : ""));
        if (!confirm) CHANNEL.draw(g, browsingLab ? "CHANNEL: EXPERIMENTAL" : "CHANNEL: STABLE");
        else line(g, 153, source.installed() ? "GAME WILL CLOSE AND RESTART" : "OPENS WINDOWS SETUP / LAB UNCHANGED");
        line(g, 194, confirm ? (source.installed() ? "SAVE BACKUP BEFORE INSTALL" : "MAY REPLACE YOUR INSTALLED GAME") : "SWITCH CHANNEL   /   SEPARATE SAVES");
        if (!builds.isEmpty()) {
            var build = builds.get(index);
            line(g, 247, (build.experimental() ? "PRE-RELEASE" : "RELEASE") + "   /   " + (index + 1) + " OF " + builds.size());
            if (!confirm) { PREV.draw(g, "<"); NEXT.draw(g, ">"); }
            UiTheme.drawCenteredText(g, build.version(), 200, 300, UiTheme.VALUE_FONT, UiTheme.GOLD);
            line(g, 345, "OLDER BUILDS MAY NOT READ NEW SAVES");
            if (!busy) APPLY.draw(g, confirm ? "CONFIRM INSTALL" : source.installed() ? "INSTALL VERSION" : "WINDOWS SETUP");
            else line(g, 420, "DOWNLOADING   " + percent + "%");
        }
        if (!message.isEmpty()) line(g, 376, message);
        if (!busy) BACK.draw(g, confirm ? "CANCEL" : "BACK");
    }
}
