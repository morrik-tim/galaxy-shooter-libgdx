package com.mrtgames.core.main;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.EnemySprites;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Set;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;
import static com.mrtgames.core.main.CoopBattle.*;

/** Сцена одна для ведущего и гостей. Только ведущий выполняет такты боя. */
public final class CoopLab {
    static final Color[] COLORS={new Color(0x54defb),new Color(0xffaf42),new Color(0x79f697),new Color(0xe48cff)};
    private static final String[] OPTIONS={"coop.power","coop.rate","coop.repair"};
    private final OrthographicCamera camera=new OrthographicCamera();
    private final FitViewport view=new FitViewport(1273,716,camera);
    private final Vector2 cursor=new Vector2();
    private final LanRoom room;
    private final boolean host;
    private final GalaxyShooterGame game;
    private final BufferedImage[] hulls=new BufferedImage[4];
    private final int[] missiles=new int[4];
    private final int[] hp=new int[4], votes=new int[4], x=new int[4], y=new int[4], armor=new int[4], max=new int[4];
    private final BufferedImage[][][] models=new BufferedImage[ShipSpec.Role.values().length][4][3];
    private final BufferedImage[] bosses=new BufferedImage[4];
    private CoopBattle battle;
    private ByteBuffer frame;
    private float elapsed, missilePulse;
    private int phase, wave, score, tick, selection, ready, previousShots;
    private boolean exit, waitForRelease;
    private final java.util.Random frost=new java.util.Random();

    CoopLab(LanRoom room,boolean host,GalaxyShooterGame game) {
        this.room=room;
        this.host=host;
        this.game=game;
    }

    public static void main(String[] args) {
        System.setProperty("galaxy.experimental","true");
        System.setProperty("galaxy.lanHost",args[0]);
        System.setProperty("galaxy.lanRole",args[1]);
        com.mrtgames.lwjgl3.Lwjgl3Launcher.main(new String[0]);
    }

