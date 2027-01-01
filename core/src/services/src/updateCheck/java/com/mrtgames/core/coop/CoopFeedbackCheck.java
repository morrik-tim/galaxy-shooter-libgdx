package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.mrtgames.core.entities.player.Player.Recovery;

import java.io.IOException;
import java.nio.ByteBuffer;

import static com.mrtgames.core.coop.CoopReference.pair;

/** Проверяем событие из байтов хоста с позиции каждого участника, включая зрителя. */
final class CoopFeedbackCheck {
    private static CoopFeedback decode(CoopBattle battle,byte[] data,int slot) {
        var result=new CoopFeedback();
        var in=ByteBuffer.wrap(data);
        in.position(CoopBattle.HEADER-108-CoopFeedback.BYTES);
        result.read(in,battle.tick,slot);
        return result;
    }

    private static void verify(CoopBattle battle,int shaking) throws IOException {
        var data=battle.snapshot();
        for (int slot=0;slot<4;slot++) {
            var camera=decode(battle,data,slot).camera;
            if ((camera.flash>0)!=((shaking&(1<<slot))!=0))
                throw new AssertionError("Несогласованная вспышка "+slot);
            if ((camera.x!=0 || camera.y!=0)!=((shaking&(1<<slot))!=0))
                throw new AssertionError("Тряска камеры "+slot+" на такте "+battle.tick);
        }
    }

    // На шестом такте камера цели сдвигается на две единицы вправо.
    // Измеряем по светлой подписи группы в центре арены, а не по полям камеры.
    private static double captionX(String name,int top,double scale) {
        var image=new Pixmap(Gdx.files.local("coop/"+name+".png"));
        try {
            int center=image.getWidth()/2, radius=(int)(70*scale);
            // У P2 белая вспышка накладывается и на плашку. Измеряем по одинаковой яркости до смешивания.
            // Взвешиваем сглаженные края букв, чтобы вспышка не меняла состав выборки скачком.
            double flash=name.equals("impact-guest-client") ? 67.5 : 0;
            double background=flash+(1-flash/255)*35;
            double sum=0,weight=0;
            for (int y=(int)((top+302)*scale);y<(top+320)*scale;y++)
                for (int x=center-radius;x<center+radius;x++) {
                    int color=image.getPixel(x,y);
                    int light=Math.min(color>>>24,Math.min((color>>>16)&255,(color>>>8)&255));
                    double brightness=Math.max(0,light-background);
                    sum+=x*brightness;
                    weight+=brightness;
                }
            if (weight==0) throw new AssertionError("Нет подписи волны");
            return sum/weight;
        } finally { image.dispose(); }
    }

    private static void cameras(GalaxyShooterGame game,CoopRoom room,byte[] packet,int w,int h) throws IOException {
        int top=switch (w) { case 480 -> 288; case 1024 -> 144; default -> 72; };
        double scale=h/(double)(top+600+(w==480?96:60));
        double base=captionX("impact-guest-host",top,scale);
        double shift=captionX("impact-guest-client",top,scale)-base;
        if (Math.abs(shift-2*scale)>1) throw new AssertionError("Сдвиг цели "+shift);
        for (int slot=2;slot<4;slot++) {
            try (var replay=new CoopRoom()) {
                replay.mode=room.mode;
                replay.frame=packet;
                replay.slot=slot;
                String name="impact-guest-p"+(slot+1);
                var view=new CoopLab(replay,false,game);
                view.create();
                try {
                    view.resize(w,h);
                    CoopReference.capture(name,view,packet,w,h);
                    if (Math.abs(captionX(name,top,scale)-base)>.5)
                        throw new AssertionError("Сдвиг у союзника "+slot);
                } finally { view.dispose(); }
            }
        }
        System.out.printf("Camera %dx%d P2 dx=%.2f px, P1/P3/P4 stable%n",w,h,shift);
    }

