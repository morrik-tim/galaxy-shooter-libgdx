package com.mrtgames.core.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;

import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.function.Consumer;

/** Координаты интерфейса остаются логическими. На GPU передаются только новые маски и глифы. */
public final class UiCanvas implements Disposable {
    private static final int SIZE = 2048, BGRA = 0x80E1;
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private final Graphics2D metrics = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
    private final HashMap<Object,Tile> tiles = new HashMap<>();
    private final HashMap<Font,HashMap<Character,Glyph>> fonts = new HashMap<>();
    private final HashMap<Integer,Row> rows = new HashMap<>();
    private final SpriteBatch batch;
    private final Matrix4 originalTransform=new Matrix4(), scaledTransform=new Matrix4();
    private Viewport field;
    private final Texture texture;
    private final IntBuffer pixels;
    private int bottom, density = 2;
    private float tx, ty;
    private Color color = Color.WHITE;
    private Paint paint = color;
    private Font font = UiTheme.BODY_FONT;
    private static final BasicStroke DEFAULT_STROKE = new BasicStroke(1);
    private BasicStroke stroke = DEFAULT_STROKE;
    private long bytes, uploadNanos;

    private record Tile(int x, int y, int w, int h) {}
    private record Glyph(Tile tile, float left, float top, float advance) {}
    private record Box(int w, int h, int arc, float border, Color top, Color bottom) {}
    private static final class Row { int x,y; }

    /** Без контекста OpenGL тесты проходят ту же раскладку и логику экранов. */
    public UiCanvas(SpriteBatch batch) {
        this.batch = batch;
        metrics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        texture = batch == null ? null : new Texture(SIZE,SIZE,Pixmap.Format.RGBA8888);
        pixels = batch == null ? null : BufferUtils.newIntBuffer(514*514);
        if (texture != null) texture.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
    }

    private float opacity=1;

    public void setOpacity(float opacity) { this.opacity=opacity; }

    public void begin(float scale) {
        opacity=1;
        tx = ty = 0;
        setColor(Color.WHITE);
        font = UiTheme.BODY_FONT;
        stroke = DEFAULT_STROKE;
        bytes = uploadNanos = 0;
        int next = Math.max(2,Math.min(4,Math.round(scale)));
        if (density != next) {
            density = next;
            clear();
        }
    }

    public void setFieldViewport(Viewport field) { this.field = field; }

    public void beginHudScale(float scale) {
        originalTransform.set(batch.getTransformMatrix());
        batch.setTransformMatrix(scaledTransform.set(originalTransform).scale(scale,scale,1));
    }

    public void endHudScale() { batch.setTransformMatrix(originalTransform); }

    /** Подписи боссов и соперников у границы не попадают на полосы HUD. */
    public void beginLabels(int top, int bottom) {
        if (field == null) return;
        float scale = field.getScreenHeight() / field.getWorldHeight();
        int lower = Math.round(bottom * scale);
        batch.flush();
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        HdpiUtils.glScissor(field.getScreenX(),field.getScreenY()+lower,field.getScreenWidth(),
                field.getScreenHeight()-Math.round(top*scale)-lower);
    }

    public void endLabels() {
        if (field == null) return;
        batch.flush();
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
    }

    public long bytes() { return bytes; }
    public long uploadNanos() { return uploadNanos; }
    public int texturePixels() { return SIZE*SIZE; }
    public void translate(double x,double y) { tx+=x; ty+=y; }
    public Color getColor() { return color; }
    public void setColor(Color value) { color=value; paint=value; }
    public Paint getPaint() { return paint; }
    public void setPaint(Paint value) { if (value instanceof Color c) setColor(c); else paint=value; }
    public Stroke getStroke() { return stroke; }
    public void setStroke(Stroke value) { stroke=(BasicStroke)value; }
    public Font getFont() { return font; }
    public void setFont(Font value) { font=value; }
    public FontMetrics getFontMetrics(Font value) { return metrics.getFontMetrics(value); }
    public FontMetrics getFontMetrics() { return getFontMetrics(font); }

