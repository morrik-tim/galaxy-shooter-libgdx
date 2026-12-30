package com.mrtgames.core.rendering.sprites;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.simulation.CombatClock;
import java.awt.image.BufferedImage;
import java.nio.IntBuffer;
import java.util.IdentityHashMap;

/** Вторая страница повторяет координаты цветового атласа. LOW вообще её не создаёт. */
final class ShipLighting {
    private final IdentityHashMap<Texture,Texture> pages = new IdentityHashMap<>();
    private final IdentityHashMap<TextureRegion,TextureRegion> ready = new IdentityHashMap<>();
    private final float[] flashes = new float[16];
    private int count;
    float thrust,muzzle;

    boolean illuminated(double x,double y,double radius) {
        for (int i=0;i<4*count;i+=4) {
            double dx=flashes[i]-x,dy=flashes[i+1]-y,reach=radius+1/flashes[i+2];
            if (dx*dx+dy*dy<=reach*reach) return true;
        }
        return false;
    }
    private ShaderProgram shader;
    private SurfaceMap baker;
    private boolean disabled;
    private Detail detail;
    private int uploads;

    void begin(Detail quality) {
        count=0;
        thrust=muzzle=0;
        detail=quality;
        if (quality==Detail.LOW && !pages.isEmpty()) releaseMaps();
    }

    void reset(Texture primary) {
        ready.clear();
        // Первая страница могла содержать только эффекты без карт материалов.
        // Даже единственную карту надо освободить, если её цветовую страницу удаляют.
        if (pages.size()>1 || (!pages.isEmpty() && !pages.containsKey(primary))) releaseMaps();
    }

    private void releaseMaps() {
        for (var t:pages.values()) t.dispose();
        pages.clear();
        ready.clear();
        baker=null;
    }

    void dispose() {
        releaseMaps();
        if (shader!=null) shader.dispose();
        shader=null;
    }

    int pageCount() { return pages.size(); }
    int uploads() { return uploads; }
    int lights() { return count; }

    void flash(double x,double y,int size,float life) {
        if (detail!=Detail.HIGH || life<=0) return;
        int slot=4*count;
        float energy=Math.min(1,life)*Math.min(1,size/36f);
        if (count==4) {
            slot=0;
            for (int i=4;i<16;i+=4) if (flashes[i+3]<flashes[slot+3]) slot=i;
            if (energy<=flashes[slot+3]) return;
        } else count++;
        flashes[slot]=(float)x;
        flashes[slot+1]=(float)y;
        flashes[slot+2]=1f/Math.max(72,Math.min(200,size*3));
        flashes[slot+3]=energy;
    }

    private void init() {
        shader=new ShaderProgram(Gdx.files.classpath("shaders/ship.vert"),Gdx.files.classpath("shaders/ship.frag"));
        if (!shader.isCompiled()) throw new IllegalStateException(shader.getLog());
        for (String name:new String[]{"u_player","u_surface","u_sun","u_high","u_pulse","u_count","u_flash[0]"}) {
            if (shader.fetchUniformLocation(name,false)<0) throw new IllegalStateException(name);
        }
    }

    TextureRegion prepare(TextureRegion region, BufferedImage image, IntBuffer buffer) {
        if (disabled || detail==Detail.LOW) return null;
        var cached=ready.get(region);
        if (cached!=null) return cached;
        try {
            if (shader==null) init();
            Texture color=region.getTexture();
            Texture map=pages.get(color);
            if (map==null) {
                map=new Texture(color.getWidth(),color.getHeight(),Pixmap.Format.RGBA8888);
                pages.put(color,map);
                map.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
                checkGl();
            }
            if (baker==null) baker=new SurfaceMap();
            baker.bake(image,buffer);
            map.bind();
            int x=Math.round(region.getU()*color.getWidth()), y=Math.round(region.getV2()*color.getHeight());
            Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D,0,x-1,y-1,image.getWidth()+2,image.getHeight()+2,
                    0x80E1,GL20.GL_UNSIGNED_BYTE,buffer);
            checkGl();
            // Отрицательный U помечает корпус. Вершины эффектов используют обычные UV и RGBA.
            var lit=new TextureRegion();
            lit.setTexture(color);
            lit.setRegion(-region.getU(),region.getV(),-region.getU2(),region.getV2());
            ready.put(region,lit);
            uploads++;
            return lit;
        } catch (RuntimeException ex) {
            disabled=true;
            boolean failedCompile=shader!=null && !shader.isCompiled();
            dispose();
            // При отказе компилятора LibGDX может удалить дескриптор -1. Не переносим
            // ошибку удаления на следующую проверку выделения текстуры.
            if (failedCompile) Gdx.gl.glGetError();
            Gdx.app.error("ShipLighting","Освещение отключено, используется стандартный шейдер",ex);
            return null;
        }
    }

    private static void checkGl() {
        int error=Gdx.gl.glGetError();
        if (error!=GL20.GL_NO_ERROR) throw new IllegalStateException("GL "+error);
    }

    boolean available() { return !ready.isEmpty(); }

    void start(SpriteBatch batch,float dx,float dy) {
        batch.setShader(shader);
        double time=CombatClock.nanos()*1e-9;
        shader.setUniformi("u_surface",1);
        shader.setUniformf("u_player",thrust,muzzle);
        shader.setUniformf("u_sun",.60f*(float)Math.cos(time*.32),.60f*(float)Math.sin(time*.32),.8f);
        shader.setUniformf("u_pulse",.5f+.5f*(float)Math.sin(time*5));
        shader.setUniformi("u_high",detail==Detail.HIGH ? 1 : 0);
        shader.setUniformi("u_count",count);
        if (count>0) {
            for (int i=0;i<4*count;i+=4) {
                flashes[i]+=dx;
                flashes[i+1]+=dy;
            }
            shader.setUniform4fv("u_flash[0]",flashes,0,4*count);
            for (int i=0;i<4*count;i+=4) {
                flashes[i]-=dx;
                flashes[i+1]-=dy;
            }
        }
    }

    void bind(SpriteBatch batch,Texture page) {
        batch.flush();
        Texture map=pages.get(page);
        (map==null ? page : map).bind(1);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
    }
}
