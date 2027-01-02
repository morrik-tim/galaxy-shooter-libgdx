package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.spawning.ShipSpec;
import java.io.IOException;
import java.util.Set;

import static com.mrtgames.core.coop.GamePanel.*;

/** Один настоящий снимок симуляции для двух ролей. Сеть и сохранения игрока не нужны. */
final class CoopReference {
    static void run(GalaxyShooterGame game,int w,int h) throws IOException {
        try (var room=new CoopRoom(); var guest=new CoopRoom()) {
            room.mode=guest.mode=GameMode.HARDCORE;
            room.names[0]="Ведущий";
            guest.slot=1;
            var host=new CoopLab(room,true,game);
            var client=new CoopLab(guest,false,game);
            host.create();
            try {
                host.resize(w,h);
                for (int i=1;i<4;i++) {
                    var peer=new CoopRoom.Peer();
                    peer.seen=System.nanoTime();
                    peer.name=i==1?"ДлинноеИмя12":"Pilot"+(i+1);
                    room.peers.set(i,peer);
                }
                // Шаги со стороны хоста до старта первой волны.
                host.startMatch();
                CoopTransportCheck.run(host,room);
                host.advanceHost(.75f);
                if (room.frame.length==0) throw new AssertionError("Нет снимка хоста");
                guest.frame=room.frame;
                client.create();
                client.resize(w,h);
                pair("wave",room.frame,host,client,w,h);
                for (int i=0;i<60 && enemies.isEmpty();i++) host.advanceHost(.1f);
                if (enemies.isEmpty()) throw new AssertionError("Нет первой волны");
                enemies.clear();
                for (int i=0;i<3;i++) {
                    var spec=new ShipSpec(ShipSpec.Role.SCOUT,1,ShipSpec.Rarity.COMMON,Set.of(),ShipSpec.Boss.NONE,0,33+i);
                    var enemy=new Enemy(spec,1);
                    enemy.place((i+1)*fieldWidth()/4,120);
                    enemies.add(enemy);
                }
                bullets.add(new Bullet(270,fieldWidth()/2,240,player.progress(),false));
                // Как в SoloReference, снимаем разведчиков и пулю до первого шага движения.
                pair("placed",host.hostBattle().snapshot(),host,client,w,h);
                room.peers.get(2).seen=0;
                room.peers.get(2).reserveSeconds=299;
                host.advanceHost(1f/60);
                pair("disconnected",host.hostBattle().snapshot(),host,client,w,h);
                room.peers.get(2).accept(CoopRoom.IDLE);
                var ring=new com.mrtgames.core.effects.Explosion(140,190,8,48);
                explosions.add(ring);
                for (int age=0;age<=20;age++) {
                    if (age>0 && ring.update()) explosions.remove(ring);
                    if (age!=0 && age!=6 && age!=20) continue;
                    byte[] data=host.hostBattle().snapshot();
                    pair("ring-"+age,data,host,client,w,h);
                    for (int slot=2;slot<4;slot++) {
                        try (var replay=new CoopRoom()) {
                            replay.slot=slot;
                            replay.mode=room.mode;
                            replay.frame=data;
                            var view=new CoopLab(replay,false,game);
                            view.create();
                            try {
                                view.resize(w,h);
                                capture("ring-"+age+"-p"+(slot+1),view,data,w,h);
                            } finally { view.dispose(); }
                        }
                    }
                }
                room.peers.set(2,null);
                host.advanceHost(1f/60);
                pair("arena",room.frame,host,client,w,h);
                // Взрыв корабля, которого не было в предыдущем снимке.
                enemies.clear();
                var spec=new ShipSpec(ShipSpec.Role.TANK,3,ShipSpec.Rarity.COMMON,Set.of(),ShipSpec.Boss.FLAGSHIP,0,33);
                var boss=new Enemy(spec,100);
                boss.place(fieldWidth()/2,140);
                enemies.add(boss);
                var wreck=new Enemy(spec,100);
                wreck.place(fieldWidth()/3,320);
                explosions.add(wreck.breakup());
                texts.add(new com.mrtgames.core.effects.Text(fieldWidth()/2,380,1500,"+100",java.awt.Color.CYAN));
                powerUps.add(new com.mrtgames.core.entities.PowerUp(1,fieldWidth()*2/3,320));
                player.addScore(1234);
                player.improveWeapon(true);
                host.advanceHost(.15f);
                pair("boss",room.frame,host,client,w,h);
                room.peers.set(3,null);
                host.advanceHost(1f/60);
                pair("duo",room.frame,host,client,w,h);
                room.controls=new CoopRoom.Input(1|16|32,1273,120);
                host.advanceHost(.12f);
                if (player.engineDemand()<=0 || bullets.stream().noneMatch(b->b.shooter==player))
                    throw new AssertionError("Тяга или стрельба хоста");
                pair("thrust",room.frame,host,client,w,h);
                room.controls=CoopRoom.IDLE;
                player.takeDamage();
                host.advanceHost(.1f);
                pair("impact",room.frame,host,client,w,h);
                pauseAndPickup(room,host,client,w,h);
                room.peers.set(1,null);
                // После шага глобальный прицел принадлежит последнему активному пилоту.
                room.controls=new CoopRoom.Input(0,1273,120);
                host.advanceHost(1f/60);
                if (mouseX!=fieldWidth()) throw new AssertionError("Правый край прицела "+mouseX+" / "+fieldWidth());
                capture("alone",host,room.frame,w,h);
                CoopFeedbackCheck.run(game,host,client,room,w,h);
                // После рестарта подмешиваем снимок из первого забега.
                var restarted=host.hostBattle().snapshot();
                client.drawSnapshot(restarted,1f/60);
                client.drawSnapshot(room.frame,1f/60);
                int run=java.nio.ByteBuffer.wrap(restarted).getShort(CoopBattle.SNAPSHOT_OFFSET-2)&65535;
                var marker=guest.outgoing();
                if (marker.x()!=1279 || marker.keys()!=12 || marker.y()!=run%601)
                    throw new AssertionError("Старый снимок изменил забег");
                room.receive(room.peers.get(1),1,marker);
                client.drawSnapshot(host.hostBattle().snapshot(),1f/60);
                if (guest.outgoing().x()==1279) throw new AssertionError("Подтверждение рестарта не завершено");
                System.out.println("Restart handshake and delayed snapshot passed");
                var battle=host.hostBattle();
                battle.phase=CoopBattle.PLAY;
                battle.step(room);
                var career=new com.mrtgames.core.save.PilotCareer(com.mrtgames.core.screens.settings.GameSettings.pilotId());
                long before=career.totals(BuildInfo.CHANNEL,room.mode,true).runs();
                client.drawSnapshot(battle.snapshot(),0);
                guest.error="Test connection loss";
                client.dispose();
                if(career.totals(BuildInfo.CHANNEL,room.mode,true).runs()!=before)
                    throw new AssertionError("Disconnect finalized reserved run");
                if(career.history(BuildInfo.CHANNEL,room.mode,true).stream().noneMatch(e->
                        e.result().runId().equals(battle.resultId()) && e.status().equals("pending")))
                    throw new AssertionError("Reserved contribution not persisted");
                guest.error=null;
                client=new CoopLab(guest,false,game);
                client.create(); client.resize(w,h);
                client.drawSnapshot(battle.snapshot(),0);
                for(int slot=0;slot<2;slot++) for(int mark=0;mark<slot+1;mark++) {
                    var ship=battle.pilot(slot).progress(); long seed=42+mark;
                    ship.earn(ship.xpToEvolution(),seed);
                    ship.evolve(ship.evolution().choices(seed).get(0),seed);
                }
                pair("mk-growth",battle.snapshot(),host,client,w,h);
                battle.step(room);
                if(battle.phase!=CoopBattle.LEVEL) throw new AssertionError("Expected upgrade");
                capture("upgrade-client",client,battle.snapshot(),w,h);
                battle.phase=CoopBattle.OVER;
                byte[] result=battle.snapshot();
                capture("career-result-client",client,result,w,h);
                client.drawSnapshot(result,0);
                if (career.totals(BuildInfo.CHANNEL,room.mode,true).runs()!=before+1)
                    throw new AssertionError("Career result missing or duplicated");
                System.out.println("Guest disconnect reserve, recreated client, final replacement and duplicate snapshot passed");

            } finally {
                client.dispose();
                host.dispose();
            }
        }
    }

