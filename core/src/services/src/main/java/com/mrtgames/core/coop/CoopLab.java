package com.mrtgames.core.coop;

import com.mrtgames.core.spawning.WaveEvent;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.rendering.PilotHud;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.enemy.HullBreakup;
import com.mrtgames.core.spawning.rivals.RivalFleet;
import com.mrtgames.core.entities.player.PilotArt;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import com.mrtgames.core.entities.player.FlightPrediction;
import com.mrtgames.core.entities.player.Player.Recovery;
import java.nio.ByteBuffer;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;
import static com.mrtgames.core.coop.CoopBattle.*;

/** Сцена одна для ведущего и гостей. Только ведущий выполняет такты боя. */
public final class CoopLab {
    private String recordedCareer="";
    private long nextCareerAttempt;
    private com.mrtgames.core.save.PilotCareer.Result pendingCareer;
    private long careerSavedAt;
    static final Color[] COLORS={new Color(0x54defb),new Color(0xffaf42),new Color(0x79f697),new Color(0xe48cff)};
    private final int[] category=new int[4], offers=new int[3], changes=new int[9];
    private int round, waveTime, delay, runId=-1;
    private int lastSnapshot;
    private byte[] accepted;
    private final FlightPrediction prediction=new FlightPrediction();
    private boolean localInput;
    private int localKeys;
    private double localAimX,localAimY;
    private final SnapshotTiming timing=new SnapshotTiming();
    private boolean reconnect;
    private WaveEvent event=WaveEvent.NONE;
    private final byte[] sounds=new byte[CUES.length];
    private boolean haveSounds,storm,slow,stormWarning;
    private boolean missileDown;
    private FitViewport view;
    private int top,bottom,width,center,slowAge,slowLength;
    private int hudWidth,hudTop,hudBottom;
    private float hudScale;
    private RivalFleet fleet=RivalFleet.EMPTY;
    private String fleetCode="";
    private double[] shotViews=new double[128];
    private int shotCount,rayCount;
    private double[] rays=new double[80];
    private final Vector2 cursor=new Vector2();
    private final CoopRoom room;
    private final boolean host;
    private final GalaxyShooterGame game;
    private final PilotArt[] hulls={new PilotArt(),new PilotArt(),new PilotArt(),new PilotArt()};
    private final PilotHud[] pilots={new PilotHud(),new PilotHud(),new PilotHud(),new PilotHud()};
    private final CoopFeedback feedback=new CoopFeedback();
    private final GameFrame.Impact impact=feedback.camera;
    private final GameRenderer renderer=new GameRenderer();
    private final int[] hp=new int[4], votes=new int[4], x=new int[4], y=new int[4];
    private final boolean[] disconnected=new boolean[4];
    private final boolean[] pendingJoin=new boolean[4];
    private final float[] disconnectedAge=new float[4];
    private boolean pauseHover;
    private int kickTarget=-1;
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
        boolean respawning;
        float age,interval;
    }

    private Track track(int kind,int id,double x,double y,double angle) {
        long key=((long)kind<<32)|(id&0xffffffffL);
        var t=tracks.computeIfAbsent(key,k->new Track());
        boolean respawn=kind<4 && feedback.type(kind)==Recovery.RESPAWN;
        // Собственный корабль хоста уже находится в актуальной симуляции.
        // Удалённые корабли нужно интерполировать и на хосте, иначе они
        // скачут между сетевыми снимками при любом джиттере.
        boolean reset=(host && kind==room.slot) || phase!=PLAY || t.seen==0 || reconnect || tick<t.tick
                || tick-t.tick>21 || (respawn && !t.respawning);
        t.respawning=respawn;
        if (reset) {
            if (kind==room.slot) prediction.reset();
            t.interval=0;
        } else if (t.tick!=tick) {
            t.fromX=t.x; t.fromY=t.y; t.fromAngle=t.angle;
            t.age=0;
            t.interval=timing.blendSeconds();
        }
        t.age+=frameDelta;
        double mix=t.interval<=0?1:Math.min(1,t.age/t.interval);
        t.x=t.fromX+(x-t.fromX)*mix;
        t.y=t.fromY+(y-t.fromY)*mix;
        t.angle=t.fromAngle+Math.IEEEremainder(angle-t.fromAngle,360)*mix;
        t.tick=tick; t.seen=drawCount;
        return t;
    }

    private CoopBattle battle;
    private ByteBuffer frame;
    private float elapsed, missilePulse, frameDelta;
    private int phase, wave, score, tick, selection, ready;
    private boolean exit, returnLobby, waitForRelease, confirmExit;
    private final java.util.Random frost=new java.util.Random();

    CoopLab(CoopRoom room,boolean host,GalaxyShooterGame game) {
        this.room=room;
        this.host=host;
        this.game=game;
    }

    void create() {
        // Размер мира хост выбирает один раз. Изменение окна не двигает корабли и снаряды.
        if (host) {
            double aspect=Gdx.graphics.getWidth()/(double)Gdx.graphics.getHeight();
            int rows=rows(aspect);
            width=(int)Math.round(aspect*(600+72*rows+bottomHeight(rows,aspect)));
            width=Math.max(400,Math.min(2047,width));
        } else {
            width=room.frame.length>=HEADER?ByteBuffer.wrap(room.frame).getInt():1273;
            if (!validWidth(width)) width=1273;
        }
        center=width/2;
        GamePanel.resizeField(width);
        if (host) {
            try { battle=new CoopBattle(room.mode,width); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }

    CoopBattle hostBattle() { return battle; }

    void startMatch() { waitForRelease=true; }
    static boolean validWidth(int width) { return width>=400 && width<=2047; }

    private static int rows(double aspect) {
        return aspect>=1.55?1:aspect>=.91?2:4;
    }

    private static int bottomHeight(int rows,double aspect) {
        // При двух рядах до выбора компактной панели высота кадра равна 600+144+60.
        return rows==4 || (rows==2 && Math.round(aspect*804)<930)?96:60;
    }

    void resize(int w,int h) {
        if (w<=0 || h<=0) return;
        double aspect=w/(double)h;
        int rows=rows(aspect);
        if (width<1120) rows=Math.max(2,rows);
        if (width<680) rows=4;
        // Настройки паузы рисуются в координатах арены, которая может быть уже окна гостя.
        com.mrtgames.core.ui.UiLayout.viewport(Math.min(width,Math.round(600f*w/h)),600);
        hudTop=72*rows;
        hudBottom=width<930?96:bottomHeight(rows,aspect);
        // Если арена хоста шире окна, используем свободную высоту для приборов.
        // Ширина боя, положение объектов и соотношение сторон поля не меняются.
        hudWidth=Math.min(width,Math.max(480,(int)Math.round(aspect*(600+hudTop+hudBottom))));
        hudScale=width/(float)hudWidth;
        top=Math.round(hudTop*hudScale);
        bottom=Math.round(hudBottom*hudScale);
        view=game.resizeMatch(w,h,top,bottom);
        double scale=view.getScreenHeight()*(double)Gdx.graphics.getBackBufferHeight()/h/view.getWorldHeight();
        GameFrame.configureMetrics(metrics,scale,scale);
    }
    boolean finished() { return exit || returnLobby || room.error!=null; }
    boolean returnLobbyRequested() { return returnLobby || room.lobbyRequested; }
    void dispose() {
        if(pendingCareer!=null) try {
            var journal=new com.mrtgames.core.save.PilotCareer(GameSettings.pilotId());
            journal.networkLeave(pendingCareer,room.error!=null && room.terminalReason==null && !exit && !returnLobbyRequested());
        } catch(IOException e) { Gdx.app.error("Career","Cannot persist interrupted participation",e); }
        closeSettings();
        game.aimCursor(false);
        Sfx.stopEngine();
        metrics.dispose();
        if (battle!=null) battle.close();
    }

    private final com.badlogic.gdx.InputAdapter settingsInput=new com.badlogic.gdx.InputAdapter() {
        @Override public boolean keyDown(int code) {
            if (Controls.open) Controls.capture(code);
            return true;
        }
        @Override public boolean keyUp(int code) {
            if (!Controls.open) GameSettings.onKeyReleased(code);
            return true;
        }
        @Override public boolean touchDown(int x,int y,int pointer,int button) {
            if (Controls.open) Controls.capture(-1-button);
            return true;
        }
    };

    private void closeSettings() {
        if (Gdx.input.getInputProcessor()!=settingsInput) return;
        Gdx.input.setInputProcessor(null);
        GameSettings.closePaused();
    }

    private boolean pauseHit(int cy) {
        return contains((int)cursor.x,(int)cursor.y,pauseActionsX(),cy,360,44);
    }
    private int pauseSpread() { return width>=800?Math.min(240,width/4):0; }
    private int pauseActionsX() { return center+pauseSpread(); }
    private int pauseRosterX() { return center-pauseSpread(); }

    private void pauseInput() {
        if (pressed(Input.Keys.ESCAPE) && kickTarget>0) {
            kickTarget=-1;
            return;
        }
        boolean click=Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
        if (Gdx.input.getInputProcessor()==settingsInput) {
            GamePanel.mouseX=Math.round(cursor.x)-center+200;
            GamePanel.mouseY=Math.round(cursor.y)-56;
            GamePanel.leftMouse=click;
            if (GameSettings.open) GameSettings.updatePaused();
            if (!GameSettings.open) closeSettings();
            return;
        }
        if (!click) return;
        if (host && kickTarget<0) {
            for (int i=0,row=0;i<4;i++) if (hp[i]>=0 || pendingJoin[i]) {
                if (i>0 && contains((int)cursor.x,(int)cursor.y,pauseRosterX(),218+27*row,360,24)) {
                    kickTarget=i;
                    Sfx.CLICK.play();
                    return;
                }
                row++;
            }
        }
        if (hp[room.slot]>0 && pauseHit(349)) ready=1-ready;
        else if (pauseHit(403)) {
            ready=0;
            GameSettings.open=true;
            Gdx.input.setInputProcessor(settingsInput);
        } else if (host && pauseHit(457)) {
            battle.restart();
            missilePulse=switchPulse=0;
            waitForRelease=true;
        } else if (host && pauseHit(511)) {
            if (kickTarget>0) {
                if (pendingJoin[kickTarget]) battle.acceptJoin(kickTarget);
                else room.requestKick(kickTarget,false);
                kickTarget=-1;
            } else {
                returnLobby=true;
                battle.requestReturnLobby();
            }
        } else if (pauseHit(host?565:457)) {
            if (host && kickTarget>0) {
                if (pendingJoin[kickTarget]) battle.rejectJoin(kickTarget);
                else room.requestKick(kickTarget,true);
                kickTarget=-1;
            } else if (host) exit=true;
            else confirmExit=true;
        }
        else return;
        Sfx.CLICK.play();
    }

    private boolean pressed(int code) { return Gdx.input.isKeyJustPressed(code); }
    private int key(Controls action,int mask) { return action.held(true)?mask:0; }

    void screenToHud(Vector2 point) {
        view.unproject(point);
        point.y-=top-56;
    }

    boolean overPause(Vector2 point) {
        return host && phase==PLAY && contains(Math.round(point.x/hudScale),
                Math.round((point.y-656-bottom/2f)/hudScale),hudWidth-24,0,32,32);
    }

    void render() {
        screenToHud(cursor.set(Gdx.input.getX(),Gdx.input.getY()));
        debugInput();
        if (confirmExit) {
            if (pressed(Input.Keys.ESCAPE)) confirmExit=false;
            else if (pressed(Input.Keys.ENTER)
                    || (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)
                    && contains(Math.round(cursor.x),Math.round(cursor.y),center,350,360,44))) {
                exit=true;
                return;
            } else if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)
                    && contains(Math.round(cursor.x),Math.round(cursor.y),center,405,360,44)) {
                confirmExit=false;
            }
        }
        if (!confirmExit && phase==PAUSE) pauseInput();
        else if (!confirmExit && pressed(Input.Keys.ESCAPE)) {
            if (!host || phase==OVER) { confirmExit=true; return; }
            battle.pause();
        }
        pauseHover=overPause(cursor);
        boolean pauseKey=pressed(Input.Keys.P) && !Controls.assigned(Input.Keys.P);
        if (host && phase==PLAY && (pauseKey || pauseHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT))) battle.pause();
        if (phase==PLAY && pressed(Input.Keys.F)) switchPulse=.11f;
        else switchPulse-=Gdx.graphics.getDeltaTime();
        boolean left=Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean fire=Controls.FIRE.held(true);
        if (!left && !fire) waitForRelease=false;
        if (phase!=PLAY || pauseHover && left) waitForRelease=true;
        int keys=key(Controls.UP,1)|key(Controls.LEFT,2)|key(Controls.DOWN,4)|key(Controls.RIGHT,8)
                |(Controls.worldRelative()?32:0)|key(Controls.BOOST,64);
        if (!pauseHover && !waitForRelease && fire) keys|=16;
        boolean missile=Controls.MISSILE.held(true);
        if (phase==PLAY && missile && !missileDown && !pauseHover) missilePulse=.11f;
        else missilePulse-=Gdx.graphics.getDeltaTime();
        missileDown=missile;
        // В протоколе координаты выше 1273 зарезервированы под команды.
        int aimX=Math.max(0,Math.min(1271,Math.round(cursor.x*1271/width)));
        int aimY=Math.max(0,Math.min(600,(int)cursor.y-56));
        localAim(keys,cursor.x,aimY);
        room.submit(confirmExit ? new CoopRoom.Input(0,aimX,aimY)
                : phase==PAUSE ? new CoopRoom.Input(ready==1?PAUSE_READY:PAUSE_WAIT,1280,round)
                : phase==LEVEL ? new CoopRoom.Input(ready,1280,round)
                : new CoopRoom.Input(keys,Controls.RESCUE.held(true)?1276:missilePulse>0?1278:switchPulse>0?1277:aimX,aimY),phase==PLAY);
        if (room.trace!=null) room.trace.log(System.nanoTime(),"input",room.slot,-1,CoopTrace.key(room.controls),0);
        float delta=Gdx.graphics.getDeltaTime();
        if (host) advanceHost(Math.min(.1f,delta));
        present(room.frame,delta);
    }

    /** Клавиши Lab читаются здесь, потому что во время кооп-боя input processor отключён. */
    private void debugInput() {
        if (!host || !DeveloperAccess.enabled() || battle == null || phase != PLAY) return;
        if (pressed(Input.Keys.NUMPAD_ADD)) battle.debugWave(1);
        else if (pressed(Input.Keys.NUMPAD_SUBTRACT)) battle.debugWave(-1);
        else if (pressed(Input.Keys.NUM_1) || pressed(Input.Keys.NUMPAD_1))
            battle.debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.POWER);
        else if (pressed(Input.Keys.NUM_2) || pressed(Input.Keys.NUMPAD_2))
            battle.debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.VOLLEY);
        else if (pressed(Input.Keys.NUM_3) || pressed(Input.Keys.NUMPAD_3))
            battle.debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.THRUST);
        else if (pressed(Input.Keys.NUM_4) || pressed(Input.Keys.NUMPAD_4))
            battle.debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.HANDLING);
        else if (pressed(Input.Keys.NUM_5) || pressed(Input.Keys.NUMPAD_5))
            battle.debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.HULL);
        else if (pressed(Input.Keys.NUM_6) || pressed(Input.Keys.NUMPAD_6))
            battle.debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType.ARMOR);
        else if (pressed(Input.Keys.NUM_7) || pressed(Input.Keys.NUMPAD_7) || pressed(Input.Keys.F8))
            battle.debugExperience();
    }

    void localAim(int keys,double aimX,int aimY) {
        localInput=!host;
        localKeys=keys;
        localAimX=Math.max(0,Math.min(width,aimX));
        localAimY=aimY;
    }

    void present(byte[] data,float delta) {
        long start=room.trace==null?0:System.nanoTime();
        drawSnapshot(data,delta);
        if (room.trace!=null && data.length>=HEADER)
            room.trace.log(start,"draw",room.slot,CoopTrace.tick(data),CoopTrace.sequence(data),data.length);
    }

    void advanceHost(float delta) {
        long start=room.trace==null?0:System.nanoTime();
        elapsed+=delta;
        // На мониторах с частотой выше 60 Гц повторно рисуем уже готовый снимок.
        if (elapsed<1f/60) return;
        while (elapsed>=1f/60) { battle.step(room); elapsed-=1f/60; }
        if (battle.linked()) {
            if (room.trace!=null) {
                room.trace.log(start,"step",0,battle.tick,-1,0);
                start=System.nanoTime();
            }
            try {
                var data=battle.snapshot();
                if (room.trace!=null) room.trace.log(start,"snapshot",0,battle.tick,CoopTrace.sequence(data),data.length);
                room.frame=data;
            }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }

    void drawSnapshot(byte[] data,float delta) {
        if (data.length<HEADER || (data.length-HEADER)%12!=0) return;
        frame=ByteBuffer.wrap(data);
        if (frame.getInt()!=width || !CoopCompatibility.acceptsSnapshot(frame.getShort(134), room.mode)) return;
        int sequence=frame.getInt(SNAPSHOT_OFFSET);
        if (!host && accepted!=null && sequence-lastSnapshot<0) {
            frame=ByteBuffer.wrap(accepted);
            frame.getInt();
        } else {
            lastSnapshot=sequence;
            if (!host) accepted=data;
        }
        wave=frame.getInt();
        score=frame.getInt();
        for (int i=0;i<4;i++) hp[i]=frame.getInt();
        room.readNames(frame);
        tick=frame.getInt();
        int next=frame.get()&255;
        boolean lobbySignal=(next&128)!=0;
        next&=127;
        if (lobbySignal) returnLobby=true;
        int run=frame.getShort(SNAPSHOT_OFFSET-2)&65535;
        reconnect=!host && timing.advance(tick,delta,phase!=next || next!=PLAY || runId!=run);
        delta=Math.min(.1f,delta);
        if (phase!=next) {
            if (phase==PAUSE) closeSettings();
            missilePulse=switchPulse=0;
            prediction.reset();
            selection=ready=0;
            waitForRelease=true;
            (next==LEVEL?Sfx.UPGRADE:next==OVER?Sfx.DEFEAT:next==PAUSE?Sfx.PAUSE:Sfx.RESUME).play();
            phase=next;
        }
        room.friendly=frame.get()!=0;
        boolean confirm=false;
        for (int i=0;i<4;i++) {
            int value=frame.get()&255;
            if (i==room.slot) confirm=(value&128)!=0;
            disconnected[i]=(value&64)!=0;
            pendingJoin[i]=(value&32)!=0;
            if (disconnected[i]) disconnectedAge[i]=Math.min(300f,disconnectedAge[i]+Math.max(0,delta));
            else disconnectedAge[i]=0;
            votes[i]=value&31;
        }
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
        // При смене забега старые счётчики не должны запускать звуки заново.
        if (run!=runId) haveSounds=false;
        for (int i=0;i<CUES.length;i++) {
            byte seq=frame.get();
            if (!host && haveSounds && sounds[i]!=seq) CUES[i].play();
            sounds[i]=seq;
        }
        haveSounds=true;
        int effects=frame.get()&255;
        storm=(effects&1)!=0;
        slow=(effects&2)!=0;
        stormWarning=(effects&4)!=0;
        frame.getShort(); // Номер забега уже прочитан до расчёта интерполяции.
        if (!host) room.confirm(run,confirm);
        if (runId!=run) {
            runId=run;
            tracks.clear();
            prediction.reset();
            selection=ready=0;
            waitForRelease=true;
            missilePulse=switchPulse=0;
            localKeys=0;
        }
        frame.getInt(); // Номер снимка, включая паузы.
        feedback.read(frame,tick,room.slot);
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
        frameDelta=delta;
        game.drawArena(phase==PLAY?delta:0,top,bottom,impact,this::scene,this::hud);
    }

    private final java.util.ArrayList<Enemy> visibleEnemies=new java.util.ArrayList<>();
    private final GameRenderer.Pilots drawPilots=this::drawPilots;
    private int pilotStart;
    private final int[] repairProgress=new int[4];

    private void drawPilots(java.awt.Graphics2D metrics,ShipAtlas atlas) {
        int resume=frame.position();
        frame.position(pilotStart);
        while (frame.position()<resume && (frame.get(frame.position())&255)<4) {
            int kind=frame.get()&255;
            double px=frame.getShort()/16.0, py=frame.getShort()/16.0;
            int r=frame.get()&255;
            int a=frame.getShort(), b=frame.getShort();
            frame.getShort();
            var t=track(kind,kind,px,py,a/64.0);
            if (kind==room.slot && hp[kind]>0 && localInput && phase==PLAY && !host) {
                prediction.update(frame,tick,px,py,a/64.0,localKeys,localAimX,localAimY,frameDelta,timing.leadTicks());
                t.x=prediction.x();
                t.y=prediction.y();
                t.angle=prediction.angle();
            } else frame.position(frame.position()+FlightPrediction.BYTES);
            x[kind]=(int)Math.round(t.x);
            y[kind]=(int)Math.round(t.y);
            hulls[kind].draw(frame,atlas,COLORS[kind],t.x,t.y,t.angle,hp[kind]/(double)Math.max(1,b),
                    tick*1_000_000_000L/com.mrtgames.core.simulation.CombatClock.TICKS_PER_SECOND,
                    feedback.age(kind),feedback.type(kind)==com.mrtgames.core.entities.player.Player.Recovery.RESPAWN,
                    disconnected[kind]);
        }
        frame.position(resume);
    }

    private void scene(ShipAtlas atlas) {
        java.util.Arrays.fill(repairProgress,0);
        drawCount++;
        shotCount=rayCount=slowLength=0;
        boolean hasFleet=false;

        pilotStart=frame.position();
        visibleEnemies.clear();
        // В снимке сначала идут пилоты, затем противники. Рисуем в порядке одиночки.
        while (frame.remaining()>=12 && (frame.get(frame.position())&255)<4) {
            if (frame.remaining()<12+FlightPrediction.BYTES+PilotArt.BYTES) return;
            frame.position(frame.position()+12+FlightPrediction.BYTES+PilotArt.BYTES);
        }
        while (frame.remaining()>=12 && frame.get(frame.position())==4) {
            int kind=frame.get()&255;
            double px=frame.getShort()/16.0, py=frame.getShort()/16.0;
            int r=frame.get()&255;
            int a=frame.getShort(), b=frame.getShort(), c=frame.getShort();
            int tier=b>>4;
            int length=Enemy.VIEW_BYTES+(tier==0?0:24);
            if (frame.remaining()<length || tier<0 || tier>3) return;
            int pos=frame.position();
            var t=track(kind,frame.getInt(pos),px,py,frame.getShort(pos+14)/64.0);
            if (t.enemy==null) t.enemy=Enemy.visual(frame,a,b&15,tier,wave);
            if (t.enemy==null || (t.enemy.boss()!=null)!=(tier>0)) return;
            t.enemy.readView(frame,t.x,t.y,r,t.angle);
            visibleEnemies.add(t.enemy);
        }
        renderer.setShipAtlas(atlas);
        renderer.renderWorld(metrics,visibleEnemies,drawPilots,slow);
        while (frame.remaining()>=12) {
            int kind=frame.get()&255;
            double px=frame.getShort()/16.0, py=frame.getShort()/16.0;
            int r=frame.get()&255;
            int a=frame.getShort(), b=frame.getShort(), c=frame.getShort();
            if (kind==6 || kind==8) {
                var t=track(kind,(b<<16)|(c&65535),px,py,a);
                px=t.x; py=t.y; a=(int)Math.round(t.angle);
            }
            if (kind==7 && a>=1 && a<=PowerUp.TYPE_MISSILE) {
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
                if (a>=0) {
                    if (frame.remaining()<HullBreakup.VIEW_BYTES) return;
                    long key=(9L<<32)|(id&0xffffffffL);
                    var t=tracks.computeIfAbsent(key,unused->new Track());
                    t.seen=drawCount;
                    if (t.wreck==null || t.wreck.age()>a) t.wreck=HullBreakup.readView(frame,px,py,id);
                    else frame.position(frame.position()+HullBreakup.VIEW_BYTES);
                    if (t.wreck==null) continue;
                    while (t.wreck.age()<Math.min(53,a)) t.wreck.update();
                    t.wreck.submit(atlas,metrics);
                } else if (a>=-128) {
                    var ring=com.mrtgames.core.effects.Explosion.fromSnapshot(px,py,r,c,-1-a);
                    ring.submit(atlas,metrics);
                }
            } else if (kind==12 || kind==13 || kind==17) {
                if (r==0 || frame.remaining()<12*r) return;
                int rgb=((frame.get()&255)<<16)|(c&65535);
                int start=frame.position(), end=start+r*12-1;
                frame.position(end);
                while (end>start && frame.get(end-1)==0) end--;
                String value=new String(frame.array(),start,end-start,java.nio.charset.StandardCharsets.UTF_8);
                if (kind==12) {
                    var text=new com.mrtgames.core.effects.Text(px,py,b&65535,value,new Color(rgb));
                    text.submitAt(atlas,metrics,a&65535);
                } else if (kind==17) {
                    if (a==room.slot && !value.equals(recordedCareer) && System.nanoTime()>=nextCareerAttempt) {
                        try {
                            int split=value.indexOf('|');
                            var journal=new com.mrtgames.core.save.PilotCareer(GameSettings.pilotId());
                            if(b==1) {
                                journal.discardNetwork(value.substring(0,split));
                                pendingCareer=null; recordedCareer=value;
                                continue;
                            }
                            var result=com.mrtgames.core.save.PilotCareer.Result.decode(value.substring(0,split),value.substring(split+1));
                            if(phase==OVER) {
                                journal.record(result); pendingCareer=null; recordedCareer=value;
                            } else {
                                if(pendingCareer!=null && !pendingCareer.runId().equals(result.runId())) journal.networkLeave(pendingCareer,false);
                                pendingCareer=result;
                                if(System.nanoTime()-careerSavedAt>5_000_000_000L) {
                                    journal.networkPending(result); careerSavedAt=System.nanoTime();
                                }
                            }
                        } catch (java.io.IOException unavailable) {
                            nextCareerAttempt=System.nanoTime()+5_000_000_000L;
                            Gdx.app.error("Career","Cannot save run result; will retry",unavailable);
                        } catch (RuntimeException invalid) {
                            recordedCareer=value;
                            Gdx.app.error("Career","Cannot save run result",invalid);
                        }
                    }
                } else {
                    if (!value.equals(fleetCode)) {
                        try { fleet=RivalFleet.decode(value); }
                        catch (IllegalArgumentException invalid) { fleet=RivalFleet.EMPTY; }
                        fleetCode=value;
                    }
                    hasFleet=true;
                }
            } else if (kind==16) {
                if (a>=0 && a<4) disconnectedAge[a]=300-Math.max(0,Math.min(300,b));
            } else if (kind==15) {
                if (a>=0 && a<4) repairProgress[a]=b;
            } else if (kind==14) {
                slowAge=a&65535;
                slowLength=b&65535;
            } else if (kind==6) {
                game.queueShot(px,py,a,r/8.0,((b&65535)>>>12)|(((b>>>8)&3)<<4)|(((b>>>10)&3)<<6));
            } else if (kind==8) {
                if (shotCount==shotViews.length) shotViews=java.util.Arrays.copyOf(shotViews,2*shotCount);
                shotViews[shotCount++]=px; shotViews[shotCount++]=py;
                shotViews[shotCount++]=Math.cos(Math.toRadians(a))*r/16;
                shotViews[shotCount++]=Math.sin(Math.toRadians(a))*r/16;
            }
        }
        if (!hasFleet) { fleet=RivalFleet.EMPTY; fleetCode=""; }
        tracks.values().removeIf(t->t.seen!=drawCount);
    }

    private boolean button(UiCanvas g,String label,int cy,boolean chosen) {
        int x=phase==PAUSE && !confirmExit?pauseActionsX():center;
        boolean hover=contains((int)cursor.x,(int)cursor.y,x,cy,360,44);
        drawButton(g,label,x,cy,360,44,hover,chosen);
        return hover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
    }

    private boolean card(UiCanvas g,int index) {
        boolean columns=width>=800;
        int cell=columns?Math.min(300,(width-96)/3):Math.min(486,width-44);
        int cx=columns?center+(index-1)*(cell+20):center;
        int value=offers[index],cy=columns?289:211+78*index;
        boolean hover=contains((int)cursor.x,(int)cursor.y,cx,cy,cell,columns?172:72);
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
        drawButton(g,"",cx,cy,cell,columns?172:72,hover,chosen);
        drawFitted(g,(index+1)+"   "+title,cx,cy-(columns?31:11),BUTTON_FONT,chosen?Color.BLACK:TEXT,cell-22);
        drawFitted(g,detail,cx,cy+8,LABEL_FONT,chosen?Color.BLACK:CYAN,cell-22);
        drawFitted(g,stats,cx,cy+(columns?46:26),LABEL_FONT,chosen?Color.BLACK:MUTED,cell-22);
        return hover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
    }

    private final int[] nameX=new int[4], nameY=new int[4], nameHalf=new int[4];

    private void drawNames(UiCanvas g) {
        for (int i=0;i<4;i++) if (hp[i]==0) {
            g.setColor(CYAN);
            g.drawOval(x[i]-(int)CoopBattle.REPAIR_RADIUS,y[i]+56-(int)CoopBattle.REPAIR_RADIUS,
                    2*(int)CoopBattle.REPAIR_RADIUS,2*(int)CoopBattle.REPAIR_RADIUS);
            drawFitted(g,tr("coop.repairHold"),x[i],y[i]+96,LABEL_FONT,CYAN,190);
            g.fillRect(x[i]-40,y[i]+104,80*repairProgress[i]/CoopBattle.REPAIR_TICKS,4);
        }
        for (int i=0;i<4;i++) if (hp[i]>0) {
            int half=Math.max(33,Math.min(82,4+g.getFontMetrics(face(BUTTON_FONT,room.names[i])).stringWidth(room.names[i])/2));
            nameHalf[i]=half;
            int cx=Math.max(half+2,Math.min(width-half-2,x[i]));
            int cy=y[i]+47;
            // При сближении сначала ищем свободное место над кораблём, затем соседнюю строку.
            for (int n=0;n<10;n++) {
                cy=y[i]+(n%2==0?47+26*(n/2):-40-26*(n/2));
                if (cy<20 || cy>589) continue;
                boolean free=true;
                for (int j=0;j<i;j++) if (hp[j]>0 && Math.abs(cx-nameX[j])<half+nameHalf[j] && Math.abs(cy-nameY[j])<25) free=false;
                if (free) break;
            }
            nameX[i]=cx;
            nameY[i]=cy;
            drawFitted(g,room.names[i],cx,cy+2,BUTTON_FONT,Color.BLACK,160);
            String label=disconnected[i]
                    ? tr("coop.reconnecting")+" · "+Math.max(0,300-(int)disconnectedAge[i])+"s"
                    : room.names[i];
            drawFitted(g,label,cx,cy,BUTTON_FONT,
                    disconnected[i]?MUTED:COLORS[i],160);
            if (i!=room.slot && !disconnected[i]) drawProgressBar(g,cx-31,cy+4,62,3,pilots[i].percent()/100.0,COLORS[i]);
        }
    }

    private void hud(UiCanvas g) {
        GameFrame.beginArena(g,renderer,impact,top,bottom);
        g.beginLabels(top,bottom);
        for (var enemy:visibleEnemies) if (enemy.hasLabels()) GameRenderer.drawEnemyLabels(g,enemy);
        for (int k=0;k<rayCount;k+=5)
            GameRenderer.drawRay(g,(int)rays[k],(int)rays[k+1],rays[k+2],rays[k+3],rays[k+4]==1);
        for (int k=0;k<shotCount;k+=4)
            GameRenderer.drawEnemyShot(g,shotViews[k],shotViews[k+1],shotViews[k+2],shotViews[k+3]);

        drawNames(g);
        g.endLabels();
        if (phase==PLAY) GameRenderer.drawWave(g,wave,waveTime,delay,event,room.mode.hasLimitedAmmo(),fleet);
        GameFrame.endArena(g,impact,top);
        int watched=room.slot;
        if (hp[watched]<=0) for (int i=0;i<4;i++) if (hp[i]>0) { watched=i; break; }
        if (hudScale!=1) g.beginHudScale(hudScale);
        try {
            renderer.renderSquad(g,hudWidth,hudTop,pilots,room.names,COLORS,wave,room.mode.hasLimitedAmmo());
            pilots[watched].drawPersonal(g,hudWidth,Math.round((top+600+bottom/2f)/hudScale),hudBottom==60,host,pauseHover,
                    tick%180<120,stormWarning,storm,slowAge,slowLength,room.mode.hasLimitedAmmo()?null:fleet.leader());
        } finally {
            if (hudScale!=1) g.endHudScale();
        }
        if (watched!=room.slot) drawFitted(g,tr("coop.watch")+" · "+room.names[watched],center,top+22,BUTTON_FONT,COLORS[watched],width-30);
        if (confirmExit) {
            g.translate(0,top-56);
            drawPanel(g,center,370,Math.min(470,width-10),270);
            drawFitted(g,tr("coop.leaveQuestion"),center,270,VALUE_FONT,CYAN,Math.min(420,width-36));
            drawFitted(g,tr("coop.leaveDescription"),center,310,BUTTON_FONT,TEXT,Math.min(420,width-36));
            button(g,tr("coop.leaveConfirm"),350,false);
            button(g,tr("coop.leaveCancel"),405,true);
            return;
        }
        if (phase==PLAY) return;
        g.translate(0,top-56);
        if (phase==PAUSE) {
            g.setColor(new Color(180,233,255,42));
            g.fillRect(0,56,width,600);
            for (int band=0;band<64;band++) {
                g.setColor(new Color(169,230,255,2+(63-band)/10));
                g.drawRect(band,56+band,width-2*band,600-2*band);
            }
            frost.setSeed(231);
            for (int i=0;i<90;i++) {
                int px=frost.nextInt(width),py=i%2==0?57:655,dir=py==57?1:-1;
                int length=12+frost.nextInt(56), lean=frost.nextInt(3)-1;
                g.setColor(new Color(217,250,255,55+frost.nextInt(100)));
                g.drawLine(px,py,px+lean*length/2,py+dir*length);
                for (int step=6;step<length-3;step+=6) {
                    int cx=px+lean*step/2,cy=py+dir*step,arm=(length-step)/3;
                    for (int side=-1;side<=1;side+=2)
                        g.drawLine(cx,cy,cx+side*arm,cy+dir*arm/2);
                }
            }
            if (GameSettings.open) {
                g.translate(center-200,56);
                GameSettings.drawPaused(g);
                return;
            }
            drawPanel(g,center,356,pauseSpread()>0?Math.min(1100,width-32):Math.min(446,width-16),560);
            drawTitle(g,tr("paused"),center,145,CYAN);
            int row=0;
            for (int i=0;i<4;i++) if (hp[i]>=0 || pendingJoin[i]) {
                String state=tr(pendingJoin[i]?"coop.pendingJoin":hp[i]==0?"coop.watch":votes[i]==1?"coop.ready":"pause.notReady");
                String selected=kickTarget==i?"   ·   "+tr("coop.selected"):"";
                drawFitted(g,room.names[i]+"   ·   "+state+selected,pauseRosterX(),218+27*row++,BUTTON_FONT,COLORS[i],Math.min(360,width-36));
            }
            if (hp[room.slot]>0)
                button(g,tr(ready==1?"pause.cancelReady":"coop.ready"),349,ready==0);
            else drawCenteredText(g,tr("coop.watch"),pauseActionsX(),355,BUTTON_FONT,MUTED);
            button(g,tr("settings"),403,false);
            if (host) button(g,tr("restart_run"),457,false);
            if (host) button(g,tr(kickTarget>0?(pendingJoin[kickTarget]?"coop.acceptJoin":"coop.kick"):"coop.returnLobby"),511,false);
            button(g,tr(host && kickTarget>0?(pendingJoin[kickTarget]?"coop.rejectJoin":"coop.kickBlock"):"main_menu"),host?565:457,false);
            return;
        }
        drawPanel(g,center,358,phase==LEVEL && width>=800?Math.min(1000,width-32):Math.min(540,width-10),568);
        drawFitted(g,tr(phase==OVER?"game_over":category[room.slot]==2?"ship_evolution":"choose_part"),center,128,VALUE_FONT,CYAN,Math.min(490,width-36));
        drawFitted(g,tr("wave")+" "+wave+"    "+tr("score")+" "+score,center,165,BUTTON_FONT,GOLD,Math.min(450,width-50));
        if (phase==LEVEL && hp[room.slot]>0 && category[room.slot]!=0) {
            for (int i=1;i<=3;i++)
                if ((card(g,i-1) || pressed(Input.Keys.NUM_1+i-1)) && ready==0) selection=i;
            if ((button(g,tr(ready==0?"coop.ready":"coop.confirmed"),434,ready==0 && selection>0) || pressed(Input.Keys.ENTER)) && selection>0)
                ready=selection;
        } else drawFitted(g,tr(phase==OVER?"coop.result":"coop.watch"),center,290,VALUE_FONT,TEXT,Math.min(450,width-50));
        for (int i=0;i<4;i++) if (hp[i]>=0) {
            String state=phase==OVER?tr("coop.lost"):hp[i]==0?tr("coop.watch"):tr(votes[i]>0 || category[i]==0?"coop.ready":"coop.picking");
            drawFitted(g,room.names[i]+"   ·   "+state,center,484+28*i,BUTTON_FONT,COLORS[i],Math.min(450,width-50));
        }
        if (phase==OVER && button(g,tr("main_menu"),368,true)) exit=true;
    }
}