    void create() {
        camera.setToOrtho(true,1273,716);
        GamePanel.resizeArena(1280,720);
        if (host) {
            try { battle=new CoopBattle(); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }
        var original=PlayerArt.prepare(GamePanel.player,false);
        for (int i=0;i<4;i++) hulls[i]=paint(original,COLORS[i]);
    }

    private static BufferedImage paint(BufferedImage source,Color tint) {
        int w=source.getWidth(),h=source.getHeight();
        var result=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB_PRE);
        float hue=Color.RGBtoHSB(tint.getRed(),tint.getGreen(),tint.getBlue(),null)[0];
        float[] hsv=new float[3];
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int pixel=source.getRGB(x,y);
            Color.RGBtoHSB(pixel>>16&255,pixel>>8&255,pixel&255,hsv);
            if (hsv[1]>.22f) pixel=(pixel&0xff000000)|(Color.HSBtoRGB(hue,hsv[1],hsv[2])&0xffffff);
            result.setRGB(x,y,pixel);
        }
        return result;
    }

    void startMatch() { waitForRelease=true; }
    void resize(int w,int h) { if (w>0 && h>0) view.update(w,h,true); }
    boolean finished() { return exit || room.error!=null; }
    void dispose() { if (battle!=null) battle.close(); }

    private boolean pressed(int code) { return Gdx.input.isKeyJustPressed(code); }
    private int key(int code,int mask) { return Gdx.input.isKeyPressed(code)?mask:0; }

    void render() {
        view.unproject(cursor.set(Gdx.input.getX(),Gdx.input.getY()));
        if (pressed(Input.Keys.ESCAPE)) {
            if (!host || phase==OVER) { exit=true; return; }
            battle.pause();
        }
        if (host && pressed(Input.Keys.P)) battle.pause();
        boolean left=Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        if (!left) waitForRelease=false;
        if (phase!=PLAY) waitForRelease=true;
        int keys=key(Input.Keys.W,1)|key(Input.Keys.A,2)|key(Input.Keys.S,4)|key(Input.Keys.D,8);
        if (!waitForRelease && (left || key(Input.Keys.SPACE,1)!=0)) keys|=16;
        if (phase==PLAY && (pressed(Input.Keys.C) || Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT))) missilePulse=.11f;
        else missilePulse-=Gdx.graphics.getDeltaTime();
        room.controls=phase==LEVEL ? new LanRoom.Input(ready,1280,wave%601)
                : new LanRoom.Input(keys,missilePulse>0?1278:Math.max(0,Math.min(1273,(int)cursor.x)),Math.max(0,Math.min(600,(int)cursor.y-56)));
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
        if (data.length<136 || (data.length-136)%12!=0) return;
        frame=ByteBuffer.wrap(data);
        if (frame.getInt()!=1273 || frame.getShort(134)!=0x4753) return;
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
        game.drawArena(view,phase==PLAY?delta:0,this::scene,this::hud);
    }

    private void scene(ShipAtlas atlas) {
        int shots=0;
        while (frame.remaining()>=12) {
            int kind=frame.get()&255, px=frame.getShort(), py=frame.getShort(), r=frame.get()&255;
            int a=frame.getShort(), b=frame.getShort(), c=frame.getShort();
            var fx=atlas.effects().at(px,py,1,0,1);
            if (kind<4) {
                x[kind]=px;
                y[kind]=py+56;
                max[kind]=Math.max(1,b);
                armor[kind]=c&255;
                missiles[kind]=(c&65535)>>>8;
                fx.at(px,py,1,a,1).glow(0,r*1.3,25+3*Math.sin(tick*.5),COLORS[kind],.85);
                fx.fire(0,r*1.6,10,20+3*Math.sin(tick*.5),COLORS[kind],.94);
                atlas.hull(hulls[kind],px,py,2*r,a,1,Math.max(0,3-3*hp[kind]/max[kind]),false);
                if (kind==room.slot) fx.ring(r*1.8,1.3,COLORS[kind],.7);
            } else if (kind==4) {
                int rank=b&15, boss=b>>4;
                if (a<0 || a>=models.length || rank<1 || rank>3 || c<0 || c>2 || boss<0 || boss>=4) continue;
                var image=boss==0?models[a][rank][c]:bosses[boss];
                if (image==null) {
                    var spec=new ShipSpec(ShipSpec.Role.values()[a],rank,ShipSpec.Rarity.COMMON,Set.of(),ShipSpec.Boss.values()[boss],0,c);
                    image=EnemySprites.prepare(spec,false,1.5);
                    if (boss==0) models[a][rank][c]=image;
                    else bosses[boss]=image;
                }
                atlas.hull(image,px,py,r,0,1,0,false);
            } else if (kind==7 && a>=1 && a<=PowerUp.TYPE_MISSILE) {
                new PowerUp(a,px,py).submit(atlas,null);
            } else if (kind==10) {
                double angle=Math.toRadians(a);
                double length=60+Math.min(1,b*.01)*240;
                fx.line(.5*length*Math.cos(angle),.5*length*Math.sin(angle),length,2,a,DANGER,.75);
            } else if (kind==9) {
                fx.glow(0,0,r*3,GOLD,.6);
                fx.ring(r,2.2,GOLD,.82);
                atlas.flash(px,py,r,.8f);
            } else if (kind==6 || kind==8) {
                Color color=kind==8?DANGER:b==1?GOLD:CYAN;
                if (kind==6) {
                    shots++;
                    fx.at(px,py,1,a+90,1).fire(0,6,5,b==1?26:14,color,.88);
                }
                fx.glow(0,0,r*5,color,.88);
                fx.dot(0,0,r*2,color,1);
                fx.dot(0,0,r,Color.WHITE,1);
            }
        }
        if (!host && shots>previousShots) Sfx.FIRE.play();
        previousShots=shots;
    }

    private boolean button(UiCanvas g,String label,int cy,boolean chosen) {
        boolean hover=contains((int)cursor.x,(int)cursor.y,636,cy,360,44);
        drawButton(g,label,636,cy,360,44,hover,chosen);
        return hover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
    }

    private void hud(UiCanvas g) {
        g.setColor(new Color(4,14,32,235));
        g.fillRect(0,0,1273,56);
        g.fillRect(0,656,1273,60);
        for (int i=0;i<4;i++) if (hp[i]>=0) {
            int left=18+312*i;
            drawFitted(g,room.names[i]+"   "+hp[i]+" HP   "+tr("armor")+" "+armor[i],left+140,26,BUTTON_FONT,COLORS[i],286);
            g.setColor(new Color(32,53,78));
            g.fillRoundRect(left,36,280,7,6,6);
            g.setColor(COLORS[i]);
            g.fillRoundRect(left,36,Math.min(280,(int)(280.0*hp[i]/Math.max(1,max[i]))),7,6,6);
            if (hp[i]>0) {
                int cx=Math.max(85,Math.min(1188,x[i])),cy=Math.min(648,y[i]+47);
                drawFitted(g,room.names[i],cx,cy+2,BUTTON_FONT,Color.BLACK,160);
                drawFitted(g,room.names[i],cx,cy,BUTTON_FONT,COLORS[i],160);
            }
        }
        drawFitted(g,tr("wave")+" "+wave+"    "+tr("score")+" "+score,170,694,BUTTON_FONT,TEXT,314);
        drawFitted(g,hp[room.slot]<=0?tr("coop.watch"):tr("coop.rockets")+" "+missiles[room.slot]+"   ·   "+tr(room.friendly?"coop.ffon":"coop.ffoff"),636,694,BUTTON_FONT,COLORS[room.slot],530);
        drawFitted(g,host?tr("coop.pausekey"):tr("coop.quitkey"),1100,694,BUTTON_FONT,MUTED,315);
        if (phase==PLAY) return;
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
            drawPanel(g,636,358,446,host?250:130);
            drawTitle(g,tr("paused"),636,host?310:370,CYAN);
            if (host && button(g,tr("resume"),369,true)) battle.pause();
            if (host && button(g,tr("main_menu"),430,false)) exit=true;
            return;
        }
        drawPanel(g,636,358,540,568);
        drawTitle(g,tr(phase==OVER?"game_over":"coop.level"),636,137,CYAN);
        drawFitted(g,tr("wave")+" "+wave+"    "+tr("score")+" "+score,636,175,BUTTON_FONT,GOLD,450);
        if (phase==LEVEL && hp[room.slot]>0) {
            for (int i=1;i<=3;i++)
                if ((button(g,tr(OPTIONS[i-1]),157+58*i,selection==i) || pressed(Input.Keys.NUM_1+i-1)) && ready==0) selection=i;
            if ((button(g,tr(ready==0?"coop.ready":"coop.wait"),394,ready==0 && selection>0) || pressed(Input.Keys.ENTER)) && selection>0)
                ready=selection;
        } else drawFitted(g,tr(phase==OVER?"coop.result":"coop.watch"),636,290,VALUE_FONT,TEXT,450);
        for (int i=0;i<4;i++) if (hp[i]>=0) {
            String state=phase==OVER?tr("coop.lost"):hp[i]==0?tr("coop.watch"):tr(votes[i]>0?"coop.ready":"coop.picking");
            drawFitted(g,room.names[i]+"   ·   "+state,636,458+33*i,BUTTON_FONT,COLORS[i],450);
        }
        if (phase==OVER && button(g,tr("main_menu"),368,true)) exit=true;
    }
}
