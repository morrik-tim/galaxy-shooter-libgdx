package com.mrtgames.core.rendering;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.progression.*;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.Color;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;

/** Общая панель команды и личные приборы выбранного пилота. */
public final class PilotHud {
    public static final int BYTES=105;
    private static final byte[] EMPTY=new byte[BYTES];
    private static final ShipFault[] FAULTS=ShipFault.values();
    private static final Loadout.Slot[] SLOTS=Loadout.Slot.values();
    private ShipProgress.Upgrade notice;
    private final HudReadouts display=new HudReadouts();
    private final int[] ranks=new int[6], perks=new int[4], timers=new int[4];
    private static final String[] BUFFS={"buff.focus","buff.cool","buff.rate","buff.surge"};
    private int hp, max, armor, capacity, ammo, missiles, heat, energy, mass, mark, level, xp, required;
    private int flags, damage, volley, faultId, remaining, duration, module, score;

    private static int flags(Player p) {
        var ship=p.progress();
        int state=(p.overheated()?1:0)|(p.venting()?2:0)|(p.reservePower()?4:0)|(ship.breachThroughWave()>0?8:0)
                |(p.thrustFactor()<1?16:0)|(ship.ready()?32:0)|(p.canSwitchFire()?64:0)|(ship.single()?128:0)
                |(p.sealing()?256:0)|(p.getShifting()?512:0);
        if (p.suppressed()) state|=1024;
        if (p.recentModuleHit()!=null && ship.loadout().at(p.recentModuleHit()).broken()) state|=2048;
        return state;
    }

    void updatePersonal(Player p,String buffs) {
        var ship=p.progress();
        flags=flags(p);
        energy=p.energyPercent();
        damage=p.damagePercent();
        volley=p.volleySize();
        faultId=p.fault()==null?-1:p.fault().ordinal();
        remaining=p.faultTicks();
        duration=p.faultDuration();
        module=p.recentModuleHit()==null?-1:p.recentModuleHit().ordinal();
        for (var system:ShipProgress.SYSTEMS) ranks[system.ordinal()]=ship.rank(system);
        for (var perk:Perk.ALL) perks[perk.ordinal()]=(ship.perk(perk)<<8)|ship.effectivePerk(perk);
        notice=ship.notice();
        display.buffs=buffs;
    }

    public static void write(DataOutput out,Player p,int wavesLeft) throws IOException {
        if (p==null) { out.write(EMPTY); return; }
        var ship=p.progress();
        out.writeInt(ship.hp()); out.writeInt(ship.maxHp());
        out.writeInt(p.getArmor()); out.writeInt(ship.maxArmor());
        out.writeInt(p.getAmmo()); out.writeInt(p.missiles);
        out.writeInt(p.heatPercent()); out.writeInt(p.energyPercent());
        out.writeInt((int)Math.round(p.payloadKg())); out.writeInt(ship.evolution().mark());
        out.writeInt(ship.level()); out.writeInt(ship.xp()); out.writeInt(ship.required());
        int state=flags(p);
        out.writeInt(state | (wavesLeft << 12)); out.writeInt(p.damagePercent()); out.writeInt(p.volleySize());
        out.writeInt(p.fault()==null?-1:p.fault().ordinal()); out.writeInt(p.faultTicks()); out.writeInt(p.faultDuration());
        var slot=p.recentModuleHit();
        out.writeInt(slot==null?-1:slot.ordinal());
        for (var system:ShipProgress.SYSTEMS) out.writeByte(ship.rank(system));
        for (var perk:Perk.ALL) { out.writeByte(ship.perk(perk)); out.writeByte(ship.effectivePerk(perk)); }
        var buffs=p.buffs();
        out.writeByte(buffs.focusSeconds()); out.writeByte(buffs.airflowSeconds());
        out.writeByte(buffs.retaliationSeconds()); out.writeByte(buffs.emergencySeconds());
        out.writeInt(p.getScore());
        var notice=ship.notice();
        out.writeByte(notice==null?-1:notice.system().ordinal());
        out.writeByte(notice==null?0:notice.value());
        out.writeBoolean(notice!=null && notice.evolved());
    }