    private static void pauseAndPickup(CoopRoom room,CoopLab host,CoopLab client,int w,int h) throws IOException {
        var battle=host.hostBattle();
        var guest=battle.pilot(1);
        int tick=battle.tick, before=guest.missiles, own=battle.pilot(0).missiles;
        var item=new PowerUp(PowerUp.TYPE_MISSILE,guest.getX(),guest.getY());
        powerUps.add(item);
        byte sound=Sfx.PICKUP.sequence();
        battle.pause();
        host.advanceHost(.25f);
        capture("pause-host",host,room.frame,w,h);
        capture("pause-client",client,room.frame,w,h);
        if (battle.tick!=tick || guest.missiles!=before || item.isCollected() || Sfx.PICKUP.sequence()!=sound)
            throw new AssertionError("Подбор во время паузы");
        CoopTransportCheck.resume(room,battle);
        host.advanceHost(1f/60);
        if (guest.missiles!=before+1 || battle.pilot(0).missiles!=own || Sfx.PICKUP.sequence()!=(byte)(sound+1))
            throw new AssertionError("Подбор ракеты гостем");
        // Хост и гость в одной JVM. Счётчик увеличивается один раз у каждого.
        capture("pickup-host",host,room.frame,w,h);
        capture("pickup-client",client,room.frame,w,h);
        client.drawSnapshot(room.frame,0);
        if (Sfx.PICKUP.sequence()!=(byte)(sound+2)) throw new AssertionError("Повтор звука подбора");
    }