    /** После заставки возвращаем место крупных одноразовых иллюстраций под глифы и карточки. */
    public void finishLaunch() {
        if (batch.isDrawing()) throw new IllegalStateException("Незакрытый пакет заставки");
        clear();
        // Заполняем очищенный атлас буквами меню перед первым интерактивным кадром.
        for (var face:new Font[]{UiTheme.BUTTON_FONT, UiTheme.LABEL_FONT}) {
            font=face;
            for (char c='A'; c<='Z'; c++) glyph(c);
            for (char c='0'; c<='9'; c++) glyph(c);
        }
        font=UiTheme.BODY_FONT;
    }

    private void clear() {
        tiles.clear();
        fonts.clear();
        rows.clear();
        bottom=0;
    }

    /** Для мелких букв и крупных превью используем разные ряды. Перед переиспользованием завершаем пакет. */
    private Tile upload(int w,int h,Consumer<Graphics2D> painter) {
        int pitch = (h+17)&~15;
        Row row = rows.get(pitch);
        if (row==null || row.x+w+2>SIZE) {
            if (bottom+pitch>SIZE) {
                batch.flush();
                clear();
            }
            row=new Row();
            row.y=bottom;
            bottom+=pitch;
            rows.put(pitch,row);
        }
        var image=new BufferedImage(w+2,h+2,BufferedImage.TYPE_INT_ARGB_PRE);
        var g=image.createGraphics();
        try {
            g.translate(1,1);
            g.setColor(Color.WHITE);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
            painter.accept(g);
        } finally { g.dispose(); }
        long start=System.nanoTime();
        pixels.clear();
        pixels.put(((DataBufferInt)image.getRaster().getDataBuffer()).getData()).flip();
        texture.bind();
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D,0,row.x,row.y,w+2,h+2,BGRA,GL20.GL_UNSIGNED_BYTE,pixels);
        bytes+=4L*(w+2)*(h+2);
        uploadNanos+=System.nanoTime()-start;
        var tile=new Tile(row.x+1,row.y+1,w,h);
        row.x+=w+2;
        return tile;
    }

    private void tint(Color c) {
        float a=opacity*c.getAlpha()/255f;
        batch.setColor(c.getRed()*a/255,c.getGreen()*a/255,c.getBlue()*a/255,a);
    }

    private void draw(Tile t,float x,float y,float w,float h) {
        batch.draw(texture,tx+x,ty+y,w,h,t.x/(float)SIZE,t.y/(float)SIZE,
                (t.x+t.w)/(float)SIZE,(t.y+t.h)/(float)SIZE);
    }

    private Glyph glyph(char ch) {
        var table=fonts.computeIfAbsent(font,f -> new HashMap<>());
        var result=table.get(ch);
        if (result!=null) return result;
        var vector=font.createGlyphVector(FRC,new char[]{ch});
        var rect=vector.getVisualBounds();
        float advance=vector.getGlyphMetrics(0).getAdvance();
        if (rect.isEmpty()) result=new Glyph(null,0,0,advance);
        else {
            int left=(int)Math.floor(rect.getX()*density)-2, top=(int)Math.floor(rect.getY()*density)-2;
            int w=(int)Math.ceil(rect.getMaxX()*density)-left+2, h=(int)Math.ceil(rect.getMaxY()*density)-top+2;
            var tile=upload(w,h,g -> {
                g.translate(-left,-top);
                g.scale(density,density);
                g.drawGlyphVector(vector,0,0);
            });
            result=new Glyph(tile,left/(float)density,top/(float)density,advance);
        }
        fonts.computeIfAbsent(font,f -> new HashMap<>()).put(ch,result);
        return result;
    }

    public void drawString(String text,int x,int y) {
        if (batch==null) return;
        tint(color);
        float pen=x;
        for (int i=0;i<text.length();i++) {
            var glyph=glyph(text.charAt(i));
            Tile t=glyph.tile;
            if (t!=null) draw(t,Math.round((pen+glyph.left)*density)/(float)density,
                    y+glyph.top,t.w/(float)density,t.h/(float)density);
            pen+=glyph.advance;
        }
    }

    public void preview(Object key,double x,double y,double size,Consumer<Graphics2D> painter) {
        if (batch==null) return;
        var t=tiles.get(key);
        if (t==null) {
            int n=Math.min(512,(int)Math.ceil(size*density));
            t=upload(n,n,g -> {
                g.scale(n/size,n/size);
                painter.accept(g);
            });
            tiles.put(key,t);
        }
        tint(Color.WHITE);
        draw(t,(float)(x-size/2),(float)(y-size/2),(float)size,(float)size);
    }

    private Tile white() {
        var t=tiles.get(Color.WHITE);
        if (t==null) {
            t=upload(4,4,g -> g.fillRect(-1,-1,6,6));
            tiles.put(Color.WHITE,t);
        }
        return t;
    }

    public void fillRect(int x,int y,int w,int h) {
        if (batch==null || w<=0 || h<=0) return;
        tint(color);
        draw(white(),x,y,w,h);
    }

    public void drawLine(int x,int y,int x2,int y2) {
        if (batch==null) return;
        var t=white();
        tint(color);
        float width=stroke.getLineWidth();
        batch.draw(texture,tx+x-width/2,ty+y-width/2,width/2,width/2,
                (float)Math.hypot(x2-x,y2-y)+width,width,1,1,(float)Math.toDegrees(Math.atan2(y2-y,x2-x)),
                t.x,t.y,t.w,t.h,false,false);
    }

    public void drawRect(int x,int y,int w,int h) {
        drawLine(x,y,x+w,y);
        drawLine(x,y+h,x+w,y+h);
        drawLine(x,y,x,y+h);
        drawLine(x+w,y,x+w,y+h);
    }

    public void fillOval(int x,int y,int w,int h) { fillRoundRect(x,y,w,h,w,h); }
    public void drawOval(int x,int y,int w,int h) { drawRoundRect(x,y,w,h,w,h); }
    public void fillRoundRect(int x,int y,int w,int h,int aw,int ah) { box(x,y,w,h,Math.min(aw,ah),0); }
    public void drawRoundRect(int x,int y,int w,int h,int aw,int ah) { box(x,y,w,h,Math.min(aw,ah),stroke.getLineWidth()); }

    /** Углы остаются исходного размера. Растягиваются только середина и прямые участки рамки. */
    private void box(int x,int y,int w,int h,int arc,float border) {
        if (batch==null || w<=0 || h<=0) return;
        int a=Math.min(Math.min(w,h),arc);
        GradientPaint gradient=paint instanceof GradientPaint gp ? gp : null;
        int bw=Math.min(w,a+6), bh=Math.min(h,gradient==null ? a+6 : 116);
        var key=new Box(bw,bh,a,border,gradient==null?null:gradient.getColor1(),gradient==null?null:gradient.getColor2());
        var tile=tiles.get(key);
        if (tile==null) {
            tile=upload((bw+4)*density,(bh+4)*density,g -> {
                g.scale(density,density);
                if (gradient!=null) g.setPaint(new GradientPaint(0,2,key.top,0,bh+2,key.bottom));
                if (border==0) g.fillRoundRect(2,2,bw,bh,a,a);
                else {
                    g.setStroke(new BasicStroke(border));
                    g.drawRoundRect(2,2,bw,bh,a,a);
                }
            });
            tiles.put(key,tile);
        }
        tint(gradient==null?color:Color.WHITE);
        int cap=(a+1)/2+3;
        for (int j=0;j<(h==bh?1:3);j++) {
            int sy=j==0?0:j==1?cap:bh+4-cap;
            int sh=h==bh?bh+4:j==1?bh+4-2*cap:cap;
            for (int i=0;i<(w==bw?1:3);i++) {
                int sx=i==0?0:i==1?cap:bw+4-cap;
                int sw=w==bw?bw+4:i==1?bw+4-2*cap:cap;
                float u=(tile.x+sx*density)/(float)SIZE,v=(tile.y+sy*density)/(float)SIZE;
                batch.draw(texture,tx+x-2+sx+(i==2?w-bw:0),ty+y-2+sy+(j==2?h-bh:0),
                        sw+(i==1?w-bw:0),sh+(j==1?h-bh:0),u,v,u+sw*density/(float)SIZE,v+sh*density/(float)SIZE);
            }
        }
    }

    @Override public void dispose() {
        metrics.dispose();
        if (texture!=null) texture.dispose();
        clear();
    }
}
