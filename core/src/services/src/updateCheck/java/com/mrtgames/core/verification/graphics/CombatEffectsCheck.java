package com.mrtgames.core.verification.graphics;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.mrtgames.core.effects.*;
import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.spawning.ShipSpec;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Set;
import static com.mrtgames.core.coop.GamePanel.*;

/** Проверяем реальные пиксели атласа, в том числе разрезание текстуры по секторам. */
final class CombatEffectsCheck {
    static void run() {
        Gdx.gl.glViewport(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        var atlas = new ShipAtlas();
        var batch = new SpriteBatch();
        var camera = new OrthographicCamera();
        camera.setToOrtho(true, 960,540);
        batch.setProjectionMatrix(camera.combined);
        batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
        var g = new BufferedImage(960,540,BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
        var text = new Text(0,200,1700,"+50 AMMO",Color.CYAN);
        var flash = new PickupEffect(220,180,Color.CYAN);
        var marker = new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB_PRE);
        for (int y=0;y<32;y++) for (int x=0;x<32;x++) marker.setRGB(x,y,y<16 ? 0xffff0000 : 0xff00ff00);
        var enemy = new Enemy(new ShipSpec(ShipSpec.Role.TANK,3,ShipSpec.Rarity.ENHANCED,
                Set.of(ShipSpec.Mod.SHIELD),ShipSpec.Boss.NONE,0,45),40);
        for (int k=0;k<110;k++) enemy.update();
        var wreck = enemy.breakup();
        for (int k=0;k<12;k++) wreck.update();
        var ring = new Explosion(340,180,24,60);
        try {
            for (int i=0;i<9;i++) com.mrtgames.core.simulation.EffectClockStep.tick();
            // Проверяем повторный кадр и возврат к прежней сборке без повторной загрузки текстур.
            atlas.beginFrame();
            PlayerArt.draw(g,player,atlas);
            enemy.draw(g,atlas);
            int inserts = atlas.insertions();
            for (int i=0; i<10; i++) {
                atlas.beginFrame();
                PlayerArt.draw(g,player,atlas);
                enemy.draw(g,atlas);
                if (atlas.insertions()!=inserts || atlas.submitted()<2) throw new AssertionError("Ship cache");
            }
            int armor = player.getArmor();
            player.gainArmor(1);
            atlas.beginFrame();
            PlayerArt.draw(g,player,atlas);
            if (player.getArmor()>armor && atlas.insertions()!=inserts+1) throw new AssertionError("Armor module");
            player.resetForNewRun(getGameMode());
            int updated=atlas.insertions();
            atlas.beginFrame();
            PlayerArt.draw(g,player,atlas);
            if (atlas.insertions()!=updated) throw new AssertionError("Reused ship");
            MaterialCheck.run(atlas,batch);
            int previous = 0;
            for (Detail detail : Detail.values()) {
                atlas.beginFrame(detail);
                for (int i=1;i<=16;i++) {
                    var p = new PowerUp(i, 50*i,60);
                    if (i%2==0) p.hitByBullet();
                    if (!p.submit(atlas,g)) throw new AssertionError("Жетон "+i);
                }
                flash.submit(atlas,g);
                ring.submit(atlas,g);
                if (!text.submit(atlas,g) || !wreck.submit(atlas,g)) throw new AssertionError("Карточка или обломки");
                enemy.draw(g,atlas);
                HullDamage.plume(atlas.effects().at(440,180,.7,0,1),4,0);
                player.setUp(true);
                player.setLeft(true);
                PlayerArt.draw(g,player,atlas);
                player.setUp(false);
                player.setLeft(false);
                atlas.fragment(marker,840,380,40,0,1,new double[]{1,-1,1,1});
                atlas.fragment(marker,840,380,40,0,1,new double[]{1,1,-1,1});
                atlas.fragment(marker,840,380,40,0,1,new double[]{-1,1,-1,-1});
                atlas.fragment(marker,840,380,40,0,1,new double[]{-1,-1,1,-1});
                ScreenUtils.clear(0,0,0,1);
                batch.begin();
                atlas.draw(batch,0,0);
                batch.end();
                if (batch.renderCalls!=1 || atlas.fallbacks()!=0) throw new AssertionError("Пакет эффектов");
                if (atlas.submitted()<=previous) throw new AssertionError("Detail count: "+detail);
                previous=atlas.submitted();
                checkPixels(detail);
            }
        } finally {
            g.dispose();
            batch.dispose();
            atlas.dispose();
        }
    }

    private static void checkPixels(Detail detail) {
        int w=Gdx.graphics.getBackBufferWidth(), h=Gdx.graphics.getBackBufferHeight();
        var pixels=Pixmap.createFromFrameBuffer(0,0,w,h);
        try {
            PixmapIO.writePNG(Gdx.files.local(detail==Detail.HIGH ? "effects.png" : "effects-"+detail+".png"),pixels,6,true);
            for (int i=1;i<=16;i++) if (pixel(pixels,50*i,60)==0) throw new AssertionError("Пустой бонус " + i + " при ширине " + fieldWidth());
            if (pixel(pixels,850,360)!=0xff0000 || pixel(pixels,850,400)!=0x00ff00)
                throw new AssertionError("Ориентация обломков");
            if (pixel(pixels,15,160)==0 || pixel(pixels,364,180)==0)
                throw new AssertionError("Карточка у края или взрыв");

        } finally { pixels.dispose(); }
    }

    private static int pixel(Pixmap p,int x,int y) {
        return p.getPixel(x*p.getWidth()/960,p.getHeight()-1-y*p.getHeight()/540)>>>8;
    }
}