    static void pair(String scene,byte[] data,CoopLab host,CoopLab client,int w,int h) {
        if (data.length>65536 || (data.length-28)%6!=0)
            throw new AssertionError("GS01: "+scene+" "+data.length);
        // Дождаться конца клиентской интерполяции (до 80 мс), затем заморозить фон для обеих ролей.
        client.drawSnapshot(data,.1f);
        capture(scene+"-host",host,data,w,h);
        capture(scene+"-client",client,data,w,h);
        // Сравниваем верхнюю панель и часть мира вне области локальных меток пилотов.
        var left=new Pixmap(Gdx.files.local("coop/"+scene+"-host.png"));
        var right=new Pixmap(Gdx.files.local("coop/"+scene+"-client.png"));
        try {
            int top=switch (w) { case 480 -> 288; case 1024 -> 144; default -> 72; };
            double scale=h/(double)(top+600+(w==480?96:60));
            if (Math.abs(fieldWidth()*scale-w)>1) throw new AssertionError("Боковые зазоры");
            int end=(int)((top+(scene.startsWith("impact")?0:400))*scale);
            for (int y=0;y<end;y++) for (int x=0;x<w;x++) {
                int a=left.getPixel(x,y), b=right.getPixel(x,y);
                if (a==b) continue;
                for (int shift=8;shift<=24;shift+=8)
                    if (Math.abs(((a>>>shift)&255)-((b>>>shift)&255))>4)
                        throw new AssertionError(scene+" расходится в "+x+","+y);
            }
            if (scene.startsWith("impact")) {
                checkFlash(left,top,scale,!scene.equals("impact-guest"));
                checkFlash(right,top,scale,!scene.equals("impact"));
            }
            if (scene.equals("boss")) {
                int different=0;
                for (int y=(int)((top+600)*scale)+1;y<h;y++) for (int x=0;x<w*9/10;x++)
                    if (Math.abs((left.getPixel(x,y)>>>24)-(right.getPixel(x,y)>>>24))>50) different++;
                if (different<5) throw new AssertionError("Личные приборы не различаются");
            }
        } finally { left.dispose(); right.dispose(); }
    }

    static void checkFlash(Pixmap image,int top,double scale,boolean expected) {
        // Белая вспышка поднимает все три канала. Проверяем тёмный участок вдали от объектов.
        int y=(int)((top+60)*scale);
        for (int shift=8;shift<=24;shift+=8) {
            int sum=0;
            for (int x=10;x<110;x++) sum+=(image.getPixel(x,y)>>>shift)&255;
            if (expected ? sum<5000 : sum>3000)
                throw new AssertionError("Вспышка камеры, ожидание="+expected+", канал="+shift+", среднее="+sum/100);
        }
    }

    static void capture(String name,CoopLab match,byte[] data,int w,int h) {
        match.drawSnapshot(data,0);
        Pixmap pixels=Pixmap.createFromFrameBuffer(0,0,w,h);
        try {
            if (Gdx.gl.glGetError()!=0) throw new AssertionError(name);
            int bright=0;
            for (int y=0;y<h;y+=2) for (int x=0;x<w;x+=2)
                if ((pixels.getPixel(x,y)>>>24)>180) bright++;
            if (bright<100) throw new AssertionError("Пустой кадр "+name);
            PixmapIO.writePNG(Gdx.files.local("coop/"+name+".png"),pixels,4,true);
        } finally { pixels.dispose(); }
    }
}
