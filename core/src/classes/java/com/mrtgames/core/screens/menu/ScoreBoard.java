package com.mrtgames.core.screens.menu;

import com.badlogic.gdx.Input.Keys;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.save.ArcadeScores;
import com.mrtgames.core.save.ArcadeScores.Entry;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.save.Rankings;
import com.mrtgames.core.ui.UiCanvas;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;

/** Автоматическая запись и просмотр рекордов поверх главного меню или итогов забега. */
public final class ScoreBoard {
    private enum Page { CLOSED, TABLE }
    private final ArcadeScores scores;
    private Page page = Page.CLOSED;
    private GameMode mode;
    private List<Entry> rows = List.of();
    private int rank;
    private boolean writeFailed;
    private boolean error;
    private boolean online, loading, queued;
    private int request;
    private int players=1;
    private List<Rankings.Row> remote=List.of();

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
        finish(mode,score,wave,null,true);
    }
    public void finish(GameMode mode,int score,int wave,String resultId,boolean ranked) {
        players=1;
        online=false;
        this.mode = mode;
        rank = 0;
        writeFailed = false;
        Entry entry=new Entry(GameSettings.pilotName(),score,Math.max(1,wave));
        queued=ranked && GameSettings.publishing() && (resultId==null
                ? GameSettings.rankings().enqueue(mode,1,entry)
                : GameSettings.rankings().enqueue(mode,1,entry,resultId));
        try {
            rank = scores.append(mode, entry);
        } catch (IOException e) {
            writeFailed = true;
            System.err.println("Запись рекорда: " + e);
        }
        loadTable();
    }

    public void browse(GameMode mode) {
        players=1;
        online=false;
        queued=false;
        changeMode(mode);
    }

    private void changeMode(GameMode mode) {
        writeFailed = false;
        this.mode = mode;
        rank = 0;
        loadTable();
    }

    private void loadTable() {
        loadTable(true);
    }
    private void loadTable(boolean fullScreen) {
        if(fullScreen) { GamePanel.leftMouse = GamePanel.enter = false; page = Page.TABLE; }
        int ticket=++request;
        loading=online;
        error=false;
        if (online) {
            rows=List.of();
            GameSettings.rankings().top(mode,players,result->{
                if (ticket!=request) return;
                loading=false;
                error=result==null;
                remote=error?List.of():result;
                rows=remote.stream().map(Rankings.Row::entry).toList();
            });
            return;
        }
        try {
            rows = readRows(mode);
            error = false;
        } catch (IOException e) {
            rows = List.of();
            error = true;
            System.err.println("Чтение рекордов: " + e);
        }
    }

    public void prepareDashboard(GameMode initial) {
        if(mode==null) { mode=initial; loadTable(false); }
    }

    /** Компактный вид использует те же фильтры, данные и асинхронный запрос, что полная таблица. */
    public boolean dashboardClick(int x,int y,int width) {
        if(over(x,y+281,width-24,28)) { page=Page.TABLE; return true; }
        if(over(x-width/4,y+48,width/2-12,26) || over(x+width/4,y+48,width/2-12,26)) {
            boolean next=GamePanel.mouseX>x;
            if(next && GameSettings.rankings()==null) return true;
            online=next; loadTable(false); return true;
        }
        if(over(x,y+82,width-24,26)) { mode=mode.next(); loadTable(false); return true; }
        if(online && over(x,y+244,width-24,26)) { players=players%4+1; loadTable(false); return true; }
        return false;
    }

    public void dashboard(UiCanvas g,int x,int y,int width) {
        drawPanel(g,x,y+150,width,310);
        drawFitted(g,tr("scores.title"),x,y+15,BUTTON_FONT,CYAN,width-20);
        drawButton(g,tr("scores.local"),x-width/4,y+48,width/2-12,26,over(x-width/4,y+48,width/2-12,26),!online);
        drawButton(g,tr("scores.online"),x+width/4,y+48,width/2-12,26,over(x+width/4,y+48,width/2-12,26),online);
        GameMode selected=mode==null?GamePanel.getSelectedMode():mode;
        drawButton(g,tr(selected.name().toLowerCase(Locale.ROOT)),x,y+82,width-24,26,over(x,y+82,width-24,26),false);
        for(int i=0;i<Math.min(4,rows.size());i++) {
            var entry=rows.get(i); int row=y+117+i*27;
            drawFitted(g,(i+1)+". "+entry.name(),x-width/5,row,BODY_FONT,i==0?GOLD:TEXT,width/2-12);
            drawFitted(g,Integer.toString(entry.score()),x+width/3,row,BODY_FONT,CYAN,width/4);
        }
        if(rows.isEmpty()) drawFitted(g,tr(loading?"scores.loading":error?"scores.read":"scores.empty"),x,y+158,SMALL_FONT,MUTED,width-20);
        if(online) drawButton(g,players==1?tr("scores.solo"):players+tr("scores.players"),x,y+244,width-24,26,over(x,y+244,width-24,26),false);
        drawButton(g,tr("scores.all"),x,y+281,width-24,28,over(x,y+281,width-24,28),false);
    }

    private void close() {
        request++;
        loading=false;
        page = Page.CLOSED;
        GamePanel.leftMouse = GamePanel.enter = false;
        Sfx.BACK.play();
    }

    public void release(int key) {
        if (page == Page.TABLE) {
            if (key == Keys.ENTER || key == Keys.NUMPAD_ENTER || key == Keys.ESCAPE) close();
            if (key == Keys.LEFT) changeMode(mode.next().next());
            if (key == Keys.RIGHT) changeMode(mode.next());
        }
    }

    private boolean over(int x, int y, int w, int h) {
        return contains(GamePanel.mouseX, GamePanel.mouseY, x, y, w, h);
    }

    public void update() {
        if (!GamePanel.leftMouse) return;
        GamePanel.leftMouse = false;
        if (over(200, 527, 260, 42)) close();
        else if (over(66, 120, 45, 34)) changeMode(mode.next().next());
        else if (over(334, 120, 45, 34)) changeMode(mode.next());
        else if (GameSettings.rankings()!=null && (over(120,158,150,30) || over(280,158,150,30))) {
            boolean next=over(280,158,150,30);
            if (next!=online || (online && !loading) || error) {
                online=next;
                loadTable();
            }
        } else if (online) {
            for (int n=1;n<=4;n++) {
                if (!over(n*80,482,74,28)) continue;
                players=n;
                loadTable();
                break;
            }
        }
    }

    public void draw(UiCanvas g) {
        String difficulty = tr(mode.name().toLowerCase(Locale.ROOT));
        drawPanel(g, 200, 300, 360, 540);
        drawTitle(g, tr("scores.title"), 200, 81, CYAN);
        drawButton(g, "<", 66, 120, 45, 34, over(66,120,45,34), false);
        drawButton(g, ">", 334, 120, 45, 34, over(334,120,45,34), false);
        drawCenteredText(g, difficulty, 200, 126, BUTTON_FONT, GOLD);
        if (GameSettings.rankings()!=null) {
            drawButton(g,tr("scores.local"),120,158,150,30,over(120,158,150,30),!online);
            drawButton(g,tr("scores.online"),280,158,150,30,over(280,158,150,30),online);
        }
        drawCenteredText(g, "#", 54, 195, LABEL_FONT, MUTED);
        drawCenteredText(g, tr(online && players>1 ? "scores.host" : "scores.pilot"), 136, 195, LABEL_FONT, MUTED);
        drawCenteredText(g, tr("wave"), 236, 195, LABEL_FONT, MUTED);
        drawCenteredText(g, tr("score"), 319, 195, LABEL_FONT, MUTED);
        for (int i = 0; i < rows.size(); i++) {
            Entry entry = rows.get(i);
            int y = 221 + i * 26;
            boolean current = online ? remote.get(i).mine() : i + 1 == rank;
            var color = current ? CYAN : i == 0 ? GOLD : TEXT;
            if (current) drawPanel(g, 200, y-5, 328, 24);
            drawCenteredText(g, Integer.toString(i+1), 54, y, BODY_FONT, color);
            drawFitted(g, entry.name(), 136, y, BODY_FONT, color, 127);
            drawFitted(g, Integer.toString(entry.wave()), 236, y, BODY_FONT, color, 62);
            drawFitted(g, Integer.toString(entry.score()), 319, y, BODY_FONT, color, 86);
        }
        if (rows.isEmpty()) drawFitted(g, tr(loading ? "scores.loading" : error ? "scores.read" : "scores.empty"), 200, 297,
                BODY_FONT, error ? DANGER : MUTED, 310);
        if (online) {
            for (int n=1;n<=4;n++) {
                drawButton(g,n==1 ? tr("scores.solo") : n+tr("scores.players"),n*80,482,74,28,
                        over(n*80,482,74,28),players==n);
            }
        }
        if (!online && writeFailed) drawFitted(g, tr("scores.error"), 200, 487, LABEL_FONT, DANGER, 320);
        if (!online && queued) drawFitted(g,tr("scores.queued"),200,470,SMALL_FONT,MUTED,320);
        if (!online && !error && rank > 0) drawFitted(g, rank > 10 ? tr("scores.out") : tr("scores.rank") + " " + rank,
                200, 487, LABEL_FONT, CYAN, 320);
        drawButton(g, tr("back"), 200, 527, 260, 42, over(200,527,260,42), true);
    }
}