    static void run(GalaxyShooterGame game,CoopLab host,CoopLab client,CoopRoom room,int w,int h) throws IOException {
        var battle=host.hostBattle();
        room.controls=CoopRoom.IDLE;
        for (int i=1;i<4;i++) {
            var peer=new CoopRoom.Peer();
            peer.seen=System.nanoTime();
            room.peers.set(i,peer);
        }
        battle.pause();
        battle.restart();
        battle.step(room);
        for (int i=1;i<4;i++) if (battle.pendingJoin(i)) battle.acceptJoin(i);
        CoopTransportCheck.resume(room,battle);
        verify(battle,0);
        var guest=battle.pilot(1);
        guest.takeDamage();
        verify(battle,2);
        for (int i=0;i<6;i++) battle.step(room);
        var packet=battle.snapshot();
        var late=decode(battle,packet,0);
        if (late.type(1)!=Recovery.ARMOR || late.age(1)!=100_000_000L)
            throw new AssertionError("Поздний снимок брони");
        verify(battle,2);
        pair("impact-guest",packet,host,client,w,h);
        cameras(game,room,packet,w,h);
        for (String role:new String[]{"host","client","p3","p4"}) {
            var image=new Pixmap(Gdx.files.local("coop/impact-guest-"+role+".png"));
            try {
                int top=switch (w) { case 480 -> 288; case 1024 -> 144; default -> 72; };
                double scale=h/(double)(top+600+(w==480?96:60));
                CoopReference.checkFlash(image,top,scale,role.equals("client"));
                int cx=(int)(guest.renderX()*scale), cy=(int)((top+guest.renderY())*scale);
                int red=0, radius=(int)(30*scale);
                for (int y=cy-radius;y<=cy+radius;y++) for (int x=cx-radius;x<=cx+radius;x++) {
                    int color=image.getPixel(x,y);
                    if ((color>>>24)>170 && (color>>>24)-((color>>>16)&255)>100 &&
                            Math.abs(((color>>>16)&255)-((color>>>8)&255))<45) red++;
                }
                if (red<25) throw new AssertionError("Не виден красный корабль P2 у "+role);
            } finally { image.dispose(); }
        }
        battle.pause();
        for (int i=0;i<90;i++) battle.step(room);
        if (decode(battle,battle.snapshot(),1).age(1)!=late.age(1))
            throw new AssertionError("На паузе защита истекла");
        CoopTransportCheck.resume(room,battle);
        battle.pilot(0).takeDamage();
        verify(battle,3);
        var both=battle.snapshot();
        if (decode(battle,both,0).camera.flash!=75f/255 || decode(battle,both,1).camera.flash!=67.5f/255)
            throw new AssertionError("Сложилась яркость вспышек");
        pair("impact-both",both,host,client,w,h);
        for (int i=0;i<60;i++) battle.step(room);
        verify(battle,0);
        if (guest.isVulnerable() || decode(battle,battle.snapshot(),1).age(1)!=1_100_000_000L)
            throw new AssertionError("Защита должна пережить вспышку");
        for (int i=0;i<12;i++) battle.step(room);
        if (!guest.isVulnerable() || decode(battle,battle.snapshot(),0).type(1)!=Recovery.NONE)
            throw new AssertionError("Защита не завершена на такте 78");
        guest.takeDamage();
        if (decode(battle,battle.snapshot(),0).type(1)!=Recovery.HULL)
            throw new AssertionError("Попадание в корпус");
        for (int i=0;i<20 && !guest.isDead();i++) guest.loseLife();
        if (!guest.isDead()) throw new AssertionError("Не получен смертельный удар");
        verify(battle,2);
        guest.reviveForWave(1,.7);
        verify(battle,0);
        if (decode(battle,battle.snapshot(),2).type(1)!=Recovery.RESPAWN || guest.isVulnerable())
            throw new AssertionError("Защита при возвращении");
        pair("respawn",battle.snapshot(),host,client,w,h);
        battle.pilot(2).takeDamage();
        verify(battle,4);
        room.peers.set(2,null);
        battle.step(room);
        verify(battle,0);
        battle.pilot(3).takeDamage();
        verify(battle,8);
        battle.pause();
        battle.restart();
        verify(battle,0);
        System.out.println("Co-op feedback passed "+w+"x"+h);
    }
}
