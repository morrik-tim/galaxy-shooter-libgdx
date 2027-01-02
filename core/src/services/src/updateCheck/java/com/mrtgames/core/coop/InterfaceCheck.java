package com.mrtgames.core.coop;

import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.mrtgames.core.screens.menu.EvolutionMenu;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.screens.settings.VersionMenu;

import static com.mrtgames.core.coop.GamePanel.*;

/** Прогон всех экранов без шага симуляции. Повторный кадр не должен загружать уже готовый интерфейс. */
public final class InterfaceCheck {
    private final GalaxyShooterGame game;
    private final GalaxyShooterGame.FrameStats stats = new GalaxyShooterGame.FrameStats();

    /** Воспроизводим синхронный вызов render при восстановлении оконного режима. */
    public static void checkLaunchReentry() {
        var loading=new LaunchScreen();
        var calls=new StringBuilder();
        loading.add("PROFILE",()->{
            calls.append('A');
            if (calls.length()==1) loading.advance(.04f);
        });
        loading.add("PROJECTILES",()->calls.append('B'));
        loading.add("ATLAS",()->calls.append('C'));
        for (int i=0;i<300 && !loading.finished();i++) loading.advance(1f/60);
        if (!loading.finished() || !calls.toString().equals("ABC"))
            throw new AssertionError("Повторная загрузка при resize: "+calls);
    }

    public static void checkReport(GalaxyShooterGame game) {
        var input = Gdx.input.getInputProcessor();
        var previous = states;
        states = STATES.PLAY;
        input.keyDown(com.badlogic.gdx.Input.Keys.F12);
        game.render();
        game.render();
        input.keyUp(com.badlogic.gdx.Input.Keys.F12);
        if (states != STATES.PLAY) throw new AssertionError("Removed manual report shortcut paused combat");
        var image = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        try {
            PixmapIO.writePNG(Gdx.files.local("report.png"), image, 6, true);
            var path = Diagnostics.archive(Diagnostics.snapshot(), image);
            try (var zip = new java.util.zip.ZipFile(path.toFile())) {
                if (zip.size() != 2 || zip.getEntry("diagnostics.txt") == null ||
                        javax.imageio.ImageIO.read(zip.getInputStream(zip.getEntry("game.png"))).getWidth() != image.getWidth())
                    throw new AssertionError("Invalid archive");
            }
            java.nio.file.Files.delete(path);
            var log = Diagnostics.crash(new IllegalStateException("private-value"));
            String text = java.nio.file.Files.readString(log);
            if (text.contains("private-value") || !text.contains("IllegalStateException"))
                throw new AssertionError("Unsafe crash log");
            java.nio.file.Files.delete(log);
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        } finally {
            image.dispose();
            input.keyUp(com.badlogic.gdx.Input.Keys.ESCAPE);
            states = previous;
        }
    }

    public InterfaceCheck(GalaxyShooterGame game) { this.game=game; }

    private int scoreHash;
    private void capture(String name) {
        captureFrame(name);
        if (!name.endsWith("-ru") && Lang.code().equals("en")) {
            Lang.select("ru");
            try { captureFrame(name+"-ru"); }
            finally { Lang.select("en"); }
        }
    }

