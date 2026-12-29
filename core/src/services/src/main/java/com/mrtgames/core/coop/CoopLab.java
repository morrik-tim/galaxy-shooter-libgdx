package com.mrtgames.core.coop;

import com.mrtgames.core.spawning.WaveEvent;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.rendering.PilotHud;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.PilotArt;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;
import static com.mrtgames.core.coop.CoopBattle.*;

/** Сцена одна для ведущего и гостей. Только ведущий выполняет такты боя. */
public final class CoopLab {
    static final Color[] COLORS={new Color(0x54defb),new Color(0xffaf42),new Color(0x79f697),new Color(0xe48cff)};
    private final int[] category=new int[4], offers=new int[3], changes=new int[9];
    private int round, waveTime, delay, runId;
    private WaveEvent event=WaveEvent.NONE;
    private final byte[] sounds=new byte[CUES.length];
    private boolean haveSounds,storm;
    private boolean missileDown;
    private FitViewport view;
    private int top,bottom;
    private double[] shotViews=new double[128];
    private int shotCount,rayCount;
    private double[] rays=new double[80];
    private final Vector2 cursor=new Vector2();
    private final CoopRoom room;
    private final boolean host;
    private final GalaxyShooterGame game;
    private final PilotArt[] hulls={new PilotArt(),new PilotArt(),new PilotArt(),new PilotArt()};
    private final PilotHud[] pilots={new PilotHud(),new PilotHud(),new PilotHud(),new PilotHud()};
    private final GameFrame.Impact impact=new GameFrame.Impact();
    private final GameRenderer renderer=new GameRenderer();
    private final int[] hp=new int[4], votes=new int[4], x=new int[4], y=new int[4];
    private boolean pauseHover;
    private float switchPulse;
    private final java.awt.Graphics2D metrics=new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB).createGraphics();
    private final java.util.Map<Long,Track> tracks=new java.util.HashMap<>();
    private long drawCount;
    private static final class Track {
        long seen;
        Enemy enemy;
        com.mrtgames.core.effects.Explosion wreck;
        double x,y,angle,fromX,fromY,fromAngle;
        int tick;
        float age,interval;
    }

    private Track track(int kind,int id,double x,double y,double angle) {
        long key=((long)kind<<32)|(id&0xffffffffL);
        var t=tracks.computeIfAbsent(key,k->new Track());
        if (host || phase!=PLAY || t.seen==0 || Math.hypot(x-t.x,y-t.y)>90) {
            t.interval=0;
        } else if (t.tick!=tick) {
            t.fromX=t.x; t.fromY=t.y; t.fromAngle=t.angle;
            t.age=0;
            t.interval=Math.min(.08f,(tick-t.tick)/60f);
        }
        t.age+=Gdx.graphics.getDeltaTime();
        double mix=t.interval<=0?1:Math.min(1,t.age/t.interval);
        t.x=t.fromX+(x-t.fromX)*mix;
        t.y=t.fromY+(y-t.fromY)*mix;
        t.angle=t.fromAngle+Math.IEEEremainder(angle-t.fromAngle,360)*mix;
        t.tick=tick; t.seen=drawCount;
        return t;
    }

    private CoopBattle battle;
    private ByteBuffer frame;
    private float elapsed, missilePulse;
    private int phase, wave, score, tick, selection, ready;
    private boolean exit, waitForRelease;
    private final java.util.Random frost=new java.util.Random();

    CoopLab(CoopRoom room,boolean host,GalaxyShooterGame game) {
        this.room=room;
        this.host=host;
        this.game=game;
    }

    void create() {
        GamePanel.resizeArena(1280,720);
        if (host) {
            try { battle=new CoopBattle(room.mode); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }

    void startMatch() { waitForRelease=true; }
    void resize(int w,int h) {
        if (w<=0 || h<=0) return;
        // Геометрия боя одинакова для всех. Высоту приборов выбирает каждый клиент.
        int extra=Math.max(0,Math.min(96,Math.round(1273f*h/w)-742));
        top=82+extra/2;
        bottom=60+extra-extra/2;
        view=game.resizeMatch(w,h,top,bottom);
    }
    boolean finished() { return exit || room.error!=null; }
    void dispose() { game.aimCursor(false); Sfx.stopEngine(); metrics.dispose(); if (battle!=null) battle.close(); }

    private boolean pressed(int code) { return Gdx.input.isKeyJustPressed(code); }
    private int key(Controls action,int mask) { return action.held(true)?mask:0; }

    void render() {
        view.unproject(cursor.set(Gdx.input.getX(),Gdx.input.getY()));
        cursor.y-=top-56;
        if (pressed(Input.Keys.ESCAPE)) {
            if (!host || phase==OVER) { exit=true; return; }
            battle.pause();
        }
        pauseHover=host && phase==PLAY && contains((int)cursor.x,(int)cursor.y,1249,656+bottom/2,32,32);
        if (host && (pressed(Input.Keys.P) || pauseHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT))) battle.pause();
        if (phase==PLAY && pressed(Input.Keys.F)) switchPulse=.11f;
        else switchPulse-=Gdx.graphics.getDeltaTime();
        boolean left=Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        if (!left) waitForRelease=false;
        if (phase!=PLAY) waitForRelease=true;
        int keys=key(Controls.UP,1)|key(Controls.LEFT,2)|key(Controls.DOWN,4)|key(Controls.RIGHT,8)
                |(Controls.worldRelative()?32:0)|key(Controls.BOOST,64);
        if (!pauseHover && !waitForRelease && Controls.FIRE.held(true)) keys|=16;
        boolean missile=Controls.MISSILE.held(true);
        if (phase==PLAY && missile && !missileDown) missilePulse=.11f;
        else missilePulse-=Gdx.graphics.getDeltaTime();
        missileDown=missile;
        room.controls=phase==LEVEL ? new CoopRoom.Input(ready,1280,round)
                : new CoopRoom.Input(keys,missilePulse>0?1278:switchPulse>0?1277:Math.max(0,Math.min(1273,(int)cursor.x)),Math.max(0,Math.min(600,(int)cursor.y-56)));
        float delta=Math.min(.1f,Gdx.graphics.getDeltaTime());
        if (host) {
            elapsed+=delta;
            while (elapsed>=1f/60) { battle.step(room); elapsed-=1f/60; }
            if (battle.linked()) {
                try { room.frame=battle.snapshot(); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            }
        }
        byte[] data=room.frame;
        if (data.length<HEADER || (data.length-HEADER)%12!=0) return;
        frame=ByteBuffer.wrap(data);
        if (frame.getInt()!=1273 || frame.getShort(134)!=VERSION+room.mode.ordinal()) return;
        wave=frame.getInt();
        score=frame.getInt();
        for (int i=0;i<4;i++) hp[i]=frame.getInt();
        room.readNames(frame);
        tick=frame.getInt();
        int next=frame.get();
        if (phase!=next) {
            selection=ready=0;
            waitForRelease=true;
            (next==LEVEL?Sfx.UPGRADE:next==OVER?Sfx.DEFEAT:next==PAUSE?Sfx.PAUSE:Sfx.RESUME).play();
            phase=next;
        }
        room.friendly=frame.get()!=0;
        for (int i=0;i<4;i++) votes[i]=frame.get();
        frame.getShort();
        for (var pilot:pilots) pilot.read(frame);
        waveTime=frame.getInt();
        delay=frame.getInt();
        int eventId=frame.getInt();
        if (eventId<0 || eventId>=WaveEvent.values().length) return;
        event=WaveEvent.values()[eventId];
        for (int i=0;i<4;i++) {
            float power=(frame.get()&255)/255f;
            if (i==room.slot && phase==PLAY) Sfx.engine(power,delta);
        }
        if (phase!=PLAY) Sfx.stopEngine();
        for (int i=0;i<CUES.length;i++) {
            byte seq=frame.get();
            if (!host && haveSounds && sounds[i]!=seq) CUES[i].play();
            sounds[i]=seq;
        }
        haveSounds=true;
        storm=frame.get()!=0;
        int run=frame.getShort()&65535;
        if (runId!=run) {
            runId=run;
            tracks.clear();
            missilePulse=switchPulse=0;
            waitForRelease=true;
        }
        int token=frame.getInt();
        if (round!=token) { selection=ready=0; round=token; }
        for (int i=0;i<4;i++) {
            category[i]=frame.getShort();
            for (int k=0;k<3;k++) {
                int item=frame.getShort()&65535;
                if (i==room.slot) offers[k]=item;
            }
            for (int k=0;k<9;k++) {
                int stat=frame.getShort();
                if (i==room.slot) changes[k]=stat;
            }
        }
        game.aimCursor(phase==PLAY && hp[room.slot]>0 && !pauseHover);
        game.drawArena(phase==PLAY?delta:0,top,bottom,impact,this::scene,this::hud);
    }

    private void scene(ShipAtlas atlas) {
        impact.update(-1L);
        drawCount++;
        shotCount=rayCount=0;
        double scale=view.getScreenWidth()/1273.0;
        metrics.setTransform(java.awt.geom.AffineTransform.getScaleInstance(scale,scale));
        while (frame.remaining()>=12) {
            int kind=frame.get()&255;
            double px=frame.getShort()/16.0, py=frame.getShort()/16.0;
            int r=frame.get()&255;
            int a=frame.getShort(), b=frame.getShort(), c=frame.getShort();
            if (kind==6 || kind==8) {
                var t=track(kind,(b<<16)|(c&65535),px,py,a);
                px=t.x; py=t.y; a=(int)Math.round(t.angle);
            }
            var fx=atlas.effects().at(px,py,1,0,1);
            if (kind<4) {
                if (frame.remaining()<PilotArt.BYTES) break;
                var t=track(kind,kind,px,py,a/64.0);
                x[kind]=(int)Math.round(t.x);
                y[kind]=(int)Math.round(t.y)+56;
                long elapsedHit=hulls[kind].draw(frame,atlas,COLORS[kind],t.x,t.y,t.angle,hp[kind]/(double)Math.max(1,b),tick*16666667L);
                if (kind==room.slot && phase==PLAY) impact.update(elapsedHit);
                if (kind==room.slot) fx.at(t.x,t.y,1,0,1).ring(r*1.8,1.3,COLORS[kind],.7);
            } else if (kind==4) {
                int tier=b>>4;
                int length=Enemy.VIEW_BYTES+(tier==0?0:24);
                if (frame.remaining()<length || tier<0 || tier>3) break;
                int pos=frame.position();
                var t=track(kind,frame.getInt(pos),px,py,frame.getShort(pos+14)/64.0);
                if (t.enemy==null) t.enemy=Enemy.visual(frame,a,b&15,tier,wave);
                if (t.enemy==null || (t.enemy.boss()!=null)!=(tier>0)) break;
                t.enemy.drawView(frame,metrics,atlas,t.x,t.y,r,t.angle);
            } else if (kind==7 && a>=1 && a<=PowerUp.TYPE_MISSILE) {
                new PowerUp(a,px,py).submit(atlas,null);
            } else if (kind==11) {
                com.mrtgames.core.effects.PickupEffect.drawRemote(atlas,px,py,(b<<16)|(c&65535),
                        Math.max(0,Math.min(1,a/1000.0)));
            } else if (kind==10) {
                if (rayCount==rays.length) rays=java.util.Arrays.copyOf(rays,rayCount*2);
                rays[rayCount++]=px; rays[rayCount++]=py; rays[rayCount++]=Math.toRadians(a);
                rays[rayCount++]=Math.max(0,Math.min(1,b*.01)); rays[rayCount++]=c;
            } else if (kind==9) {
                int id=(b<<16)|(c&65535);
                var t=a<0?null:tracks.get((4L<<32)|(id&0xffffffffL));
                if (t!=null && t.enemy!=null) {
                    t.seen=drawCount;
                    if (t.wreck==null) {
                        t.wreck=t.enemy.breakup();
                    }
                    while (t.wreck.age()<Math.min(53,a)) t.wreck.update();
                    t.wreck.submit(atlas,metrics);
                } else if (a<0 && a>=-128) {
                    var ring=new com.mrtgames.core.effects.Explosion(px,py,r+2*(a+1),c);
                    for (int i=0;i<-1-a;i++) ring.update();
                    ring.submit(atlas,metrics);
                } else {
                    fx.ring(r,2.2,GOLD,.82);
                }
            } else if (kind==6) {
                game.queueShot(px,py,a,r/8.0,(b&65535)>>>12);
            } else if (kind==8) {
                if (shotCount==shotViews.length) shotViews=java.util.Arrays.copyOf(shotViews,2*shotCount);
                shotViews[shotCount++]=px; shotViews[shotCount++]=py;
                shotViews[shotCount++]=Math.cos(Math.toRadians(a))*r/16;
                shotViews[shotCount++]=Math.sin(Math.toRadians(a))*r/16;
            }
        }
        tracks.values().removeIf(t->t.seen!=drawCount);
    }

    private boolean button(UiCanvas g,String label,int cy,boolean chosen) {
        boolean hover=contains((int)cursor.x,(int)cursor.y,636,cy,360,44);
        drawButton(g,label,636,cy,360,44,hover,chosen);
        return hover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
    }

    private boolean card(UiCanvas g,int index) {
        int value=offers[index],cy=211+78*index;
        boolean hover=contains((int)cursor.x,(int)cursor.y,636,cy,486,72);
        boolean chosen=selection==index+1;
        String title,detail,stats;
        if (category[room.slot]==2) {
            var hulls=Evolution.Hull.values();
            if (value>=hulls.length) return false;
            var hull=hulls[value];
            title=Lang.name(hull);
            detail=tr("bonus."+hull.name());
            stats=tr("cost."+hull.name());
        } else {
            var items=Loadout.Part.values();
            int rank=value>>8;
            if ((value&255)>=items.length || rank<1 || rank>Loadout.MAX_RANK) return false;
            var part=items[value&255];
            title=new Loadout.Module(part,rank).label();
            detail=Lang.name(part.rarity)+" · "+Lang.name(part.set)+" · "+tr("slot."+part.slot.name());
            int n=3*index;
            stats=String.format(java.util.Locale.ROOT,tr("dmg_d_pp_load_1f_kg_thrust_1f_pp"),
                    changes[n],changes[n+1]/10.0,changes[n+2]/10.0);
        }
        drawButton(g,"",636,cy,486,72,hover,chosen);
        drawFitted(g,(index+1)+"   "+title,636,cy-11,BUTTON_FONT,chosen?Color.BLACK:TEXT,464);
        drawFitted(g,detail,636,cy+8,LABEL_FONT,chosen?Color.BLACK:CYAN,464);
        drawFitted(g,stats,636,cy+26,LABEL_FONT,chosen?Color.BLACK:MUTED,464);
        return hover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
    }

    private void hud(UiCanvas g) {
        renderer.renderHudBackdrop(g,top,bottom);
        renderer.renderSquad(g,1273,top,pilots,room.names,COLORS,wave,room.mode.hasLimitedAmmo());
        int watched=room.slot;
        if (hp[watched]<=0) for (int i=0;i<4;i++) if (hp[i]>0) { watched=i; break; }
        String pilot=(watched==room.slot?"":tr("coop.watch")+" · ")+room.names[watched];
        int offset=top+600+bottom/2-686;
        g.translate(0,offset);
        pilots[watched].drawPersonal(g,1273,pilot,COLORS[watched],host,pauseHover);
        g.translate(impact.x,top-offset+impact.y);
        g.beginLabels(top,bottom);
        for (var t:tracks.values()) {
            if (t.enemy!=null && t.wreck==null && t.enemy.hasLabels())
                GameRenderer.drawEnemyLabels(g,t.enemy);
        }
        for (int k=0;k<rayCount;k+=5)
            GameRenderer.drawRay(g,(int)rays[k],(int)rays[k+1],rays[k+2],rays[k+3],rays[k+4]==1);
        for (int k=0;k<shotCount;k+=4)
            GameRenderer.drawEnemyShot(g,shotViews[k],shotViews[k+1],shotViews[k+2],shotViews[k+3]);
        g.endLabels();
        g.translate(0,-56);
        for (int i=0;i<4;i++) if (hp[i]>0) {
            int cx=Math.max(85,Math.min(1188,x[i])),cy=y[i]+47>645?y[i]-40:y[i]+47;
            drawFitted(g,room.names[i],cx,cy+2,BUTTON_FONT,Color.BLACK,160);
            drawFitted(g,room.names[i],cx,cy,BUTTON_FONT,COLORS[i],160);
            if (i!=room.slot) drawProgressBar(g,cx-31,cy+4,62,3,pilots[i].percent()/100.0,COLORS[i]);
        }
        g.translate(-impact.x,-impact.y);
        if (phase==PLAY) {
            if (waveTime>=0 && delay>0) {
                boolean special=event!=WaveEvent.NONE;
                drawPanel(g,636,356, special?420:280,special?116:72);
                int y=special?331:352;
                drawCenteredText(g,tr("wave")+"  "+wave,636,y,VALUE_FONT,CYAN);
                String group=Lang.name(CreateNewEnemies.group(wave));
                drawFitted(g,special?group+" / "+tr(event.label):group,636,y+20,LABEL_FONT,MUTED,390);
                if (special) {
                    drawFitted(g,tr(event.hint),636,y+42,LABEL_FONT,GOLD,400);
                    String reward=tr("clear")+event.score+" "+tr("score")
                            +(room.mode.hasLimitedAmmo()?"   +"+WaveEvent.AMMO_REWARD+" "+tr("ammo"):"");
                    drawFitted(g,reward,636,y+62,LABEL_FONT,CYAN,400);
                }
                drawProgressBar(g,536,y+(special?72:31),200,2,Math.min(1,waveTime/(double)delay),CYAN);
            } else if (storm) drawFitted(g,tr(event.hint),636,80,LABEL_FONT,DANGER,490);
            return;
        }
        if (phase==PAUSE) {
            g.setColor(new Color(180,233,255,42));
            g.fillRect(0,56,1273,600);
            for (int band=0;band<64;band++) {
                g.setColor(new Color(169,230,255,2+(63-band)/10));
                g.drawRect(band,56+band,1273-2*band,600-2*band);
            }
            frost.setSeed(231);
            for (int i=0;i<90;i++) {
                int px=frost.nextInt(1273),py=i%2==0?57:655,dir=py==57?1:-1;
                int length=12+frost.nextInt(56), lean=frost.nextInt(3)-1;
                g.setColor(new Color(217,250,255,55+frost.nextInt(100)));
                g.drawLine(px,py,px+lean*length/2,py+dir*length);
                for (int step=6;step<length-3;step+=6) {
                    int cx=px+lean*step/2,cy=py+dir*step,arm=(length-step)/3;
                    for (int side=-1;side<=1;side+=2)
                        g.drawLine(cx,cy,cx+side*arm,cy+dir*arm/2);
                }
            }
            drawPanel(g,636,358,446,host?314:130);
            drawTitle(g,tr("paused"),636,host?276:370,CYAN);
            if (host && button(g,tr("resume"),333,true)) battle.pause();
            if (host && button(g,tr("restart_run"),394,false)) battle.restart();
            if (host && button(g,tr("main_menu"),455,false)) exit=true;
            return;
        }
        drawPanel(g,636,358,540,568);
        drawTitle(g,tr(phase==OVER?"game_over":category[room.slot]==2?"ship_evolution":"choose_part"),636,128,CYAN);
        drawFitted(g,tr("wave")+" "+wave+"    "+tr("score")+" "+score,636,165,BUTTON_FONT,GOLD,450);
        if (phase==LEVEL && hp[room.slot]>0 && category[room.slot]!=0) {
            for (int i=1;i<=3;i++)
                if ((card(g,i-1) || pressed(Input.Keys.NUM_1+i-1)) && ready==0) selection=i;
            if ((button(g,tr(ready==0?"coop.ready":"coop.confirmed"),434,ready==0 && selection>0) || pressed(Input.Keys.ENTER)) && selection>0)
                ready=selection;
        } else drawFitted(g,tr(phase==OVER?"coop.result":"coop.watch"),636,290,VALUE_FONT,TEXT,450);
        for (int i=0;i<4;i++) if (hp[i]>=0) {
            String state=phase==OVER?tr("coop.lost"):hp[i]==0?tr("coop.watch"):tr(votes[i]>0 || category[i]==0?"coop.ready":"coop.picking");
            drawFitted(g,room.names[i]+"   ·   "+state,636,484+28*i,BUTTON_FONT,COLORS[i],450);
        }
        if (phase==OVER && button(g,tr("main_menu"),368,true)) exit=true;
    }
}
