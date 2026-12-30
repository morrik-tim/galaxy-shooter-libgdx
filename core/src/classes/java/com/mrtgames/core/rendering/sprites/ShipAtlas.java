package com.mrtgames.core.rendering.sprites;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.IdentityHashMap;

/** Динамический атлас боя. Ключ — готовое неизменяемое изображение с учётом повреждений. */
public final class ShipAtlas implements Disposable {
    private static final int SIZE = 2048;
    // До 4 цветовых страниц и их карт материалов. С запасом для 24 врагов и 4 пилотов
    // даже при размере каждого корпуса 512×512 (на чистую страницу помещаются девять).
    private static final int MAX_COLOR_PAGES = 4;
    private static final int STREAM_CELL = 514;
    private static final int GL_BGRA = 0x80E1;
    private final Texture texture = new Texture(SIZE, SIZE, Pixmap.Format.RGBA8888);
    private final java.nio.IntBuffer upload = BufferUtils.newIntBuffer(514 * 514);
    private final IdentityHashMap<BufferedImage, TextureRegion> regions = new IdentityHashMap<>();
    private final ArrayList<Ship> ships = new ArrayList<>();
    private final ShipLighting lighting=new ShipLighting();
    private boolean litFrame;
    private int hullCount;
    private final TextureRegion field=new TextureRegion();

    public void playerLights(float thrust,float muzzle) {
        lighting.thrust=thrust;
        lighting.muzzle=muzzle;
        ships.get(count-1).state|=8;
    }

    /** Обычное кольцо служит резервом. Для GLSL отрицательный V задаёт локальные координаты щита. */
    public void shield(double x,double y,double radius,double angle,float pulse,boolean active) {
        int start=count;
        effects.at(x,y,1,angle,1).ring(radius,1.5,com.mrtgames.core.ui.UiTheme.CYAN,active ? 1 : pulse);
        if (count==start) return;
        Ship ring=ships.get(start);
        if (lighting.available()) {
            if (field.getTexture()==null) {
                field.setTexture(ring.region.getTexture());
                field.setRegion(0f,-1f,1f,-2f);
            }
            ring.lit=field;
            ring.state=Math.round(255*pulse);
            litFrame=true;
        } else if (pulse>0) {
            effects.dot(radius,0,6,java.awt.Color.WHITE,pulse);
        }
    }
    public int materialUploads() { return lighting.uploads(); }
    public int materialPages() { return lighting.pageCount(); }
    public int lights() { return lighting.lights(); }
    public void flash(double x,double y,int size,float life) { lighting.flash(x,y,size,life); }

    private int count, left, top, rowHeight;
    private boolean full, repacking;
    private final CombatFx effects = new CombatFx(this);
    // Область действительна только до перепаковки страницы атласа.
    TextureRegion dotRegion() { return regions.get(CombatFx.DOT); }

    public CombatFx effects() { return effects; }
    private int resets, insertions, fallbacks;

    public int resets() { return resets; }
    public int insertions() { return insertions; }
    public int fallbacks() { return fallbacks; }

    private static final class Ship {
        TextureRegion region, lit;
        BufferedImage streamed;
        int state;
        double[] sector;
        float x, y, width, height, angle, alpha, red, green, blue;
    }

    private final boolean allowSpill;
    private final ArrayList<Texture> extra = new ArrayList<>();
    private Texture page = texture;

    public ShipAtlas() { this(false); }

    /** Резервная страница позволяет закончить плотный кадр без полноэкранного буфера. */
    public ShipAtlas(boolean allowSpill) {
        this.allowSpill = allowSpill;
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        effects.reserve();
    }

    void reserve(BufferedImage mask) {
        regions.put(mask,insert(mask));
    }

    private Detail detail = Detail.HIGH;
    public Detail detail() { return detail; }
    public int submitted() { return count; }

    public void beginFrame() { beginFrame(Detail.HIGH); }

    public void beginFrame(Detail detail) {
        this.detail = detail;
        lighting.begin(detail);
        litFrame=false;
        hullCount=0;
        for (int i=0; i<count; i++) ships.get(i).streamed=null;
        count = 0;
        // Не перезаписываем области, пока на них ссылаются команды текущего кадра.
        repacking = full;
        if (full) {
            resets++;
            lighting.reset(texture);
            regions.clear();
            page=texture;
            for (Texture t : extra) t.dispose();
            extra.clear();
            top = left = rowHeight = 0;
            full = false;
            effects.reserve();
        }
    }