    public void read(ByteBuffer in) {
        hp=in.getInt(); max=Math.max(1,in.getInt()); armor=in.getInt(); capacity=in.getInt();
        ammo=in.getInt(); missiles=in.getInt(); heat=in.getInt(); energy=in.getInt();
        mass=in.getInt(); mark=in.getInt(); level=in.getInt(); xp=in.getInt(); required=Math.max(1,in.getInt());
        flags=in.getInt(); damage=in.getInt(); volley=in.getInt(); faultId=in.getInt();
        remaining=in.getInt(); duration=in.getInt(); module=in.getInt();
        for (int i=0;i<6;i++) ranks[i]=in.get()&255;
        for (int i=0;i<4;i++) perks[i]=in.getShort()&65535;
        for (int i=0;i<4;i++) timers[i]=in.get()&255;
        score=in.getInt();
        int id=in.get(), value=in.get()&255;
        boolean evolved=in.get()!=0;
        notice=id>=0 && id<ShipProgress.SYSTEMS.size()?new ShipProgress.Upgrade(ShipProgress.SYSTEMS.get(id),value,evolved):null;
        var line=new StringBuilder();
        for (int i=0;i<timers.length;i++) HudReadouts.timer(line,BUFFS[i],timers[i]);
        display.buffs=line.toString();
    }

    public int percent() { return (int)Math.ceil(100.0*hp/max); }
    private boolean flag(int bit) { return (flags&bit)!=0; }

    boolean connected() { return mark>0; }

    void drawCard(UiCanvas g,int width,int height,String name,Color color,int wave,boolean limited) {
        display.hull=hp<=0 ? tr("coop.lost") : tr(flag(8)?"leak":"hull")+" "+percent()+"%";
        display.armor=tr("armor")+" "+armor+" / "+capacity;
        display.thermal=tr(flag(1)?"hot":flag(2)?"vent":"heat");
        display.wave=tr("wave")+" "+wave;
        display.score=tr("score")+" "+score;
        display.level=Evolution.label(mark)+"  "+tr("lv_alt_alt")+" "+level;
        display.missiles=(limited?tr("ammo")+" "+ammo+"  ":"")+tr("msl")+" "+missiles;
        display.weight=tr("load")+" "+mass+" "+tr("kg");
        int wait=flags>>>12;
        if (hp<=0 && wait>0) display.armor=tr("coop.revive")+" "+(wave+wait);
        GameRenderer.drawInstruments(g,width,height,display,hp/(double)max,flag(8)||hp<=0,
                flag(32)?1:xp/(double)required,heat,flag(1)?DANGER:heat>=75?GOLD:CYAN,
                flag(16),name,color);
    }

    public void drawPersonal(UiCanvas g,int width,int bottom,boolean wide,boolean host,boolean hover,
                             boolean showBuffs,boolean warning,boolean storm,long slowAge,int slowLength,Rival rival) {
        ShipFault fault=faultId>=0 && faultId<FAULTS.length?FAULTS[faultId]:null;
        int inset=wide?0:(width-400)/2;
        g.translate(inset,0);
        if (!wide) GameRenderer.drawHudPanel(g,200,bottom,390,90);
        int center=GameRenderer.statusCenter(width,wide);
        int y=GameRenderer.drawSystems(g,width,wide,bottom,ranks,perks,fault,remaining,duration,notice==null?null:notice.system());
        String status=flag(64)?"[F] "+tr(flag(128)?"single":"volley_alt")+" ×"+volley:
                tr("dmg")+"  "+damage+"%   /   x"+volley;
        Color tint=MUTED;
        if (warning || storm) {
            status=tr(warning?"solar_pulse_in_1s":flag(1024)?"fire_rate_20":"pulse_blocked");
            tint=warning?GOLD:DANGER;
        } else if (module>=0 && module<SLOTS.length) {
            status=tr("slot."+SLOTS[module].name())+" / "+(flag(2048)?tr("offline"):"1/2");
            tint=flag(2048)?DANGER:GOLD;
        } else if (fault!=null && duration-remaining<90) {
            status=tr("damage_alt")+"   "+tr(fault.label);
            tint=DANGER;
        } else if (notice!=null) {
            status=tr("lv_up")+"   "+notice.message();
            tint=GOLD;
        } else {
            if (slowLength>0) GameRenderer.drawStatusBar(g,tr("slow"),slowAge,slowLength,center-128,y,BLUE);
            if (showBuffs && !display.buffs.isEmpty()) {
                status=display.buffs;
                tint=CYAN;
            } else if (rival!=null) status=rival.name()+" "+tr("shortLevel")+rival.level();
        }
        drawFitted(g,status,center,y+4,LABEL_FONT,tint,176);
        GameRenderer.drawEnergy(g,center,y,fault,flag(256),flag(512),energy,flag(4));
        g.translate(-inset,0);
        if (host) GameRenderer.drawPause(g,width-24,bottom,hover);
    }
}
