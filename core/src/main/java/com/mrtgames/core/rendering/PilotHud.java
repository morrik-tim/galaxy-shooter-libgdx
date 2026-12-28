package com.mrtgames.core.rendering;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.progression.*;
import com.mrtgames.core.ui.Lang;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.Color;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;
import static com.mrtgames.core.ui.Lang.tr;
import static com.mrtgames.core.ui.UiTheme.*;

/** Персональные приборы. Гость читает только данные своего места или выбранного живого пилота. */
public final class PilotHud {
    public static final int BYTES=102;
    private static final byte[] EMPTY=new byte[BYTES];
    private static final ShipFault[] FAULTS=ShipFault.values();
    private final HudReadouts labels=new HudReadouts();
    private final int[] ranks=new int[6], perks=new int[4], timers=new int[4];
    private static final String[] BUFFS={"buff.focus","buff.cool","buff.rate","buff.surge"};
    private int hp, max, armor, capacity, ammo, missiles, heat, energy, mass, mark, level, xp, required;
    private int flags, damage, volley, faultId, remaining, duration, module;

    public static void write(DataOutput out,Player p) throws IOException {
        if (p==null) { out.write(EMPTY); return; }
        var ship=p.progress();
        out.writeInt(ship.hp()); out.writeInt(ship.maxHp());
        out.writeInt(p.getArmor()); out.writeInt(ship.maxArmor());
        out.writeInt(p.getAmmo()); out.writeInt(p.missiles);
        out.writeInt(p.heatPercent()); out.writeInt(p.energyPercent());
        out.writeInt((int)Math.round(p.payloadKg())); out.writeInt(ship.evolution().mark());
        out.writeInt(ship.level()); out.writeInt(ship.xp()); out.writeInt(ship.required());
        int state=(p.overheated()?1:0)|(p.venting()?2:0)|(p.reservePower()?4:0)|(ship.breachThroughWave()>0?8:0)
                |(p.thrustFactor()<1?16:0)|(ship.ready()?32:0)|(p.canSwitchFire()?64:0)|(ship.single()?128:0)
                |(p.sealing()?256:0)|(p.getShifting()?512:0);
        out.writeInt(state); out.writeInt(p.damagePercent()); out.writeInt(p.volleySize());
        out.writeInt(p.fault()==null?-1:p.fault().ordinal()); out.writeInt(p.faultTicks()); out.writeInt(p.faultDuration());
        var slot=p.recentModuleHit();
        out.writeInt(slot==null?-1:slot.ordinal());
        for (var system:ShipProgress.SYSTEMS) out.writeByte(ship.rank(system));
        for (var perk:Perk.ALL) { out.writeByte(ship.perk(perk)); out.writeByte(ship.effectivePerk(perk)); }
        var buffs=p.buffs();
        out.writeByte(buffs.focusSeconds()); out.writeByte(buffs.airflowSeconds());
        out.writeByte(buffs.retaliationSeconds()); out.writeByte(buffs.emergencySeconds());
        out.writeInt(0);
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
        in.getInt();
    }

    public int percent() { return (int)Math.ceil(100.0*hp/max); }
    private boolean flag(int bit) { return (flags&bit)!=0; }

    public void draw(UiCanvas g,int width,int wave,int score,boolean limited,String pilot,Color color,boolean host,boolean hover) {
        labels.hull=percent()+"%"; labels.armor=armor+" / "+capacity;
        labels.wave=Integer.toString(wave); labels.score=Integer.toString(score);
        labels.mark=Evolution.label(mark); labels.level=tr("lv_alt_alt")+" "+level;
        labels.ammo=Integer.toString(ammo); labels.missiles=Integer.toString(missiles);
        labels.thermal=tr(flag(1)?"hot":flag(2)?"vent":"heat"); labels.heat=heat+"%";
        labels.weight=mass+" "+tr("kg");
        GameRenderer.drawFlightBar(g,width,labels,limited,flag(8),hp/(double)max,flag(32)?1:xp/(double)required,
                ammo==0,flag(1)?DANGER:heat>=75?GOLD:CYAN,heat,flag(16));
        ShipFault fault=faultId>=0 && faultId<FAULTS.length?FAULTS[faultId]:null;
        for (var system:ShipProgress.SYSTEMS) {
            int x=7+(2*system.ordinal()+1)*(width-54)/24;
            boolean broken=fault!=null && fault.system==system;
            drawFitted(g,tr(system.label),x,680,LABEL_FONT,broken?DANGER:MUTED,96);
            if (broken) {
                drawCenteredText(g,((remaining+59)/60)+tr("sec"),x,695,LABEL_FONT,DANGER);
                drawProgressBar(g,x-20,698,40,4,remaining/(double)Math.max(1,duration),DANGER);
            } else {
                GameRenderer.drawSystemIcon(g,system,x-9,693,CYAN);
                drawCenteredText(g,Integer.toString(ranks[system.ordinal()]),x+8,699,BODY_FONT,CYAN);
            }
        }
        drawFitted(g,pilot,706,691,BODY_FONT,color,150);
        int count=0;
        for (int perk:perks) if ((perk&255)>0) count++;
        int px=927-(count-1)*42;
        for (var perk:Perk.ALL) {
            int value=perks[perk.ordinal()], total=value&255, base=value>>>8;
            if (total==0) continue;
            drawFitted(g,Lang.name(perk)+" "+base+(total>base?"+"+(total-base):""),px,678,LABEL_FONT,perk.color,81);
            px+=84;
        }
        String status=flag(64)?"[F] "+tr(flag(128)?"single":"volley_alt")+" ×"+volley:
                tr("dmg")+"  "+damage+"%   /   x"+volley;
        for (int i=0;i<4;i++) if (timers[i]>0) status=tr(BUFFS[i])+" "+timers[i];
        if (module>=0 && module<Loadout.Slot.values().length) status=tr("slot."+Loadout.Slot.values()[module].name());
        if (fault!=null) status=tr(fault.label);
        drawFitted(g,status,927,count>0?700:691,BODY_FONT,fault==null?MUTED:DANGER,260);
        String power=tr(fault==ShipFault.EMP?"emp":flag(256)?"seal":flag(512)?"boost":energy<10?"charge":flag(4)?"reserve":"energy");
        GameRenderer.drawStatusBar(g,power,100-energy,100,1145,686,flag(4)||fault==ShipFault.EMP?DANGER:CYAN);
        if (host) GameRenderer.drawPause(g,width-24,686,hover);
        else drawFitted(g,"ESC",width-28,691,LABEL_FONT,MUTED,44);
    }
}