    /** При заполнении всех страниц боевой атлас выводит новые спрайты через резервную ячейку. */
    public boolean submit(BufferedImage image, double x, double y, double radius, double angle, float alpha) {
        return sprite(image, x, y, radius*2, radius*2, angle, java.awt.Color.WHITE, alpha);
    }

    /** Поворот и состояние передаются через цвет вершины, без смены uniform на каждом корабле. */
    public boolean hull(BufferedImage image,double x,double y,double radius,double angle,float alpha,
                        int damage,boolean overheated) {
        if (!submit(image,x,y,radius,angle,alpha)) return false;
        Ship ship=ships.get(count-1);
        hullCount++;
        if (ship.streamed==null) ship.lit=lighting.prepare(ship.region,image,upload);
        ship.state=damage+(overheated ? 128 : 0);
        litFrame |= ship.lit!=null;
        return true;
    }

    /** Заполняет тот же кэш, что и бой, без добавления команды отрисовки. */
    public void preload(BufferedImage image) {
        if (full || image==null) return;
        var region=regions.get(image);
        if (region==null) {
            // Прогрев не должен сам вызвать перепаковку или создать резервную страницу.
            int y=left+image.getWidth()+2>SIZE ? top+rowHeight : top;
            if (y+image.getHeight()+2>SIZE) return;
            region=insert(image);
            if (region==null) return;
            regions.put(image,region);
            insertions++;
        }
        lighting.prepare(region,image,upload);
    }

    /** Цвет умножаем на прозрачность для того же режима смешивания, что и у корпусов. */
    public boolean sprite(BufferedImage image, double x, double y, double width, double height,
                          double angle, java.awt.Color tint, float alpha) {
        TextureRegion region = regions.get(image);
        if (region == null) {
            region = insert(image);
            if (region == null) {
                fallbacks++;
                if (!allowSpill || 1+extra.size()!=MAX_COLOR_PAGES || !supported(image)) return false;
            } else {
                insertions++;
                regions.put(image, region);
            }
        }
        if (count == ships.size()) ships.add(new Ship());
        Ship ship = ships.get(count++);
        ship.region = region;
        ship.streamed = region==null ? image : null;
        ship.lit=null;
        ship.sector = null;
        ship.x = (float)x;
        ship.y = (float)y;
        ship.width = (float)width;
        ship.height = (float)height;
        ship.red = tint.getRed()/255f;
        ship.green = tint.getGreen()/255f;
        ship.blue = tint.getBlue()/255f;
        ship.angle = (float)angle;
        ship.alpha = alpha;
        return true;
    }

    /** Вершины сектора заданы в координатах исходной текстуры от -1 до 1. */
    public boolean fragment(BufferedImage image, double x, double y, double radius, double degrees,
                            float opacity, double[] sector) {
        if (!submit(image,x,y,radius,degrees,opacity)) return false;
        ships.get(count-1).sector = sector;
        return true;
    }

    private final float[] vertices = new float[20];

    private void drawFragment(SpriteBatch batch, Ship ship, float x, float y) {
        var uv = ship.region;
        float packed = batch.getPackedColor();
        double angle = Math.toRadians(ship.angle);
        double c = Math.cos(angle)*ship.width/2, s = Math.sin(angle)*ship.width/2;
        // Треугольный веер. Дублированная последняя вершина превращает четырёхугольник в треугольник.
        for (int i=0; i+3<ship.sector.length; i+=2) {
            for (int k=0; k<3; k++) {
                int index = i+2*(k-1);
                double u = k==0 ? 0 : ship.sector[index], v = k==0 ? 0 : ship.sector[index+1];
                int dst=k*5;
                vertices[dst]=(float)(x+c*u-s*v);
                vertices[dst+1]=(float)(y+s*u+c*v);
                vertices[dst+2]=packed;
                vertices[dst+3]=(float)(uv.getU()+(u+1)*.5*(uv.getU2()-uv.getU()));
                vertices[dst+4]=(float)(uv.getV2()+(v+1)*.5*(uv.getV()-uv.getV2()));
            }
            System.arraycopy(vertices,10,vertices,15,5);
            batch.draw(uv.getTexture(),vertices,0,20);
        }
    }

    private static boolean supported(BufferedImage image) {
        return image.getHeight()<=512 && image.getWidth()<=512
                && image.getType()==BufferedImage.TYPE_INT_ARGB_PRE && image.getRaster().getParent()==null;
    }

