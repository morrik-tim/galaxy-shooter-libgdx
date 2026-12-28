package com.mrtgames.core.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.mrtgames.core.main.GamePanel;
import java.util.Locale;

/** Общие звуки Lab. В тестах без аудиоустройства воспроизведение не требуется. */
public enum Sfx {
    HOVER(.10f,65), CLICK(.22f,45), BACK(.2f,80), LAUNCH(.32f,300),
    PAUSE(.24f,90), RESUME(.22f,90), UPGRADE(.32f,160),
    FIRE(.34f,35), HIT(.19f,53), BOUNCE(.13f,105), MISSILE(.42f,80),
    DAMAGE(.57f,160), ARMOR(.44f,140), DEAD(.32f,85), DETONATE(.55f,210),
    PICKUP(.24f,75), POWERUP(.29f,100), WAVE(.22f,350), BOSS(.32f,450),
    TELEGRAPH(.22f,220), FOLLOWUP(.28f,220), RAGE(.36f,500),
    CRITICAL(.22f,110), BOSS_STRIKE(.29f,170),
    DEFEAT(.42f,500), ENGINE(.22f,0);

    private static final Sfx[] ALL = values();
    private static float level=1;
    private static long loop=-1;
    private static float throttle;
    private static int hovered;
    private static GamePanel.STATES previous;
    private final float gain;
    private final long interval;
    private long last;
    private int variation;
    private Sound sample;

    Sfx(float gain, int ms) {
        this.gain=gain;
        interval=ms*1_000_000L;
    }

    public static void load() {
        dispose();
        if (Gdx.audio==null) return;
        for (var cue : ALL) {
            String path="com/mrtGames/res/snd/"+cue.name().toLowerCase(Locale.ROOT)+".wav";
            try {
                cue.sample=Gdx.audio.newSound(Gdx.files.classpath(path));
            } catch (RuntimeException error) {
                Gdx.app.error("Audio",path,error);
            }
        }
    }

    private byte sequence;
    public byte sequence() { return sequence; }

    public void play() {
        sequence++;
        if (sample==null || level==0 || this==ENGINE) return;
        long now=System.nanoTime();
        if (last!=0 && now-last<interval) return;
        last=now;
        // Каждый выстрел получает отдельный голос. Хвост предыдущего не обрывается.
        float pitch=1;
        if (this==FIRE || this==HIT || this==DEAD)
            pitch=switch (++variation & 3) { case 1 -> .97f; case 2 -> 1.035f; case 3 -> .99f; default -> 1f; };
        sample.play(gain*level,pitch,0);
    }

    public static void volume(int percent) {
        level=Math.max(0,Math.min(100,percent))*.01f;
        if (level==0) {
            stopEngine();
            for (var cue:ALL) if (cue.sample!=null) cue.sample.stop();
        }
    }

    public static void hover(int button) {
        if (button!=hovered && button!=0 && !GamePanel.leftMouse) HOVER.play();
        hovered=button;
    }

    /** Смена экранов обрабатывается один раз независимо от ввода мышью или клавиатурой. */
    public static void frame(float delta) {
        var state=GamePanel.states;
        if (previous!=state) {
            hovered=0;
            if (previous!=null) {
                switch (state) {
                    case MENU -> PAUSE.play();
                    case MENUDEF -> BACK.play();
                    case REPORT, CONFIRM_RESTART -> CLICK.play();
                    case EVOLUTION, PARTS -> POWERUP.play();
                    case GAMEOVER -> DEFEAT.play();
                    case PLAY -> {
                        if (previous==GamePanel.STATES.MENU) RESUME.play();
                        else if (previous==GamePanel.STATES.PARTS || previous==GamePanel.STATES.EVOLUTION) UPGRADE.play();
                        else LAUNCH.play();
                    }
                }
            }
            previous=state;
        }
        if (state!=GamePanel.STATES.PLAY || level==0 || ENGINE.sample==null) {
            stopEngine();
            return;
        }
        engine(GamePanel.player.engineDemand(),delta);
    }

    public static void engine(float target,float delta) {
        if (level==0 || ENGINE.sample==null) { stopEngine(); return; }
        float response=target>throttle ? 12 : 5;
        throttle+=(target-throttle)*(float)(1-Math.exp(-response*delta));
        if (throttle<.008f && target==0) { stopEngine(); return; }
        float volume=ENGINE.gain*level*throttle;
        float pitch=.78f+.52f*throttle;
        if (loop==-1) loop=ENGINE.sample.loop(volume,pitch,0);
        else {
            ENGINE.sample.setVolume(loop,volume);
            ENGINE.sample.setPitch(loop,pitch);
        }
    }

    public static void stopEngine() {
        if (loop!=-1) ENGINE.sample.stop(loop);
        loop=-1;
        throttle=0;
    }

    public static void dispose() {
        stopEngine();
        previous=null;
        hovered=0;
        for (var cue:ALL) {
            if (cue.sample!=null) cue.sample.dispose();
            cue.sample=null;
            cue.last=0;
        }
    }
}
