package com.mrtgames.core.screens.settings;

import com.mrtgames.core.coop.BuildInfo;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.save.PilotCareer;
import com.mrtgames.core.ui.*;
import java.io.IOException;
import static com.mrtgames.core.ui.Lang.tr;

/** Просмотр локальной истории профиля, без сетевого запроса в render. */
public final class CareerScreen {
    static boolean open;
    private static GameMode mode=GameMode.NORMAL;
    private static boolean team=true;
    private static PilotCareer.Totals totals;
    private static boolean error;
    private static long rating;
    private static double[] axes;
    private static final String[] readings=new String[6];
    private static int view,page;
    private static java.util.List<PilotCareer.Entry> history=java.util.List.of();
    private static final MenuButton PREVIOUS=new MenuButton(100,464,80,24);
    private static final MenuButton NEXT=new MenuButton(300,464,80,24);
    private static final MenuButton VIEW=new MenuButton(200,185,240,24);
    private static final MenuButton MODE=new MenuButton(115,150,160,32);
    private static final MenuButton TEAM=new MenuButton(285,150,160,32);
    private static final MenuButton BACK=new MenuButton(200,535,180,32);
    static void show() { open=true; reload(); }
    private static void reload() {
        try {
            totals=new PilotCareer(GameSettings.pilotId()).totals(BuildInfo.CHANNEL,mode,team);
            rating=new PilotCareer(GameSettings.pilotId()).rating(BuildInfo.CHANNEL,mode,team);
            history=new PilotCareer(GameSettings.pilotId()).history(BuildInfo.CHANNEL,mode,team);
            page=Math.min(page,Math.max(0,(history.size()-1)/4));
            prepareRadar();
            error=false;
        } catch (IOException e) { totals=null; error=true; }
    }
    static void update() {
        if(VIEW.clicked()) view=(view+1)%3;
        if(view==2 && PREVIOUS.clicked()) page=Math.max(0,page-1);
        if(view==2 && NEXT.clicked()) page=Math.min(Math.max(0,(history.size()-1)/4),page+1);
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
        VIEW.draw(g,tr(view==0?"career.radar":view==1?"career.history":"career.statistics"));
        if (error) UiTheme.drawFitted(g,tr("career.error"),200,290,UiTheme.BODY_FONT,UiTheme.DANGER,340);
        else if (totals!=null) {
            String[] keys={"runs","score","kills","bosses","deaths","rescues","wave","time"};
            long[] values={totals.runs(),totals.score(),totals.kills(),totals.bosses(),totals.deaths(),totals.rescues(),totals.wave(),totals.ticks()/3600};
            int gap=UiLayout.wide()?145:90, width=UiLayout.wide()?260:164;
            if(view==1) drawRadar(g);
            else if(view==2) drawHistory(g);
            else for (int i=0;i<8;i++) UiTheme.drawStatCard(g,tr("career."+keys[i]),Long.toString(values[i]),
                    200+(i%2==0?-gap:gap),235+(i/2)*70,width,56,UiTheme.CYAN);
            UiTheme.drawFitted(g,tr("career.rank."+com.mrtgames.core.save.CareerRating.rank(rating))+" · "+rating,
                    200,493,UiTheme.BODY_FONT,UiTheme.CYAN,340);
            long remaining=com.mrtgames.core.save.CareerRating.toNextRank(rating);
            UiTheme.drawFitted(g,remaining==0?tr("career.maxRank"):tr("career.nextRank")+" "+remaining,
                    200,510,UiTheme.LABEL_FONT,UiTheme.MUTED,340);
        }
        BACK.draw(g,tr("back"));
    }

