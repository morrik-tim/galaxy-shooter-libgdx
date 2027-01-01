package com.mrtgames.core.screens.settings;

import com.mrtgames.core.coop.BuildInfo;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.save.PilotCareer;
import com.mrtgames.core.ui.*;
import java.io.IOException;
import static com.mrtgames.core.ui.Lang.tr;

/** Просмотр локальной истории профиля, без сетевого запроса в render. */
final class CareerScreen {
    static boolean open;
    private static GameMode mode=GameMode.NORMAL;
    private static boolean team=true;
    private static PilotCareer.Totals totals;
    private static boolean error;
    private static long rating;
    private static final MenuButton MODE=new MenuButton(115,150,160,32);
    private static final MenuButton TEAM=new MenuButton(285,150,160,32);
    private static final MenuButton BACK=new MenuButton(200,535,180,32);
    static void show() { open=true; reload(); }
    private static void reload() {
        try {
            totals=new PilotCareer(GameSettings.pilotId()).totals(BuildInfo.CHANNEL,mode,team);
            rating=new PilotCareer(GameSettings.pilotId()).rating(BuildInfo.CHANNEL,mode,team);
            error=false;
        } catch (IOException e) { totals=null; error=true; }
    }
    static void update() {
        if (MODE.clicked()) { mode=mode.next(); reload(); }
        if (TEAM.clicked()) { team=!team; reload(); }
        if (BACK.clicked()) open=false;
    }
    static void draw(UiCanvas g) {
        UiTheme.drawPanel(g,200,300,UiLayout.wide()?620:380,550);
        UiTheme.drawTitle(g,tr("career.title"),200,80,UiTheme.CYAN);
        UiTheme.drawFitted(g,GameSettings.pilotName()+" · "+BuildInfo.DISPLAY_VERSION,200,112,UiTheme.SMALL_FONT,UiTheme.MUTED,350);
        MODE.draw(g,tr(mode.name().toLowerCase(java.util.Locale.ROOT)));
        TEAM.draw(g,tr(team?"career.team":"career.solo"));
        if (error) UiTheme.drawFitted(g,tr("career.error"),200,290,UiTheme.BODY_FONT,UiTheme.DANGER,340);
        else if (totals!=null) {
            String[] keys={"runs","score","kills","bosses","deaths","rescues","wave","time"};
            long[] values={totals.runs(),totals.score(),totals.kills(),totals.bosses(),totals.deaths(),totals.rescues(),totals.wave(),totals.ticks()/3600};
            int gap=UiLayout.wide()?145:90, width=UiLayout.wide()?260:164;
            for (int i=0;i<8;i++) UiTheme.drawStatCard(g,tr("career."+keys[i]),Long.toString(values[i]),
                    200+(i%2==0?-gap:gap),220+(i/2)*74,width,60,UiTheme.CYAN);
            UiTheme.drawFitted(g,tr("career.rank."+com.mrtgames.core.save.CareerRating.rank(rating))+" · "+rating,
                    200,493,UiTheme.BODY_FONT,UiTheme.CYAN,340);
        }
        BACK.draw(g,tr("back"));
    }
}
