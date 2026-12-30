package com.mrtgames.core.rendering.sprites;

import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;

/** Общий рабочий буфер только на время запекания. Текстура хранит XY нормали,
 * знаковую яркость (впадины / эмиссия) и шероховатость. */
final class SurfaceMap {
    private static final int NEUTRAL = 0x99808080;
    private final float[] height = new float[514*514];
    private final int[] coating = new int[514*514];

    void bake(BufferedImage image, IntBuffer out) {
        int w=image.getWidth(), h=image.getHeight(), stride=w+2;
        int[] pixels=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        java.util.Arrays.fill(height,0,stride*(h+2),0);
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int p=pixels[y*w+x], i=(y+1)*stride+x+1;
            // Небольшой скос у силуэта и рельеф стыков исходного рисунка.
            height[i]=(p>>>24)*.004f+(((p>>16)&255)+2*((p>>8)&255)+(p&255))*.00055f;
            coating[i]=152;
        }
        if (image instanceof ShipAssembly.Skin skin) {
            for (var part:skin.parts) emboss(part,w,h,stride);
        }
        out.clear();
        for (int x=0;x<stride;x++) out.put(NEUTRAL);
        for (int y=0;y<h;y++) {
            out.put(NEUTRAL);
            for (int x=0;x<w;x++) {
                int i=(y+1)*stride+x+1;
                if ((pixels[y*w+x]>>>24)==0) { out.put(NEUTRAL); continue; }
                float l=height[i-1],r=height[i+1],t=height[i-stride],b=height[i+stride];
                float dx=l-r,dy=t-b;
                float scale=127f/(float)Math.sqrt(1+dx*dx+dy*dy);
                int nx=Math.round(128+dx*scale),ny=Math.round(128+dy*scale);
                float curvature=4*height[i]-l-r-t-b;
                int rough=coating[i]&255, glow=coating[i]>>>8;
                // На выпуклых кромках остаются короткие полированные потёртости.
                if (curvature>.12f && rough>120 && ((x+3*y)%17)<5) rough=83;
                if ((pixels[y*w+x]&0xffffff)==0xff6026) glow=125;
                int ao=Math.min(98,Math.max(0,(int)(-curvature*86)));
                int light=128+(glow>0 ? glow : -ao);
                out.put((rough<<24)|(nx<<16)|(ny<<8)|light);
            }
            out.put(NEUTRAL);
        }
        for (int x=0;x<stride;x++) out.put(NEUTRAL);
        out.flip();
    }

    private void emboss(ShipAssembly.Part part,int w,int h,int stride) {
        AffineTransform t=part.transform(), inv;
        try { inv=t.createInverse(); } catch (NoninvertibleTransformException e) { return; }
        double rx=50*(Math.abs(t.getScaleX())+Math.abs(t.getShearX()));
        double ry=50*(Math.abs(t.getScaleY())+Math.abs(t.getShearY()));
        int x0=Math.max(0,(int)(t.getTranslateX()-rx)), x1=Math.min(w,(int)Math.ceil(t.getTranslateX()+rx));
        int y0=Math.max(0,(int)(t.getTranslateY()-ry)), y1=Math.min(h,(int)Math.ceil(t.getTranslateY()+ry));
        for (int y=y0;y<y1;y++) for (int x=x0;x<x1;x++) {
            double u=(inv.getScaleX()*(x+.5)+inv.getShearX()*(y+.5)+inv.getTranslateX())*.02;
            double v=(inv.getShearY()*(x+.5)+inv.getScaleY()*(y+.5)+inv.getTranslateY())*.02;
            double d=u*u+v*v;
            int i=(y+1)*stride+x+1;
            if (Math.abs(u)>1 || Math.abs(v)>1 || height[i]==0) continue;
            switch (part.type()) {
                case CANOPY -> {
                    if (d>.77) continue;
                    height[i]+= (float)(Math.min(rx,ry)*.32*(.77-d));
                    coating[i]=32+(52<<8);
                }
                case ENGINE, JET -> {
                    height[i]+=.45f*(1-u*u);
                    coating[i]=115+((Math.abs(u)<.74 && v>.24 && v<.88 ? 126 : 0)<<8);
                }
                case PLATE -> {
                    if (d>1) continue;
                    height[i]+=.65f*(1-d);
                    coating[i]=196;
                }
                case GUN -> {
                    if (Math.abs(u)>.84 || v>.05) continue;
                    height[i]+=.6f*(1-u*u);
                    // Нижний диапазон A зарезервирован для маски нагрева ствола.
                    coating[i]=4+((v>-.88 && v<-.55 && Math.abs(u)<.7 ? 106 : 0)<<8);
                }
            }
        }
    }
}
