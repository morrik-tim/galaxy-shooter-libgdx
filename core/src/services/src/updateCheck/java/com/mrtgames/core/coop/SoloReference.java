package com.mrtgames.core.coop;

import com.badlogic.gdx.*;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.simulation.EffectClockStep;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.ui.Lang;

import java.nio.file.Path;
import java.util.Set;

import static com.mrtgames.core.coop.GamePanel.*;

/** Снимает одиночную игру в настоящем окне нужного размера без продвижения физики. */
public final class SoloReference extends ApplicationAdapter {
    private final GalaxyShooterGame game = new GalaxyShooterGame();
    private final GalaxyShooterGame.FrameStats stats = new GalaxyShooterGame.FrameStats();
    private final int width, height;
    private CoopResizeCheck resizeCheck;

    private SoloReference(int w, int h) { width = w; height = h; }

    public static void main(String[] args) {
        int w = Integer.parseInt(args[0]), h = Integer.parseInt(args[1]);
        Path dir = Path.of("").toAbsolutePath().normalize();
        if (!dir.endsWith(Path.of("solo-reference", w+"x"+h)) ||
                !GameDataDirectory.resolve("progress.sav").getParent().equals(dir))
            throw new IllegalStateException("Нужен изолированный профиль");
        var config = new Lwjgl3ApplicationConfiguration();
        config.setInitialVisible(false);
        config.setDecorated(false);
        config.setWindowedMode(w, h);
        config.setPreferencesConfig("prefs", Files.FileType.Local);
        new Lwjgl3Application(new SoloReference(w,h), config);
    }

    @Override public void create() {
        Gdx.app.getPreferences("GalaxyShooterSettings").putBoolean("fullscreen",false)
                .putBoolean("vsync",false).putString("graphicsQuality","HIGH")
                .putInteger("music",0).putInteger("effects",0);
        game.create();
    }

    @Override public void resize(int w, int h) {
        if (resizeCheck!=null) resizeCheck.resize(w,h);
        else game.resize(w,h);
    }