    private void captureFrame(String name) {
        captureFrame(name, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
    }

    private void captureFrame(String name, int width, int height) {
        game.renderFrame(stats,-1);
        game.renderFrame(stats,-1);
        // Предпросмотр трёх новых корпусов заполняет атлас порциями, не блокируя один кадр.
        for(int warm=0;warm<8 && stats.bytes!=0;warm++) game.renderFrame(stats,-1);
        int glError=Gdx.gl.glGetError();
        if (stats.bytes!=0 || glError!=0) throw new AssertionError(name+" upload="+stats.bytes+" GL="+glError);
        var pixels=Pixmap.createFromFrameBuffer(0,0,width,height);
        try {
            int bright=0;
            for (int y=0;y<pixels.getHeight();y+=2)
                for (int x=0;x<pixels.getWidth();x+=2)
                    if ((pixels.getPixel(x,y)>>>24)>180) bright++;
            if (bright<100) throw new AssertionError("Empty UI: "+name);
            if (name.equals("hud") || name.equals("score")) {
                int w=pixels.getWidth(), h=pixels.getHeight();
                int columns = isHardcoreRun() ? 9 : 8;
                int center=w*7/(2*columns);
                int hash=1;
                for (int y=24*h/frameHeight(); y<44*h/frameHeight(); y++)
                    for (int x=center-30; x<center+30; x++)
                        hash=31*hash+(pixels.getPixel(x,h-1-y)>>>31);
                if (name.equals("score") && hash==scoreHash) throw new AssertionError("Stale score");
                scoreHash=hash;
                int hull=pixels.getPixel(w/(2*columns),h-1-48*h/frameHeight());
                if ((hull>>>24)<150) throw new AssertionError("Hull progress missing");
            }
            PixmapIO.writePNG(Gdx.files.local("ui/"+name+".png"),pixels,2,true);
        } finally { pixels.dispose(); }
    }

    private static void expectDetail(String value) {
        if (!GameSettings.detail().name().equals(value)) throw new AssertionError("Expected "+value);
    }

    private void checkScale() {
        var roles = ShipSpec.Role.values();
        var group = new java.util.ArrayList<Enemy>();
        for (int i=0; i<10; i++) {
            var spec = new ShipSpec(roles[i],1,ShipSpec.Rarity.COMMON,java.util.Set.of(),ShipSpec.Boss.NONE,0,1009L*i+33);
            var e = new Enemy(spec, 25);
            for (int tick=0; tick<50+i*7; tick++) e.update();
            group.add(e);
        }
        enemies.addAll(group);
        var shots = new java.util.ArrayList<Bullet>();
        for (int i=0; i<6; i++)
            shots.add(new Bullet(270,player.getX(),player.getY()-50-i*48,player.progress(),i==5));
        bullets.addAll(shots);
        capture("arena");
        for (int width : new int[]{1280,2560,3840}) {
            game.resize(width,width*9/16);
            if (group.get(0).getR()!=11 || player.getR()!=19 || shots.get(0).getR()!=3)
                throw new AssertionError("16:9 scale");
        }
        game.resize(480,900);
        if (group.get(0).getR()!=8 || player.getR()!=14 || shots.get(0).getR()!=2)
            throw new AssertionError("Portrait scale");
        game.resize(1920,1080);
        if (group.get(0).getR()!=11) throw new AssertionError("Resize round trip");
        bullets.removeAll(shots);
        enemies.removeAll(group);
    }

    /** Проверяем оба ресурса без подстановки английских строк при пропущенном переводе. */
    private static void checkLocales() {
        var english = new java.util.Properties();
        var russian = new java.util.Properties();
        try (var en = Lang.class.getResourceAsStream("/i18n/en.properties");
             var ru = Lang.class.getResourceAsStream("/i18n/ru.properties")) {
            english.load(new java.io.InputStreamReader(en, java.nio.charset.StandardCharsets.UTF_8));
            russian.load(new java.io.InputStreamReader(ru, java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        if (!english.keySet().equals(russian.keySet())) throw new AssertionError("Language keys");
        var format = java.util.regex.Pattern.compile("%[+.0-9]*[fds%]");
        for (String key : english.stringPropertyNames()) {
            String ru = russian.getProperty(key);
            if (ru.isBlank() || ru.contains("�") || !format.matcher(ru).results().map(java.util.regex.MatchResult::group).toList()
                    .equals(format.matcher(english.getProperty(key)).results().map(java.util.regex.MatchResult::group).toList()))
                throw new AssertionError(key);
        }
        for (Part part : Part.values()) {
            String key = "part." + part.name();
            if (!russian.getProperty(key,"").matches(".*[А-ЯЁ].*")) throw new AssertionError(key);
        }
    }

    public void run() {
        checkLocales();
        var before=getSavedProgress();
        states=STATES.MENUDEF;
        capture("main");
        for (int i = 0; i < GameMode.values().length; i++) {
            toggleSelectedMode();
            capture("record-" + getSelectedMode());
        }
        mouseX = 265;
        mouseY = 152;
        leftMouse = true;
        mainMenu.update();
        if (!scores.open()) throw new AssertionError("Scores button");
        capture("scores");
        scores.release(com.badlogic.gdx.Input.Keys.ESCAPE);
        mouseX=132; mouseY=152; leftMouse=true; mainMenu.update(); leftMouse=false;
        if(!GameSettings.open) throw new AssertionError("Career button");
        capture("career-from-main");
        GameSettings.onKeyReleased(com.badlogic.gdx.Input.Keys.ESCAPE);
        if(GameSettings.open) throw new AssertionError("Career returned to settings instead of main menu");
        // Стенд запускается без Launcher. Меню версий требует источника даже для проверки кнопки «Назад».
        VersionMenu.configure(new VersionMenu.Source() {
            public boolean installed() { return true; }
            public java.util.List<VersionMenu.Build> releases(boolean experimental) { return java.util.List.of(); }
        });
        GameSettings.open=true;
        var prefs=Gdx.app.getPreferences("GalaxyShooterSettings");
        prefs.putString("language","en");
        prefs.putString("graphicsQuality","UNKNOWN");
        GameSettings.load();
        if (!GameSettings.detail().name().equals("HIGH")) throw new AssertionError("Default quality");
        capture("settings");
        int settingsSpread=Math.min(260,com.mrtgames.core.ui.UiLayout.availableWidth()/4);
        mouseX = 200+settingsSpread;
        mouseY = 460;
        leftMouse = true;
        GameSettings.update();
        leftMouse = false;
        GameSettings.load();
        if (!com.mrtgames.core.ui.Lang.tr("paused").equals("ПАУЗА")) throw new AssertionError("Language");
        capture("settings-ru");
        GameSettings.open = false;
        capture("main-ru");
        states = STATES.MENU;
        capture("pause-ru");
        states = STATES.MENUDEF;
        GameSettings.open = true;
        leftMouse = true;
        GameSettings.update();
        leftMouse = false;
        if (!com.mrtgames.core.ui.Lang.tr("paused").equals("PAUSED")) throw new AssertionError("English");
        mouseX = 200-settingsSpread;
        mouseY = 460;
        leftMouse = true;
        GameSettings.update();
        leftMouse = false;
        capture("versions");
        GameSettings.onKeyReleased(com.badlogic.gdx.Input.Keys.ESCAPE);
        if (!GameSettings.open) throw new AssertionError("Versions back navigation");
        VersionMenu.configure(null);
        for (String expected : new String[]{"AUTO","LOW","MEDIUM","HIGH"}) {
            mouseX=200+settingsSpread;
            mouseY=295;
            leftMouse=true;
            GameSettings.update();
            leftMouse=false;
            GameSettings.load();
            if (!prefs.getString("graphicsQuality").equals(expected)) throw new AssertionError(expected);
            if (expected.equals("AUTO")) {
                for (int i=0;i<100;i++) GameSettings.sampleFrame(1f/30,true);
                if (!GameSettings.detail().name().equals("MEDIUM")) throw new AssertionError("Automatic quality");
                capture("auto");
                for (int i=0;i<80;i++) GameSettings.sampleFrame(1f/30,true);
                expectDetail("LOW");
                for (int i=0;i<800;i++) GameSettings.sampleFrame(1f/60,false);
                expectDetail("LOW");
                for (int i=0;i<540;i++) GameSettings.sampleFrame(1f/60,true);
                expectDetail("LOW");
                for (int i=0;i<120;i++) GameSettings.sampleFrame(1f/60,true);
                expectDetail("MEDIUM");
                for (int i=0;i<600;i++) GameSettings.sampleFrame(1f/60,true);
                expectDetail("HIGH");
                GameSettings.sampleFrame(.7f,true);
                for (int i=0;i<45;i++) GameSettings.sampleFrame(1f/30,true);
                expectDetail("HIGH");
            } else {
                for (int i=0;i<200;i++) GameSettings.sampleFrame(1f/30,true);
                expectDetail(expected);
            }
        }
        Controls.open=true;
        capture("controls");
        var bindings = com.badlogic.gdx.Gdx.app.getPreferences("GalaxyShooterControls");
        boolean initialMovement = Controls.worldRelative();
        for (boolean choice : new boolean[]{!initialMovement, initialMovement}) {
            mouseX=200;
            mouseY=115;
            leftMouse=true;
            Controls.update();
            leftMouse=false;
            if (Controls.worldRelative()!=choice || bindings.getBoolean("worldRelative",!choice)!=choice)
                throw new AssertionError("Movement mode");
            if (choice) capture("controls-world");
        }
        Controls.open=GameSettings.open=false;
        states=STATES.MENU;
        capture("pause");
        mouseX=200;
        mouseY=494;
        leftMouse=true;
        if (!shipReport.openIfClicked(494)) throw new AssertionError("Report button");
        capture("report");
        String flag = System.setProperty("galaxy.experimental", "true");
        try {
            var original = player.progress().loadout();
            mouseX = 156;
            mouseY = 485;
            shipReport.update();
            capture("stats");
            var testGear = com.mrtgames.core.entities.player.progression.Loadout.STOCK
                    .with(com.mrtgames.core.entities.player.progression.Loadout.Slot.LEFT_WING,
                            com.mrtgames.core.entities.player.progression.Loadout.Part.INFERNO_LEFT_WING);
            player.progress().equip(testGear.damage(com.mrtgames.core.entities.player.progression.Loadout.Slot.LEFT_WING));
            mouseX = 126;
            mouseY = 504;
            shipReport.update();
            capture("loadout");
            player.progress().equip(Loadout.STOCK.with(Slot.NOSE,Part.INCENDIARY).with(Slot.HULL,Part.INFERNO_HULL)
                    .with(Slot.LEFT_WING,Part.DEMOLITION_LEFT_WING).with(Slot.RIGHT_WING,Part.DEMOLITION_RIGHT_WING)
                    .with(Slot.LEFT_SIDE,Part.RICOCHET_LEFT_SIDE).with(Slot.RIGHT_SIDE,Part.RICOCHET_RIGHT_SIDE)
                    .with(Slot.COCKPIT,Part.PLASMA_COCKPIT).with(Slot.STERN,Part.PLASMA_STERN));
            capture("mixed-sets");
            // В пределах реального буфера 1920×1080 проверяем уменьшенные области вывода.
            for (int[] size : new int[][]{{480,900}, {1280,720}, {1024,768}}) {
                game.resize(size[0], size[1]);
                String name = "loadout-" + size[0] + "x" + size[1];
                captureFrame(name, size[0], size[1]);
                Lang.select("ru");
                try { captureFrame(name + "-ru", size[0], size[1]); }
                finally { Lang.select("en"); }
            }
            game.resize(1920,1080);
            mouseX = 81;
            mouseY = 196;
            shipReport.update();
            capture("missile-pod");
            mouseY = 149;
            shipReport.update();
            capture("wing-slot");
            var intact = player.progress().loadout();
            player.progress().damageModule(Slot.LEFT_WING);
            player.progress().damageModule(Slot.LEFT_WING);
            capture("wing-offline");
            player.progress().equip(intact);
            mouseX = 319;
            mouseY = 243;
            shipReport.update();
            capture("hull-slot");
            mouseX = 200;
            mouseY = 495;
            shipReport.update();
            capture("set-links");
            shipReport.close();
            mouseY = 504;
            shipReport.close();
            mouseX = 274;
            shipReport.update();
            capture("refits");
            mouseY = 485;
            mouseX = 282;
            shipReport.update();
            capture("refits-older");
            shipReport.close();
            mouseY = 504;
            mouseX = 126;
            shipReport.update();
            player.progress().equip(original);
            shipReport.close();
            mouseY = 485;
            shipReport.close();
            mouseX = 244;
            shipReport.update();
            mouseX = 200;
            mouseY = 250;
            shipReport.update();
            mouseY = 300;
            shipReport.update();
            capture("parts");
            if (!original.equals(player.progress().loadout())) throw new AssertionError("Preview changed ship");
            mouseY = 470;
            shipReport.update();
            if (player.progress().loadout().massKg() != 30) throw new AssertionError("Parts not applied");
            player.progress().equip(original);
            var prior = player.progress().snapshot();
            player.progress().equip(testGear.upgrade(com.mrtgames.core.entities.player.progression.Loadout.Slot.LEFT_WING));
            player.progress().earn(140, 42);
            if (!player.progress().awaitingPart()) throw new AssertionError("Missing choice");
            states = STATES.PARTS;
            partsMenu = new com.mrtgames.core.screens.menu.PartsMenu(42, player.progress());
            capture("choice");
            var choices = new java.util.HashSet<com.mrtgames.core.entities.player.progression.Loadout>();
            var restored = new com.mrtgames.core.entities.player.progression.ShipProgress();
            restored.restore(getGameMode(), player.progress().snapshot());
            var again = new com.mrtgames.core.screens.menu.PartsMenu(42, restored);
            for (int i=0; i<3; i++) {
                partsMenu.select(i);
                again.select(i);
                if (!choices.add(partsMenu.choice()) || !partsMenu.choice().equals(again.choice())) throw new AssertionError("Offer");
            }
            confirmPart();
            if (states != STATES.PLAY || player.progress().pending() != 0) throw new AssertionError("Reward queue");
            player.progress().restore(getGameMode(), prior);
            states = STATES.REPORT;
        } finally {
            if (flag == null) System.clearProperty("galaxy.experimental");
            else System.setProperty("galaxy.experimental", flag);
        }
        states=STATES.MENU;
        leftMouse=true;
        mouseX=200;
        mouseY=493;
        if (!shipReport.openIfClicked(493)) throw new AssertionError("Open guide");
        mouseY=540;
        shipReport.update();
        capture("guide");
        shipReport.close();
        mouseX=87;
        shipReport.update();
        capture("rivals");
        shipReport.close();
        shipReport.close();
        leftMouse=false;
        states=STATES.EVOLUTION;
        evolutionMenu=new EvolutionMenu(42);
        for(int i=0;i<3;i++) {
            evolutionMenu.select(i); var expected=evolutionMenu.choice(); evolutionMenu.select((i+1)%3);
            mouseX=com.mrtgames.core.ui.ChoiceLayout.x(i); mouseY=com.mrtgames.core.ui.ChoiceLayout.y(150+108*i);
            leftMouse=true; evolutionMenu.update(); leftMouse=false;
            if(evolutionMenu.choice()!=expected) throw new AssertionError("Evolution card hit area "+i);
        }
        evolutionMenu.select(0);
        capture("evolution");
        evolutionMenu=null;
        states=STATES.GAMEOVER;
        scores.finish(GameMode.HARDCORE, 123456, 210);
        var inputProcessor = Gdx.input.getInputProcessor();
        capture("ranking");
        inputProcessor.keyUp(com.badlogic.gdx.Input.Keys.ESCAPE);
        if (scores.open()) throw new AssertionError("Scores navigation");
        capture("game-over");
        mouseX = 200;
        mouseY = 494;
        leftMouse = true;
        if (!shipReport.openIfClicked(494)) throw new AssertionError("Final report");
        mouseY = 485;
        shipReport.update();
        capture("final-build");
        shipReport.close();
        shipReport.close();
        leftMouse = false;
        if (states != STATES.GAMEOVER) throw new AssertionError("Final build navigation");
        states=STATES.CONFIRM_RESTART;
        capture("confirm");
        states=STATES.PLAY;
        capture("hud");
        checkScale();
        player.addScore(1);
        capture("score");
        var model = new com.mrtgames.core.spawning.ShipSpec(
                com.mrtgames.core.spawning.ShipSpec.Role.TANK,3,
                com.mrtgames.core.spawning.ShipSpec.Rarity.COMMON,java.util.Set.of(),
                com.mrtgames.core.spawning.ShipSpec.Boss.FLAGSHIP,0,33);
        var boss = new com.mrtgames.core.entities.enemy.Enemy(model,100);
        int originalSize = enemies.size();
        enemies.add(boss);
        var fire = activeSimulation().fire();
        fire.reset();
        for (int i=0; i<500 && boss.boss().clock()<80; i++) {
            boss.update();
            fire.update(100,false);
            if (boss.boss().clock()==51) {
                if (fire.rays()!=7) throw new AssertionError("Flagship aim");
                capture("boss-aim");
            }
        }
        if (fire.size()==0) throw new AssertionError("Flagship shots");
        capture("boss");
        fire.reset();
        // Флагман во время залпа также выпускает дронов.
        enemies.subList(originalSize, enemies.size()).clear();
        game.resize(480,900);
        capture("compact");
        game.resize(1920,1080);
        if (!wideHud()) throw new AssertionError("HUD layout");
        if (before!=getSavedProgress()) throw new AssertionError("Profile changed");
    }
}