    private static void drawHistory(UiCanvas g) {
        if(history.isEmpty()) UiTheme.drawFitted(g,tr("career.empty"),200,300,UiTheme.BODY_FONT,UiTheme.MUTED,340);
        for(int i=0;i<4 && page*4+i<history.size();i++) {
            var entry=history.get(page*4+i); var result=entry.result(); int y=230+i*60;
            UiTheme.drawStatCard(g,tr("career.status."+entry.status())+" · "+result.runId().substring(0,8),
                    tr("wave")+" "+result.wave()+" · "+tr("score")+" "+result.score(),200,y,350,54,
                    entry.status().equals("completed")?UiTheme.CYAN:UiTheme.GOLD);
        }
        PREVIOUS.draw(g,"‹"); NEXT.draw(g,"›");
        UiTheme.drawFitted(g,(page+1)+" / "+Math.max(1,(history.size()+3)/4),200,464,UiTheme.SMALL_FONT,UiTheme.MUTED,100);
    }

    private static void drawRadar(UiCanvas g) {
        drawRadar(g,200,340,84,147,125,100);
        if(totals.ticks()<7200) UiTheme.drawFitted(g,tr("career.insufficient"),200,475,UiTheme.SMALL_FONT,UiTheme.MUTED,340);
    }
    private static void drawRadar(UiCanvas g,int cx,int cy,int radius,int labelX,int labelY,int labelWidth) {
        String[] labels={"attack","bosses","rescues","survival","wave","efficiency"};
        renderAxes(g,cx,cy,radius,labelX,labelY,labelWidth,labels);
    }
    private static void prepareRadar() {
        axes=com.mrtgames.core.save.CareerRating.radar(totals,team);
        double minutes=Math.max(1,totals.ticks())/3600.0;
        double[] raw={totals.kills()/minutes,totals.bosses()*10/minutes,totals.rescues()*10/minutes,
                minutes/(totals.deaths()+1.0),totals.wave(),totals.score()/minutes};
        for(int i=0;i<6;i++) readings[i]=String.format(java.util.Locale.ROOT,"%.1f",raw[i]);
    }
    private record RadarFill(int radius,java.util.List<Double> axes) {}
    private static final java.awt.Color RADAR_FILL=new java.awt.Color(
            UiTheme.CYAN.getRed(),UiTheme.CYAN.getGreen(),UiTheme.CYAN.getBlue(),64);

