package com.mrtgames.core.main;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.mrtgames.core.screens.menu.EvolutionMenu;
import com.mrtgames.core.screens.settings.Controls;
import com.mrtgames.core.screens.settings.GameSettings;

import static com.mrtgames.core.main.GamePanel.*;

/** Прогон всех экранов без шага симуляции. Повторный кадр не должен загружать уже готовый интерфейс. */
public final class InterfaceCheck {
    private final GalaxyShooterGame game;
    private final GalaxyShooterGame.FrameStats stats = new GalaxyShooterGame.FrameStats();

    public InterfaceCheck(GalaxyShooterGame game) { this.game=game; }

    private int scoreHash;
    private void capture(String name) {
        game.renderFrame(stats,-1);
        game.renderFrame(stats,-1);
        if (stats.bytes!=0 || Gdx.gl.glGetError()!=0) throw new AssertionError(name);
        var pixels=Pixmap.createFromFrameBuffer(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        try {
            int bright=0;
            for (int y=0;y<pixels.getHeight();y+=2)
                for (int x=0;x<pixels.getWidth();x+=2)
                    if ((pixels.getPixel(x,y)>>>24)>180) bright++;
            if (bright<100) throw new AssertionError("Empty UI: "+name);
            if (name.equals("hud") || name.equals("score")) {
                int w=pixels.getWidth(), h=pixels.getHeight();
                int center=w*7/(isHardcoreRun()?16:14);
                int hash=1;
                for (int y=24*h/frameHeight(); y<44*h/frameHeight(); y++)
                    for (int x=center-30; x<center+30; x++)
                        hash=31*hash+(pixels.getPixel(x,h-1-y)>>>31);
                if (name.equals("score") && hash==scoreHash) throw new AssertionError("Stale score");
                scoreHash=hash;
                int hull=pixels.getPixel(w/(isHardcoreRun()?16:14),h-1-48*h/frameHeight());
                if ((hull>>>24)<150) throw new AssertionError("Hull progress missing");
            }
            PixmapIO.writePNG(Gdx.files.local("ui/"+name+".png"),pixels,2,true);
        } finally { pixels.dispose(); }
    }

    public void run() {
        var before=getSavedProgress();
        states=STATES.MENUDEF;
        capture("main");
        GameSettings.open=true;
        capture("settings");
        Controls.open=true;
        capture("controls");
        Controls.open=GameSettings.open=false;
        states=STATES.MENU;
        capture("pause");
        mouseX=200;
        mouseY=494;
        leftMouse=true;
        if (!shipReport.openIfClicked(494)) throw new AssertionError("Report button");
        capture("report");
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
        capture("evolution");
        evolutionMenu=null;
        states=STATES.GAMEOVER;
        capture("game-over");
        states=STATES.CONFIRM_RESTART;
        capture("confirm");
        states=STATES.PLAY;
        capture("hud");
        player.gainScore();
        capture("score");
        var model = new com.mrtgames.core.spawning.ShipSpec(
                com.mrtgames.core.spawning.ShipSpec.Role.TANK,3,
                com.mrtgames.core.spawning.ShipSpec.Rarity.COMMON,java.util.Set.of(),
                com.mrtgames.core.spawning.ShipSpec.Boss.FLAGSHIP,0,33);
        var boss = new com.mrtgames.core.entities.enemy.Enemy(model,100);
        for (int i=0;i<180;i++) boss.update();
        enemies.add(boss);
        capture("boss");
        enemies.remove(boss);
        game.resize(480,900);
        capture("compact");
        game.resize(1920,1080);
        if (!wideHud()) throw new AssertionError("HUD layout");
        if (before!=getSavedProgress()) throw new AssertionError("Profile changed");
    }
}
