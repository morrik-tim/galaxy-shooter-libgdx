package com.mrtgames.core.verification.graphics;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.ScreenUtils;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.PlayerDesign;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.rendering.sprites.ShipAssembly;
import com.mrtgames.core.rendering.sprites.ShipAtlas;

/** Читаем результат работы GLSL с видеокарты, включая горячую смену качества. */
final class MaterialCheck {
    static void run(ShipAtlas atlas, SpriteBatch batch) {
        var design=new PlayerDesign(Evolution.Hull.OVERDRIVE,2,4,5,4,3,2,2,3,com.mrtgames.core.entities.player.progression.Loadout.STOCK);
        var skin=ShipAssembly.bake(128,32,g->PlayerArt.drawPreview(g,design));
        var damaged=HullDamage.sprite(skin,3);
        var original=batch.getShader();
        int w=Gdx.graphics.getBackBufferWidth(), h=Gdx.graphics.getBackBufferHeight();
        int strip=h/3;
        var sheet=new Pixmap(w,strip*3,Pixmap.Format.RGBA8888);
        try {
            int row=0, uploads=0;
            for (var level : new Detail[]{Detail.LOW,Detail.MEDIUM,Detail.HIGH}) {
                atlas.beginFrame(level);
                for (int i=0;i<5;i++)
                    atlas.hull(i==4 ? damaged : skin,96+i*192,270,86,i==3 ? 60 : 0,1,i==4 ? 3 : 0,i==1);
                for (int i=1;i<=6;i++) atlas.flash(480,270,52,i/6f);
                if (atlas.lights()!=(level==Detail.HIGH ? 4 : 0)) throw new AssertionError("Lights");
                if (atlas.materialPages()!=(level==Detail.LOW ? 0 : 1)) throw new AssertionError("Maps");
                if (level==Detail.MEDIUM) uploads=atlas.materialUploads();
                if (level==Detail.HIGH && uploads!=atlas.materialUploads()) throw new AssertionError("Cache");
                ScreenUtils.clear(.02f,.045f,.095f,1);
                batch.begin();
                atlas.draw(batch,0,0);
                batch.end();
                if (batch.getShader()!=original || batch.renderCalls!=1) throw new AssertionError("Batch");
                var pixels=Pixmap.createFromFrameBuffer(0,(h-strip)/2,w,strip);
                sheet.drawPixmap(pixels,0,(2-row++)*strip);
                pixels.dispose();
            }
            PixmapIO.writePNG(Gdx.files.local("materials.png"),sheet,6,true);
            long heat=0,light=0,difference=0;
            int step=w/5;
            for (int y=0;y<strip;y++) for (int x=0;x<step;x++) {
                int mid=sheet.getPixel(x,y+strip)>>>24;
                difference+=Math.abs(mid-(sheet.getPixel(x,y+2*strip)>>>24));
                heat+=(sheet.getPixel(x+step,y+strip)>>>24)-mid;
                light+=(sheet.getPixel(x+2*step,y)>>>24)-(sheet.getPixel(x+2*step,y+strip)>>>24);
            }
            if (heat<1000 || light<1000 || difference<1000)
                throw new AssertionError("Material response "+heat+" "+light+" "+difference);
        } finally { sheet.dispose(); }
        atlas.beginFrame(Detail.LOW);
        if (atlas.materialPages()!=0 || Gdx.gl.glGetError()!=0) throw new AssertionError("LOW");
        checkFlight(atlas,batch,skin);
        checkAtlasLimit(skin,batch);
        fallback(batch,skin);
        spill(batch);
        System.out.println("Material checks passed on "+Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    private static void checkFlight(ShipAtlas atlas,SpriteBatch batch,java.awt.image.BufferedImage skin) {
        int w=Gdx.graphics.getBackBufferWidth(), h=Gdx.graphics.getBackBufferHeight();
        long[] light=new long[3];
        atlas.beginFrame(Detail.HIGH);
        atlas.preload(skin);
        int uploads=atlas.materialUploads();
        if (atlas.submitted()!=0) throw new AssertionError("Preload drew a sprite");
        for (int i=0;i<3;i++) {
            atlas.beginFrame(Detail.HIGH);
            atlas.hull(skin,480,270,95,0,1,0,false);
            atlas.playerLights(i==1 ? 1 : 0,i==2 ? 1 : 0);
            atlas.shield(240,270,80,i==1 ? 180 : 0,1,true);
            ScreenUtils.clear(0,0,0,1);
            batch.begin();
            atlas.draw(batch,0,0);
            batch.end();
            var pixels=Pixmap.createFromFrameBuffer(0,0,w,h);
            try {
                int left=pixels.getPixel(w/6,h/2)>>>24, right=pixels.getPixel(w/3,h/2)>>>24;
                if ((i==1 ? left-right : right-left)<60) throw new AssertionError("Shield direction "+left+" "+right);
                for (int y=h/3;y<2*h/3;y++) for (int x=2*w/5;x<3*w/5;x++)
                    light[i]+=pixels.getPixel(x,y)>>>24;
            } finally { pixels.dispose(); }
        }
        if (light[1]<=light[0] || light[2]<=light[0] || uploads!=atlas.materialUploads())
            throw new AssertionError("Engine and muzzle "+java.util.Arrays.toString(light));
    }

    private static void fallback(SpriteBatch batch,java.awt.image.BufferedImage image) {
        var atlas=new ShipAtlas();
        var previous=ShaderProgram.prependFragmentCode;
        try {
            // Имитируем драйвер, отвергнувший пользовательский шейдер.
            ShaderProgram.prependFragmentCode="#error MaterialCheck\n";
            atlas.beginFrame(Detail.HIGH);
            atlas.hull(image,480,270,90,0,1,0,false);
            ScreenUtils.clear(0,0,0,1);
            batch.begin();
            atlas.draw(batch,0,0);
            batch.end();
            var center=Pixmap.createFromFrameBuffer(Gdx.graphics.getBackBufferWidth()/2,
                    Gdx.graphics.getBackBufferHeight()/2,1,1);
            try {
                if (atlas.materialPages()!=0 || center.getPixel(0,0)>>>8==0)
                    throw new AssertionError("Shader fallback");
            } finally { center.dispose(); }
        } finally {
            ShaderProgram.prependFragmentCode=previous;
            atlas.dispose();
        }
    }

    /** Первая страница занята обычными спрайтами, карта материала нужна лишь на резервной. */
    private static void checkAtlasLimit(java.awt.image.BufferedImage skin, SpriteBatch batch) {
        var atlas = new ShipAtlas(true);
        try {
            atlas.beginFrame(Detail.HIGH);
            int page = 2048 * 2048;
            int accepted = 0;
            var scene = new java.util.ArrayList<java.awt.image.BufferedImage>();
            for (int i=0; i<40; i++) {
                var image = new java.awt.image.BufferedImage(512,512,java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
                boolean ok;
                if (i>=38) {
                    var g=image.createGraphics();
                    g.setColor(i==38 ? java.awt.Color.RED : java.awt.Color.GREEN);
                    g.fillRect(0,0,512,512);
                    g.dispose();
                    ok=atlas.hull(image,i==38 ? 240 : 720,270,45,0,1,0,false);
                } else ok = i==10 ? atlas.hull(image,0,0,10,0,1,0,false) : atlas.submit(image,0,0,10,0,1);
                if (!ok) throw new AssertionError("Потерян корпус " + i);
                if (i<28) scene.add(image);
                accepted++;
            }
            if (accepted-atlas.fallbacks()<28 || atlas.fallbacks()<2 || atlas.materialPages()!=1 || atlas.texturePixels()!=5*page)
                throw new AssertionError("Лимит цветовых страниц, принято " + accepted);
            ScreenUtils.clear(0,0,0,1);
            batch.begin();
            atlas.draw(batch,0,0);
            batch.end();
            int width=Gdx.graphics.getBackBufferWidth();
            var strip=Pixmap.createFromFrameBuffer(0,Gdx.graphics.getBackBufferHeight()/2,width,1);
            try {
                if ((strip.getPixel(width/4,0)>>>8)!=0xff0000 || (strip.getPixel(3*width/4,0)>>>8)!=0x00ff00)
                    throw new AssertionError("Резервная ячейка потеряла цвет или порядок кораблей");
            } finally { strip.dispose(); }
            atlas.beginFrame(Detail.HIGH);
            if (atlas.resets()!=1 || atlas.materialPages()!=0 || atlas.texturePixels()!=page)
                throw new AssertionError("Перепаковка оставила карту удалённой страницы");
            if (!atlas.hull(skin,0,0,10,0,1,0,false) || atlas.materialPages()!=1 || Gdx.gl.glGetError()!=0)
                throw new AssertionError("Повторная загрузка материала после перепаковки");
            for (int frame=0; frame<3; frame++) {
                int resets = atlas.resets(), uploads = atlas.insertions();
                atlas.beginFrame(Detail.HIGH);
                for (var image : scene)
                    if (!atlas.submit(image,0,0,10,0,1)) throw new AssertionError("Сцена из 28 корпусов");
                if (frame==2 && (atlas.resets()!=resets || atlas.insertions()!=uploads))
                    throw new AssertionError("Неизменная сцена повторно загружена на GPU");
            }
        } finally { atlas.dispose(); }
    }

    private static void spill(SpriteBatch batch) {
        var atlas=new ShipAtlas(true);
        try {
            atlas.beginFrame(Detail.HIGH);
            for (int i=0;i<11;i++) {
                var image=ShipAssembly.bake(512,100,g->{
                    g.setColor(java.awt.Color.BLUE);
                    g.fillOval(-35,-35,70,70);
                });
                atlas.hull(image,40+80*i,200,30,i*10,1,0,false);
            }
            batch.begin();
            atlas.draw(batch,0,0);
            batch.end();
            if (atlas.materialPages()!=2 || batch.renderCalls!=2) throw new AssertionError("Page switch");
            atlas.beginFrame(Detail.LOW);
            if (atlas.materialPages()!=0 || Gdx.gl.glGetError()!=0) throw new AssertionError("Page cleanup");
        } finally { atlas.dispose(); }
    }
}