    /** Заливка фактических значений; отсутствующие оси не выдаём за нулевой показатель. */
    private static void fillRadar(UiCanvas g,int cx,int cy,int radius) {
        if(radius<=0 || axes==null || java.util.Arrays.stream(axes).noneMatch(Double::isFinite)) return;
        var key=new RadarFill(radius,java.util.Arrays.stream(axes).boxed().toList());
        int center=radius+1;
        g.preview(key,cx,cy,center*2,graphics -> {
            var path=new java.awt.geom.Path2D.Double();
            for(int i=0;i<6;i++) {
                int next=(i+1)%6;
                if(!Double.isFinite(axes[i]) || !Double.isFinite(axes[next])) continue;
                double a=-Math.PI/2+i*Math.PI/3,b=a+Math.PI/3;
                path.moveTo(center,center);
                path.lineTo(center+(int)(Math.cos(a)*radius*axes[i]),center+(int)(Math.sin(a)*radius*axes[i]));
                path.lineTo(center+(int)(Math.cos(b)*radius*axes[next]),center+(int)(Math.sin(b)*radius*axes[next]));
                path.closePath();
            }
            graphics.setColor(RADAR_FILL);
            graphics.fill(path);
        });
    }
    private static void renderAxes(UiCanvas g,int cx,int cy,int radius,int labelX,int labelY,int labelWidth,String[] labels) {
        fillRadar(g,cx,cy,radius);
        for(int ring=1;ring<=3;ring++) for(int i=0;i<6;i++) {
            double a=-Math.PI/2+i*Math.PI/3,b=a+Math.PI/3;
            g.setColor(UiTheme.MUTED);
            g.drawLine(cx+(int)(Math.cos(a)*radius*ring/3),cy+(int)(Math.sin(a)*radius*ring/3),
                    cx+(int)(Math.cos(b)*radius*ring/3),cy+(int)(Math.sin(b)*radius*ring/3));
            if(ring!=3) continue;
            g.drawLine(cx,cy,cx+(int)(Math.cos(a)*radius),cy+(int)(Math.sin(a)*radius));
            if(!Double.isNaN(axes[i]) && !Double.isNaN(axes[(i+1)%6])) {
                g.setColor(UiTheme.CYAN);
                g.drawLine(cx+(int)(Math.cos(a)*radius*axes[i]),cy+(int)(Math.sin(a)*radius*axes[i]),
                        cx+(int)(Math.cos(b)*radius*axes[(i+1)%6]),cy+(int)(Math.sin(b)*radius*axes[(i+1)%6]));
            }
            String value=Double.isNaN(axes[i])?"—":Math.round(axes[i]*100)+"%";
            UiTheme.drawFitted(g,tr("career.axis."+labels[i])+(labelWidth<90?"":" "+value),
                    cx+(int)(Math.cos(a)*labelX),cy+(int)(Math.sin(a)*labelY),UiTheme.SMALL_FONT,UiTheme.CYAN,labelWidth);
            if(labelWidth<90 || !Double.isNaN(axes[i])) UiTheme.drawFitted(g,
                    labelWidth<90?value:readings[i]+" "+tr("career.unit."+i),
                    cx+(int)(Math.cos(a)*labelX),cy+(int)(Math.sin(a)*labelY)+13,UiTheme.LABEL_FONT,UiTheme.MUTED,labelWidth);
        }
    }
    private static long refreshed;
    public static void refreshDashboard(GameMode selected) {
        long now=System.nanoTime();
        if(refreshed==0 || selected!=mode || now-refreshed>5_000_000_000L) {
            mode=selected; reload(); refreshed=now;
        }
    }
    public static void dashboard(UiCanvas g,int x,int y,int width) {
        UiTheme.drawPanel(g,x,y+150,width,310);
        UiTheme.drawFitted(g,tr("career.title"),x,y+15,UiTheme.BUTTON_FONT,UiTheme.CYAN,width-20);
        UiTheme.drawButton(g,GameSettings.pilotName()+" · "+tr(team?"career.team":"career.solo"),x,y+38,width-24,24,
                UiTheme.contains(com.mrtgames.core.coop.GamePanel.mouseX,com.mrtgames.core.coop.GamePanel.mouseY,x,y+38,width-24,24),false);
        if(totals!=null && !error) {
            int radius=Math.min(54,(width-164)/2), labels=(int)((width-80)/1.733);
            drawRadar(g,x,y+145,radius,labels,74,72);
            UiTheme.drawFitted(g,tr("career.rank."+com.mrtgames.core.save.CareerRating.rank(rating))+" · "+rating,
                    x,y+250,UiTheme.BODY_FONT,UiTheme.GOLD,width-20);
        } else if(error) UiTheme.drawFitted(g,tr("career.error"),x,y+150,UiTheme.SMALL_FONT,UiTheme.MUTED,width-20);
        UiTheme.drawButton(g,tr("career.open"),x,y+281,width-24,28,
                UiTheme.contains(com.mrtgames.core.coop.GamePanel.mouseX,com.mrtgames.core.coop.GamePanel.mouseY,x,y+281,width-24,28),false);
    }
    public static boolean dashboardClick(int x,int y,int width) {
        var mx=com.mrtgames.core.coop.GamePanel.mouseX; var my=com.mrtgames.core.coop.GamePanel.mouseY;
        if(UiTheme.contains(mx,my,x,y+281,width-24,28)) { GameSettings.showCareerFromMenu(); return true; }
        if(UiTheme.contains(mx,my,x,y+38,width-24,24)) { team=!team; reload(); return true; }
        return false;
    }
}
