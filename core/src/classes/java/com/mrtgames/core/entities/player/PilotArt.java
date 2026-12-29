package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.*;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Передаём конструкцию и работу двигателей. Текстуры собираются только при смене конструкции. */
public final class PilotArt {
    public static final int BYTES=60;
    private static final Loadout.Slot[] SLOTS=Loadout.Slot.values();
    private static final Loadout.Part[] PARTS=Loadout.Part.values();
    private static final Evolution.Hull[] HULLS=Evolution.Hull.values();
    private static final ShipFault[] FAULTS=ShipFault.values();
    private final ShipFlight flight=new ShipFlight();
    private final byte[] key=new byte[33], incoming=new byte[33];
    private final BufferedImage[] skins=new BufferedImage[2];
    private PlayerDesign model;

    public static void write(DataOutput out,Player p) throws IOException {
        var m=PlayerDesign.preview(p,p.progress().loadout());
        out.writeByte(m.hull()==null?-1:m.hull().ordinal());
        out.writeByte(m.marks()); out.writeByte(m.power()); out.writeByte(m.barrels());
        out.writeByte(m.thrust()); out.writeByte(m.agility()); out.writeByte(m.structure());
        out.writeByte(m.armorLevel()); out.writeByte(m.plates());
        for (var slot:SLOTS) {
            var part=m.loadout().at(slot);
            out.writeByte(part.part().ordinal()); out.writeByte(part.rank()); out.writeByte(part.integrity());
        }
        var f=p.flight;
        out.writeFloat((float)p.scale()); out.writeFloat((float)f.flamePhase);
        out.writeFloat((float)f.forwardJet); out.writeFloat((float)f.lateralJet);
        out.writeByte(Math.round(255*f.exhaust)); out.writeByte(Math.round(255*f.muzzle()));
        out.writeByte(f.firedBarrels);
        long elapsed=p.hitElapsedNanos();
        out.writeByte((elapsed<0?0:1)|(p.overheated()?2:0)|(p.progress().breachThroughWave()>0?4:0));
        out.writeByte(p.fault()==null?-1:p.fault().ordinal());
        out.writeShort(p.faultTicks()); out.writeShort(p.faultDuration());
        // Последние два байта записи отведены под возраст попадания в миллисекундах.
        out.writeShort(elapsed<0?0:(int)(elapsed/1_000_000L));
    }

    private void updateModel() {
        if (model!=null && Arrays.equals(incoming,key)) return;
        var parts=Loadout.STOCK;
        int n=9;
        for (var slot:SLOTS) {
            int id=incoming[n++]&255, rank=incoming[n++], integrity=incoming[n++];
            if (id>=PARTS.length || PARTS[id]==Loadout.Part.STOCK || PARTS[id].slot!=slot) continue;
            parts=parts.with(slot,PARTS[id]);
            for (int i=1;i<Math.min(rank,Loadout.MAX_RANK);i++) parts=parts.upgrade(slot);
            for (int i=2;i>Math.max(0,integrity);i--) parts=parts.damage(slot);
        }
        for (int i=1;i<=8;i++) incoming[i]=(byte)Math.max(0,Math.min(20,incoming[i]));
        int id=incoming[0];
        model=new PlayerDesign(id<0||id>=HULLS.length?null:HULLS[id],incoming[1],incoming[2],incoming[3],
                incoming[4],incoming[5],incoming[6],incoming[7],incoming[8],parts);
        System.arraycopy(incoming,0,key,0,key.length);
        Arrays.fill(skins,null);
    }

    public long draw(ByteBuffer in, ShipAtlas atlas, Color color, double x,double y,double angle,double health,long time) {
        in.get(incoming);
        updateModel();
        float scale=in.getFloat();
        flight.flamePhase=in.getFloat(); flight.forwardJet=in.getFloat(); flight.lateralJet=in.getFloat();
        flight.exhaust=(in.get()&255)/255f;
        float flash=(in.get()&255)/255f;
        flight.firedBarrels=Math.min(7,in.get()&255);
        int flags=in.get(),hit=flags&1,id=in.get(),ticks=in.getShort(),duration=in.getShort();
        int age=in.getShort()&65535;
        long elapsed=hit==0?-1L:age*1_000_000L;
        if (!(scale>0 && scale<10)) return -1L;
        if (skins[hit]==null) skins[hit]=hit==0?paint(PlayerArt.assemble(model,false),color):PlayerArt.assemble(model,true);
        int stage=HullDamage.stage(health);
        y+=Player.SPRITE_CENTER_OFFSET_Y;
        x+=PlayerArt.hitOffsetX(elapsed);
        y+=PlayerArt.hitOffsetY(elapsed);
        PlayerArt.drawHull(atlas,HullDamage.sprite(skins[hit],stage),model,flight,x,y,scale,angle,stage,flash,
                (flags&2)!=0,(flags&4)!=0,id<0||id>=FAULTS.length?null:FAULTS[id],ticks,duration,time);
        return elapsed;
    }

    private static BufferedImage paint(BufferedImage source,Color tint) {
        int w=source.getWidth(),h=source.getHeight();
        var result=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB_PRE);
        float hue=Color.RGBtoHSB(tint.getRed(),tint.getGreen(),tint.getBlue(),null)[0];
        float[] hsv=new float[3];
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
            int pixel=source.getRGB(x,y);
            Color.RGBtoHSB(pixel>>16&255,pixel>>8&255,pixel&255,hsv);
            if (hsv[1]>.22f && hsv[0]<.16f) pixel=(pixel&0xff000000)|(Color.HSBtoRGB(hue,hsv[1],hsv[2])&0xffffff);
            result.setRGB(x,y,pixel);
        }
        return result;
    }

}
