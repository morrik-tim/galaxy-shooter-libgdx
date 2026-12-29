package com.mrtgames.core.rendering.sprites;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.sun.management.ThreadMXBean;
import org.lwjgl.opengl.GL;

import java.awt.Color;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

import static org.lwjgl.opengl.GL33.*;

/** Только искры PickupEffect на HIGH. Кольца и прочие слои одинаковы и исключены из замера. */
public final class ParticleProfile extends ApplicationAdapter {
    private static final int WIDTH=1920, HEIGHT=1080, FRAMES=384, LIFE=32;
    private static final int STRIDE=9, QUADS=16;
    private static final Color BASE=new Color(42,160,193), LIGHT=BASE.brighter();
    private static final double[] DX=new double[8], DY=new double[8];
    static {
        for (int i=0;i<8;i++) {
            double angle = Math.PI*i/4 + Math.PI/8;
            DX[i]=Math.cos(angle);
            DY[i]=Math.sin(angle);
        }
    }

    private static final String VERTEX = """
        attribute vec2 a_position;
        attribute vec2 a_direction;
        attribute vec2 a_corner;
        attribute vec2 a_uv;
        attribute float a_phase;
        uniform mat4 u_projection;
        uniform float u_age;
        uniform vec3 u_color;
        uniform vec3 u_light;
        varying vec4 v_color;
        varying vec2 v_uv;
        void main() {
            float t = mod(u_age - a_phase, 32.0) / 31.2;
            float radius = 7.0 + 29.0*t*(2.0-t);
            vec2 pos = a_position + a_direction*radius + a_corner;
            gl_Position = u_projection * vec4(pos, 0.0, 1.0);
            bool halo = abs(a_corner.x)>3.0;
            float alpha = (halo ? 72.0 : 220.0)*(1.0-t)/255.0;
            vec3 tint = halo ? u_light : u_color;
            v_color = vec4(floor(tint*alpha*255.0)/255.0, floor(alpha*127.5)/127.0);
            v_uv = a_uv;
        }
        """;
    private static final String FRAGMENT = """
        uniform sampler2D u_texture;
        varying vec4 v_color;
        varying vec2 v_uv;
        void main() { gl_FragColor = v_color * texture2D(u_texture, v_uv); }
        """;

    private final ThreadMXBean memory=(ThreadMXBean)ManagementFactory.getThreadMXBean();
    private ShipAtlas atlas;
    private SpriteBatch batch;
    private ShaderProgram shader;
    private Mesh mesh;
    private float[] vertices;
    private int groups;
    private boolean timers, staggered;

    public static void main(String[] args) {
        var config=new Lwjgl3ApplicationConfiguration();
        config.setInitialVisible(false);
        config.setWindowedMode(WIDTH,HEIGHT);
        config.disableAudio(true);
        config.useVsync(false);
        new Lwjgl3Application(new ParticleProfile(),config);
    }