    @Override public void render() {
        if (game.loading()) { game.render(); return; }
        if (Boolean.getBoolean("coop.resize")) {
            if (resizeCheck==null) {
                Lang.select(Boolean.getBoolean("reference.english") ? "en" : "ru");
                resizeCheck=new CoopResizeCheck(game,width,height);
            }
            if (resizeCheck.advance()) Gdx.app.exit();
            return;
        }
        if (Gdx.graphics.getBackBufferWidth()!=width || Gdx.graphics.getBackBufferHeight()!=height ||
                !GameSettings.detail().name().equals("HIGH") || !profileReady())
            throw new AssertionError("Проверьте размер окна, качество и тестовый профиль");
        if (Boolean.getBoolean("coop.squad")) {
            Lang.select(Boolean.getBoolean("reference.english") ? "en" : "ru");
            SquadProbe.play(game,width,height);
            Gdx.app.exit();
            return;
        }
        boolean wide = width >= 1.3 * height;
        int expected = Math.max(400, (int)Math.round((wide ? 716.0 : 768.0)*width/height));
        if (fieldWidth()!=expected || hudTop()!=(wide ? 56 : 72) || hudBottom()!=(wide ? 60 : 96) || HEIGHT!=600)
            throw new AssertionError("Изменилась геометрия одиночной игры");
        String language = Boolean.getBoolean("reference.english") ? "en" : "ru";
        Lang.select(language);
        states=STATES.MENUDEF;
        leftMouse=false; mainMenu.update();
        capture("main-menu");
        checkDashboard();
        var directory=new CoopDirectory(false);
        try(var host=new CoopRoom(); var guest=new CoopRoom()) {
            var lobby=new CoopLobby(directory,false);
            lobby.host=true; lobby.room=host;
            var peer=new CoopRoom.Peer(); peer.name="Пилот1234567"; peer.accept(CoopRoom.IDLE);
            host.peers.set(1,peer);
            game.drawLobby(lobby::draw);
            saveFrame("lobby-host");
            guest.frame=host.frame; guest.slot=1;
            lobby.room=guest; lobby.host=false;
            game.drawLobby(lobby::draw);
            saveFrame("lobby-guest");
        } catch(java.io.IOException ex) {throw new java.io.UncheckedIOException(ex);}
        GameSettings.open=true;
        capture("settings");
        GameSettings.showCareer();
        capture("career");
        mouseX=200; mouseY=185; leftMouse=true;
        GameSettings.update(); leftMouse=false;
        capture("career-radar-empty");
        try {
            var journal=new com.mrtgames.core.save.PilotCareer(GameSettings.pilotId());
            journal.record(new com.mrtgames.core.save.PilotCareer.Result("00000000-0000-0000-0000-000000000101",BuildInfo.CHANNEL,GameMode.NORMAL,2,900,60,2,1,2,15,36000));
            journal.record(new com.mrtgames.core.save.PilotCareer.Result("00000000-0000-0000-0000-000000000102",BuildInfo.CHANNEL,GameMode.NORMAL,1,600,40,1,1,0,10,36000));
        } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        GameSettings.showCareer();
        capture("career-radar-team");
        mouseX=285; mouseY=150; leftMouse=true;
        GameSettings.update(); leftMouse=false;
        capture("career-radar-solo");
        mouseX=200; mouseY=185; leftMouse=true;
        GameSettings.update(); leftMouse=false;
        capture("career-history");
        GameSettings.onKeyReleased(com.badlogic.gdx.Input.Keys.ESCAPE);
        GameSettings.open=false;
        start(GameMode.NORMAL);
        capture("hud");
        states=STATES.MENU;
        capture("pause-menu");
        GameSettings.open=true;
        capture("pause-settings");
        GameSettings.open=false;
        states=STATES.PLAY;
        int x = fieldWidth()/2;
        for (int i=0; i<3; i++) {
            var spec = new ShipSpec(ShipSpec.Role.SCOUT,1,ShipSpec.Rarity.COMMON,Set.of(),ShipSpec.Boss.NONE,0,33+i);
            var enemy = new Enemy(spec,1);
            enemy.place((i+1)*fieldWidth()/4,120);
            enemies.add(enemy);
        }
        bullets.add(new Bullet(270,x,240,player.progress(),false));
        capture("arena"); measure("arena");
        if (Boolean.getBoolean("coop.reference")) {
            var ring=new Explosion(140,190,8,48);
            explosions.add(ring);
            for (int age=0;age<=20;age++) {
                if (age>0 && ring.update()) explosions.remove(ring);
                if (age==0 || age==6 || age==20) capture("ring-"+age);
            }
        }
        if (player.getArmor()!=1) throw new AssertionError("Normal должен начинаться с пластиной");
        player.takeDamage();
        var blast = new Explosion(x-90,300,8,48);
        explosions.add(blast);
        capture("hit-00");
        for (int t=1; t<=60; t++) {
            EffectClockStep.tick();
            if (explosions.contains(blast) && blast.update()) explosions.remove(blast);
            if (t==6 || t==30 || t==60) capture("hit-"+t);
        }
        for (int t=61; t<=90; t++) EffectClockStep.tick();
        if (player.getArmor()!=0) throw new AssertionError("Броня не израсходована");
        var hp = player.progress().hp();
        player.takeDamage();
        if (player.progress().hp()>=hp) throw new AssertionError("Нет урона по корпусу");
        capture("hull");
        start(GameMode.HARDCORE);
        capture("hardcore");
        checkSoloCareer();
        start(GameMode.HARDCORE);
        System.out.printf("Solo %dx%d HIGH %s | %dx600 | HUD %d/%d%n",width,height,language,fieldWidth(),hudTop(),hudBottom());
        if (Boolean.getBoolean("coop.hostProfile")) CoopHostProfile.run(game,width,height);
        if (Boolean.getBoolean("coop.trace")) CoopTraceProbe.run(game,width,height);
        if (Boolean.getBoolean("coop.reference")) {
            try { CoopReference.run(game,width,height); }
            catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        Gdx.app.exit();
    }

    private static void checkSoloCareer() {
        try {
            var career=new com.mrtgames.core.save.PilotCareer(GameSettings.pilotId());
            long before=career.totals(BuildInfo.CHANNEL,GameMode.HARDCORE,false).runs();
            long seed=activeSimulation().runSeed();
            for (int i=0;i<5;i++) activeSimulation().update();
            activeSimulation().beginWave(2);
            if (career.checkpointTicks(career.soloId(seed),2)!=5)
                throw new AssertionError("Solo checkpoint clock missing");
            finishSolo();
            if (career.totals(BuildInfo.CHANNEL,GameMode.HARDCORE,false).runs()!=before+1)
                throw new AssertionError("Solo career completion duplicated or missing");
            start(GameMode.HARDCORE);
            activeSimulation().resumeAtWave(2,com.mrtgames.core.spawning.rivals.RivalFleet.EMPTY,seed);
            activeSimulation().update();
            if (career.checkpointTicks(career.soloId(seed),2)!=5)
                throw new AssertionError("Solo checkpoint clock lost on resume");
            finishSolo();
            if (career.totals(BuildInfo.CHANNEL,GameMode.HARDCORE,false).runs()!=before+1)
                throw new AssertionError("Replayed solo save duplicated career");
            start(GameMode.HARDCORE);
            activeSimulation().markPractice();
            finishSolo();
            if (career.totals(BuildInfo.CHANNEL,GameMode.HARDCORE,false).runs()!=before+1)
                throw new AssertionError("Practice entered career");
            System.out.println("Solo career: completion, checkpoint timer, replay deduplication and practice exclusion passed");
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    private static void finishSolo() {
        for (int n=0;n<100 && !player.isDead();n++) player.loseLife();
        activeSimulation().update();
        activeSimulation().update();
    }

    private static void start(GameMode mode) {
        for (int i=0; i<GameMode.values().length && getSelectedMode()!=mode; i++) toggleSelectedMode();
        restartRun();
        if (states!=STATES.PLAY || getGameMode()!=mode) throw new AssertionError(mode);
    }

    private void checkDashboard() {
        var original=GameSettings.rankings();
        int[] requests={0,0};
        GameSettings.rankings(new com.mrtgames.core.save.Rankings() {
            public void enable(boolean on) {}
            public boolean enqueue(GameMode m,int n,com.mrtgames.core.save.ArcadeScores.Entry entry) {return false;}
            public void top(GameMode m,int n,java.util.function.Consumer<java.util.List<Row>> callback) {
                requests[0]++; requests[1]=n;
                callback.accept(java.util.List.of(new Row(new com.mrtgames.core.save.ArcadeScores.Entry("Пилот1234567",12345678,99),true)));
            }
        });
        try {
            for(int w:new int[]{480,1024,1920,width}) {
                int h=w==480?900:w==1024?768:1080;
                game.resize(w,h);
                boolean wide=w*3>=4*h;
                if(wide) {
                    int spread=Math.min(360,(Math.round(600f*w/h)-64)/3),left=200-spread;
                    int count=requests[0];
                    click(left+50,168); click(left,202); click(left,364);
                    if(requests[0]!=count+3 || requests[1]!=2) throw new AssertionError("Online filters "+w);
                    if(w==width) capture("dashboard-online");
                    click(left-50,168); click(left,401);
                    if(!scores.open()) throw new AssertionError("Dashboard scores");
                    scores.release(Input.Keys.ESCAPE);
                    click(200+spread,401);
                } else click(132,182);
                if(!GameSettings.open) throw new AssertionError("Career after resize "+w);
                GameSettings.onKeyReleased(Input.Keys.ESCAPE);
                if(GameSettings.open) throw new AssertionError("Career back");
                click(265,wide?152:182);
                if(!scores.open()) throw new AssertionError("Scores after resize");
                scores.release(Input.Keys.ESCAPE);
            }
            click(200,getSavedProgress()==null?424:461);
            if(!com.mrtgames.core.screens.menu.MainMenu.coopRequested) throw new AssertionError("Coop menu after resize");
            com.mrtgames.core.screens.menu.MainMenu.coopRequested=false;
            measure("menu");
        } finally {GameSettings.rankings(original);}
    }
    private static void click(int x,int y) {
        mouseX=x; mouseY=y; leftMouse=true; mainMenu.update(); leftMouse=false;
    }
    private void measure(String scene) {
        for(int i=0;i<20;i++) game.renderFrame(stats,-1);
        Gdx.gl.glFinish();
        long start=System.nanoTime();
        for(int i=0;i<120;i++) game.renderFrame(stats,-1);
        Gdx.gl.glFinish();
        System.out.println(scene+" "+width+" "+Lang.code()+" render FPS "+(120_000_000_000L/(System.nanoTime()-start)));
    }
    private void capture(String name) {
        game.renderFrame(stats,-1);
        saveFrame(name);
    }

    private void saveFrame(String name) {
        var pixels = Pixmap.createFromFrameBuffer(0,0,width,height);
        try {
            if (Gdx.gl.glGetError()!=0) throw new AssertionError(name);
            // Проба внутри поля вдали от объектов и подписей.
            int red = 0;
            for (int y=0; y<16; y++)
                for (int x=0; x<16; x++) red += pixels.getPixel(width/8+x,height/2+y) >>> 24;
            red /= 256;
            if ((name.equals("hit-00") && red<65) || (name.equals("hit-60") && red>60))
                throw new AssertionError("Вспышка поля " + name + " R=" + red);
            PixmapIO.writePNG(Gdx.files.local(name+".png"),pixels,4,true);
        } finally { pixels.dispose(); }
    }

    @Override public void dispose() {
        if (resizeCheck!=null) resizeCheck.close();
        game.dispose();
    }
}