    private TextureRegion insert(BufferedImage image) {
        int n = image.getWidth(), h = image.getHeight();
        if (!supported(image)) return null;
        int cell = n + 2;
        if (left + cell > SIZE) {
            top += rowHeight;
            left = rowHeight = 0;
        }
        if (top + h + 2 > SIZE) {
            // После перепаковки все занятые страницы нужны текущей сцене. Сохраняем их между кадрами.
            if (!allowSpill || 1 + extra.size() >= MAX_COLOR_PAGES) {
                full = true;
                return null;
            }
            if (!repacking) full = true;
            page = new Texture(SIZE,SIZE,Pixmap.Format.RGBA8888);
            page.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
            extra.add(page);
            top=left=rowHeight=0;
            // Первая ячейка последней страницы никогда не принадлежит кэшированному спрайту.
            if (1+extra.size()==MAX_COLOR_PAGES) left=rowHeight=STREAM_CELL;
        }
        var region = uploadImage(image,page,left,top);
        left += cell;
        rowHeight = Math.max(rowHeight, h + 2);
        return region;
    }

    private TextureRegion uploadImage(BufferedImage image, Texture page, int left, int top) {
        int n=image.getWidth(), h=image.getHeight(), cell=n+2;
        // Прозрачная рамка в один пиксель изолирует соседей при линейной фильтрации.
        int[] pixels = ((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        upload.clear();
        for (int i = 0; i < cell; i++) upload.put(0);
        for (int y = 0; y < h; y++) upload.put(0).put(pixels, y * n, n).put(0);
        for (int i = 0; i < cell; i++) upload.put(0);
        upload.flip();
        page.bind();
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, left, top, cell, h + 2,
                GL_BGRA, GL20.GL_UNSIGNED_BYTE, upload);
        var region = new TextureRegion(page, left + 1, top + 1, n, h);
        region.flip(false, true);
        return region;
    }

    public void draw(SpriteBatch batch, float offsetX, float offsetY) {
        boolean active=litFrame && lighting.available();
        if (!active) {
            render(batch,offsetX,offsetY,false);
            return;
        }
        var previous=batch.getShader();
        try {
            lighting.start(batch,offsetX,offsetY);
            render(batch,offsetX,offsetY,true);
        } finally {
            batch.setShader(previous);
            batch.setColor(1,1,1,1);
        }
    }

    private void render(SpriteBatch batch,float offsetX,float offsetY,boolean active) {
        Texture page=null;
        for (int i = 0; i < count; i++) {
            Ship ship = ships.get(i);
            if (ship.streamed!=null) {
                // Завершить предыдущую команду до перезаписи той же области. Сохраняем порядок слоёв.
                batch.flush();
                ship.region=uploadImage(ship.streamed,this.page,0,0);
            }
            float a = ship.alpha, w = ship.width/2, h = ship.height/2;
            if (active && page!=ship.region.getTexture()) {
                page=ship.region.getTexture();
                lighting.bind(batch,page);
            }
            boolean lit=active && ship.lit!=null;
            boolean nearby=lit && lighting.illuminated(ship.x,ship.y,w);
            // В плотном рое мелкие цели вне вспышек оставляем с запечённым светом.
            if (lit && hullCount>160 && ship.width<=48 && ship.lit!=field && ship.state==0 && !nearby) lit=false;
            if (lit && ship.lit==field) {
                batch.setColor(1,1,ship.state/255f,a);
            } else if (lit) {
                float c=com.badlogic.gdx.math.MathUtils.cosDeg(ship.angle);
                float s=com.badlogic.gdx.math.MathUtils.sinDeg(ship.angle);
                batch.setColor(.5f+.5f*c,.5f+.5f*s,(ship.state+(nearby ? 16 : 0))/255f,a);
            } else batch.setColor(ship.red*a, ship.green*a, ship.blue*a, a);
            if (ship.sector != null) {
                drawFragment(batch,ship,offsetX+ship.x,offsetY+ship.y);
                continue;
            }
            var region = lit ? ship.lit : ship.region;
            float left = offsetX + ship.x - w, bottom = offsetY + ship.y - h;
            if (ship.angle == 0) {
                batch.draw(region, left, bottom, ship.width, ship.height);
            } else {
                batch.draw(region, left, bottom, w, h, ship.width, ship.height, 1, 1, ship.angle);
            }
        }
        batch.setColor(1, 1, 1, 1);
    }

    @Override public void dispose() {
        lighting.dispose();
        for (Texture t : extra) t.dispose();
        texture.dispose();
        regions.clear();
        ships.clear();
    }

    public int texturePixels() { return (1+extra.size()+lighting.pageCount()) * SIZE * SIZE; }
}