    @Override public void create() {
        timers=GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_timer_query;
        atlas=new ShipAtlas();
        batch=new SpriteBatch();
        batch.getProjectionMatrix().setToOrtho2D(0,0,WIDTH,HEIGHT);
        batch.setBlendFunction(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
        shader=new ShaderProgram(VERTEX,FRAGMENT);
        if (!shader.isCompiled()) throw new IllegalStateException(shader.getLog());
        System.out.println("Renderer: "+glGetString(GL_RENDERER));
        System.out.println("FX,groups,schedule,path,cpuMedianUs,cpuP95Us,cpuP99Us,cpuMeanUs,gpuMeanUs,heapBytesPerFrame,atlasInserts,meshBytes");
        // Первая сцена прогревает оба пути и компиляцию драйвера до основной серии.
        for (int count : new int[]{32,1,8,64,256}) {
            groups=count;
            int quads=groups*QUADS;
            vertices=new float[quads*4*STRIDE];
            mesh=new Mesh(false,quads*4,quads*6,
                    new VertexAttribute(Usage.Position,2,"a_position"),
                    new VertexAttribute(Usage.Generic,2,"a_direction",0),
                    new VertexAttribute(Usage.Generic,2,"a_corner",1),
                    new VertexAttribute(Usage.TextureCoordinates,2,"a_uv"),
                    new VertexAttribute(Usage.Generic,1,"a_phase",2));
            try {
                short[] indices=new short[quads*6];
                for(int q=0;q<quads;q++) {
                    int k=q*6, v=q*4;
                    indices[k]=(short)v; indices[k+1]=(short)(v+1); indices[k+2]=(short)(v+2);
                    indices[k+3]=(short)(v+2); indices[k+4]=(short)(v+3); indices[k+5]=(short)v;
                }
                mesh.setIndices(indices);
                staggered=false;
                build(0);
                if (groups==8 || groups==256) for(int age:new int[]{0,12,27}) compare(age);
                measure(false);
                measure(true);
                if (groups>1) {
                    staggered=true;
                    if (groups==8 || groups==256) for(int age:new int[]{0,12,27}) compare(age);
                    measure(true);
                    measure(false);
                }
            } finally { mesh.dispose(); }
        }
        Gdx.app.exit();
    }

    private static int x(int i, int generation) { return 64 + (i*191+generation*53)%1792; }
    private static int y(int i, int generation) { return 64 + (i*131+generation*71)%952; }

    private int phase(int i) { return staggered ? i*LIFE/groups : 0; }

    /** Перестраиваем сетку только в кадрах, где появились новые вспышки. */
    private void build(int frame) {
        var uv=atlas.dotRegion();
        int k=0;
        for (int i=0;i<groups;i++) for(int n=0;n<8;n++) for(int layer=0;layer<2;layer++) {
            int generation=Math.floorDiv(frame-phase(i),LIFE);
            float half=(layer==0 ? 4f : 2f)*64/60;
            for(int corner=0;corner<4;corner++) {
                boolean left=corner<2, bottom=corner==0 || corner==3;
                vertices[k++]=x(i,generation);
                vertices[k++]=y(i,generation);
                vertices[k++]=(float)DX[n];
                vertices[k++]=(float)DY[n];
                vertices[k++]=left ? -half : half;
                vertices[k++]=bottom ? -half : half;
                vertices[k++]=left ? uv.getU() : uv.getU2();
                vertices[k++]=bottom ? uv.getV2() : uv.getV();
                vertices[k++]=phase(i);
            }
        }
        mesh.setVertices(vertices);
    }

    private void draw(boolean gpu,int frame) {
        int age=frame%LIFE;
        atlas.beginFrame();
        batch.begin();
        if (gpu) {
            if (age==0 || staggered && age%Math.max(1,LIFE/groups)==0) build(frame);
            batch.end();
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
            shader.bind();
            shader.setUniformMatrix("u_projection",batch.getProjectionMatrix());
            shader.setUniformf("u_age",(float)age);
            shader.setUniformf("u_color",BASE.getRed()/255f,BASE.getGreen()/255f,BASE.getBlue()/255f);
            shader.setUniformf("u_light",LIGHT.getRed()/255f,LIGHT.getGreen()/255f,LIGHT.getBlue()/255f);
            shader.setUniformi("u_texture",0);
            atlas.dotRegion().getTexture().bind(0);
            mesh.render(shader,GL_TRIANGLES);
            glDisable(GL_BLEND);
        } else {
            for (int i=0;i<groups;i++) {
                int generation=Math.floorDiv(frame-phase(i),LIFE);
                double t=Math.floorMod(frame-phase(i),LIFE)/31.2;
                double r=7+29*t*(2-t);
                var fx=atlas.effects().at(x(i,generation),y(i,generation),1,0,1);
                for(int n=0;n<8;n++) {
                    fx.dot(DX[n]*r,DY[n]*r,8,LIGHT,72*(1-t)/255);
                    fx.dot(DX[n]*r,DY[n]*r,4,BASE,220*(1-t)/255);
                }
            }
            atlas.draw(batch,0,0);
            batch.end();
        }
    }

    private Pixmap capture(boolean gpu,int age) {
        glClear(GL_COLOR_BUFFER_BIT);
        draw(gpu,age);
        return Pixmap.createFromFrameBuffer(0,0,WIDTH,HEIGHT);
    }

    private void compare(int age) {
        build(age);
        var a=capture(false,age);
        var b=capture(true,age);
        try {
            long sum=0, diff=0;
            for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
                int p=a.getPixel(x,y),q=b.getPixel(x,y);
                for(int shift=8;shift<=24;shift+=8) {
                    int c=p>>>shift&255;
                    sum+=c;
                    diff+=Math.abs(c-(q>>>shift&255));
                }
            }
            if (sum==0 || diff>sum*.02) throw new AssertionError("RGB "+age+" "+diff+"/"+sum);
            System.out.printf(Locale.ROOT,"RGB age %d: %.4f%%%n",age,100.0*diff/sum);
        } finally { a.dispose(); b.dispose(); }
    }

    private void measure(boolean gpu) {
        int[] queries=new int[FRAMES];
        long[] times=new long[FRAMES];
        long bytes=0, elapsed=0;
        if(timers) for(int i=0;i<FRAMES;i++) queries[i]=glGenQueries();
        try {
            int inserts=atlas.insertions();
            for(int i=0;i<FRAMES*2;i++) {
                glClear(GL_COLOR_BUFFER_BIT);
                int f=i-FRAMES;
                if(timers && f>=0) glBeginQuery(GL_TIME_ELAPSED,queries[f]);
                long before=memory.getCurrentThreadAllocatedBytes();
                long start=System.nanoTime();
                draw(gpu,i);
                long duration=System.nanoTime()-start;
                if(f<0) continue;
                times[f]=duration;
                bytes+=memory.getCurrentThreadAllocatedBytes()-before;
                if(timers) glEndQuery(GL_TIME_ELAPSED);
            }
            glFinish();
            if(timers) for(int id:queries) elapsed+=glGetQueryObjectui64(id,GL_QUERY_RESULT);
            if(glGetError()!=GL_NO_ERROR || atlas.resets()!=0) throw new AssertionError("OpenGL / atlas");
            Arrays.sort(times);
            if (groups==32) return;
            System.out.printf(Locale.ROOT,"FX,%d,%s,%s,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%d,%d%n",groups,staggered?"spread":"burst",gpu?"mesh":"batch",
                    times[FRAMES/2]/1e3,times[FRAMES*95/100]/1e3,times[FRAMES*99/100]/1e3,
                    Arrays.stream(times).average().orElseThrow()/1e3,timers?elapsed/(1e3*FRAMES):-1,
                    bytes/FRAMES,atlas.insertions()-inserts,gpu ? vertices.length*4+mesh.getNumIndices()*2 : 0);
        } finally { if(timers) for(int id:queries) glDeleteQueries(id); }
    }

    @Override public void dispose() {
        shader.dispose();
        batch.dispose();
        atlas.dispose();
    }
}
