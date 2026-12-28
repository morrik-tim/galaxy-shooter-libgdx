package com.mrtgames.core.screens.menu;

import com.badlogic.gdx.Input.Keys;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.save.ArcadeScores;
import com.mrtgames.core.save.ArcadeScores.Entry;
import com.mrtgames.core.ui.UiCanvas;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;

/** Ввод имени и просмотр рекордов поверх главного меню или итогов забега. */
public final class ScoreBoard {
    private enum Page { CLOSED, ENTRY, TABLE }
    private final ArcadeScores scores;
    private Page page = Page.CLOSED;
    private GameMode mode;
    private List<Entry> rows = List.of();
    private String name = "";
    private int score, wave, rank;
    private boolean error;

    // Читаем рекорды при загрузке профиля и обновлении таблицы, без доступа к диску в draw().
    private final EnumMap<GameMode, String> best = new EnumMap<>(GameMode.class);

    public ScoreBoard(ArcadeScores scores) {
        this.scores = scores;
        for (GameMode difficulty : GameMode.values()) {
            try {
                readRows(difficulty);
            } catch (IOException e) {
                System.err.println("Чтение рекорда " + difficulty + ": " + e);
            }
        }
    }

    private List<Entry> readRows(GameMode difficulty) throws IOException {
        var entries = scores.top(difficulty);
        best.put(difficulty, entries.isEmpty() ? "—" : Integer.toString(entries.get(0).score()));
        return entries;
    }

    public String bestScore(GameMode difficulty) { return best.getOrDefault(difficulty, "—"); }

    public boolean open() { return page != Page.CLOSED; }

    public void finish(GameMode mode, int score, int wave) {
        this.mode = mode;
        this.score = score;
        this.wave = Math.max(1, wave);
        name = "";
        rank = 0;
        error = false;
        GamePanel.enter = false;
        page = Page.ENTRY;
    }

    public void browse(GameMode mode) {
        this.mode = mode;
        rank = 0;
        loadTable();
    }

    private void loadTable() {
        GamePanel.leftMouse = GamePanel.enter = false;
        page = Page.TABLE;
        try {
            rows = readRows(mode);
            error = false;
        } catch (IOException e) {
            rows = List.of();
            error = true;
            System.err.println("Чтение рекордов: " + e);
        }
    }

    public void type(char c) {
        if (page == Page.ENTRY && name.length() < 12 && ArcadeScores.allowed(c)) name += c;
    }

    private void submit() {
        if (page != Page.ENTRY) return;
        String pilot = name.isBlank() ? tr("scores.guest") : name.strip();
        try {
            rank = scores.append(mode, new Entry(pilot, score, wave));
            loadTable();
            Sfx.CLICK.play();
        } catch (IOException e) {
            error = true;
            System.err.println("Запись рекорда: " + e);
        }
    }

    private void close() {
        page = Page.CLOSED;
        GamePanel.leftMouse = GamePanel.enter = false;
        Sfx.BACK.play();
    }

    public void release(int key) {
        if (page == Page.ENTRY) {
            if (key == Keys.BACKSPACE && !name.isEmpty()) name = name.substring(0, name.length()-1);
            if (key == Keys.ENTER || key == Keys.NUMPAD_ENTER) submit();
            if (key == Keys.ESCAPE && error) close();
        } else if (page == Page.TABLE) {
            if (key == Keys.ENTER || key == Keys.NUMPAD_ENTER || key == Keys.ESCAPE) close();
            if (key == Keys.LEFT) browse(mode.next().next());
            if (key == Keys.RIGHT) browse(mode.next());
        }
    }

    private boolean over(int x, int y, int w, int h) {
        return contains(GamePanel.mouseX, GamePanel.mouseY, x, y, w, h);
    }

    public void update() {
        if (!GamePanel.leftMouse) return;
        GamePanel.leftMouse = false;
        if (page == Page.ENTRY) {
            if (over(200, 393, 260, 46)) submit();
            else if (error && over(200, 446, 260, 34)) close();
        } else if (over(200, 527, 260, 42)) close();
        else if (over(66, 120, 45, 34)) browse(mode.next().next());
        else if (over(334, 120, 45, 34)) browse(mode.next());
    }

    public void draw(UiCanvas g) {
        String difficulty = tr(mode.name().toLowerCase(Locale.ROOT));
        if (page == Page.ENTRY) {
            drawPanel(g, 200, 300, 348, 384);
            drawTitle(g, tr("game_over"), 200, 160, DANGER);
            drawBadge(g, difficulty + "  ·  " + tr("wave") + " " + wave, 200, 189);
            drawCenteredText(g, tr("score") + "  " + score, 200, 241, VALUE_FONT, GOLD);
            drawCenteredText(g, tr("scores.name"), 200, 280, LABEL_FONT, MUTED);
            drawPanel(g, 200, 310, 260, 42);
            drawFitted(g, name + "_", 200, 317, BUTTON_FONT, CYAN, 242);
            drawFitted(g, tr(error ? "scores.error" : "scores.hint"), 200, 352, LABEL_FONT,
                    error ? DANGER : MUTED, 314);
            drawButton(g, tr("scores.save"), 200, 393, 260, 46, over(200,393,260,46), true);
            if (error) drawButton(g, tr("back"), 200, 446, 260, 34, over(200,446,260,34), false);
            return;
        }
        drawPanel(g, 200, 300, 360, 540);
        drawTitle(g, tr("scores.title"), 200, 81, CYAN);
        drawButton(g, "<", 66, 120, 45, 34, over(66,120,45,34), false);
        drawButton(g, ">", 334, 120, 45, 34, over(334,120,45,34), false);
        drawCenteredText(g, difficulty, 200, 126, BUTTON_FONT, GOLD);
        drawCenteredText(g, "#", 54, 166, LABEL_FONT, MUTED);
        drawCenteredText(g, tr("scores.pilot"), 136, 166, LABEL_FONT, MUTED);
        drawCenteredText(g, tr("wave"), 236, 166, LABEL_FONT, MUTED);
        drawCenteredText(g, tr("score"), 319, 166, LABEL_FONT, MUTED);
        for (int i = 0; i < rows.size(); i++) {
            Entry entry = rows.get(i);
            int y = 196 + i * 29;
            boolean current = i + 1 == rank;
            var color = current ? CYAN : i == 0 ? GOLD : TEXT;
            if (current) drawPanel(g, 200, y-5, 328, 27);
            drawCenteredText(g, Integer.toString(i+1), 54, y, BODY_FONT, color);
            drawFitted(g, entry.name(), 136, y, BODY_FONT, color, 127);
            drawFitted(g, Integer.toString(entry.wave()), 236, y, BODY_FONT, color, 62);
            drawFitted(g, Integer.toString(entry.score()), 319, y, BODY_FONT, color, 86);
        }
        if (rows.isEmpty()) drawFitted(g, tr(error ? "scores.read" : "scores.empty"), 200, 297,
                BODY_FONT, error ? DANGER : MUTED, 310);
        if (!error && rank > 0) drawFitted(g, rank > 10 ? tr("scores.out") : tr("scores.rank") + " " + rank,
                200, 487, LABEL_FONT, CYAN, 320);
        drawButton(g, tr("back"), 200, 527, 260, 42, over(200,527,260,42), true);
    }
}
