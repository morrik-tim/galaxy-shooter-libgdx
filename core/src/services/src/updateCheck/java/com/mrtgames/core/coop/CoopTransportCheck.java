package com.mrtgames.core.coop;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import com.mrtgames.core.entities.player.FlightPrediction;

/** Проверки до запуска боя, без подключения к сети. */
final class CoopTransportCheck {
    static void run(CoopLab host,CoopRoom room) throws IOException {
        var peer=new CoopRoom.Peer();
        var aim=new CoopRoom.Input(1,500,40);
        var missile=new CoopRoom.Input(1,1278,40);
        var toggle=new CoopRoom.Input(1,1277,40);
        var vote=new CoopRoom.Input(2,1280,77);
        for (int i=0;i<60;i++) peer.accept(new CoopRoom.Input(1,i,40));
        if (peer.current(true).x()!=59) throw new AssertionError("Старое движение");
        for (var cmd:new CoopRoom.Input[]{missile,missile,aim,toggle,aim}) peer.accept(cmd);
        for (var cmd:new CoopRoom.Input[]{missile,aim,toggle,aim})
            if (!cmd.equals(peer.current(true))) throw new AssertionError("Порядок нажатий");
        peer.accept(missile);
        peer.accept(vote);
        if (!vote.equals(peer.current(false))) throw new AssertionError("Голос");
        peer.seen-=600_000_000L;
        if (peer.current(true)!=CoopRoom.IDLE) throw new AssertionError("Залипший ввод");

        try (var guest=new CoopRoom()) {
            guest.slot=1;
            var fire=new CoopRoom.Input(17,500,40);
            peer.accept(vote);
            peer.current(false);
            guest.submit(vote,false);
            guest.submit(fire,true);
            for (int i=0;i<60;i++) guest.submit(new CoopRoom.Input(17,i,40),true);
            guest.submit(aim,true);
            peer.accept(guest.outgoing());
            peer.accept(guest.outgoing());
            if (!fire.equals(peer.current(true)) || !aim.equals(peer.current(true)))
                throw new AssertionError("Потерян короткий выстрел или накопились движения прицела");
            guest.submit(missile,true);
            guest.submit(aim,true);
            guest.submit(toggle,true);
            guest.submit(aim,true);
            for (var cmd:new CoopRoom.Input[]{missile,aim,toggle,aim})
                if (!cmd.equals(guest.outgoing())) throw new AssertionError("Остановка отправки");
            guest.submit(missile,true);
            guest.submit(vote,false);
            if (!vote.equals(guest.outgoing())) throw new AssertionError("Старое нажатие перед голосом");
        }
        var battle=host.hostBattle();
        int tick=battle.tick;
        host.advanceHost(1f/60);
        var data=room.frame;
        host.advanceHost(1f/120);
        if (data!=room.frame || !OnlineRelay.sameFrame(data,battle.snapshot()))
            throw new AssertionError("Повторная отправка");
        host.advanceHost(1f/120);
        if (battle.tick!=tick+2 || OnlineRelay.sameFrame(data,room.frame))
            throw new AssertionError("Потерян такт симуляции");
        motion(battle);
        System.out.println("Co-op transport: 120 Hz, frame comparison, input edges, stale controls passed");
    }

    static void resume(CoopRoom room,CoopBattle battle) throws IOException {
        var data=ByteBuffer.wrap(battle.snapshot());
        int run=Short.toUnsignedInt(data.getShort(CoopBattle.SNAPSHOT_OFFSET-2));
        int round=data.getInt(CoopBattle.HEADER-108);
        int tick=battle.tick;
        var ready=new CoopRoom.Input(CoopBattle.PAUSE_READY,1280,round);
        room.submit(ready,false);
        battle.step(room);
        if (battle.phase!=CoopBattle.PAUSE) throw new AssertionError("Хост снял паузу без гостей");
        for (int i=1;i<4;i++) {
            var peer=room.peers.get(i);
            if (peer==null) continue;
            if (peer.waiting()) peer.accept(new CoopRoom.Input(12,1279,run%601));
            peer.accept(ready);
        }
        battle.step(room);
        if (battle.phase!=CoopBattle.PLAY || battle.tick!=tick) throw new AssertionError("Возобновление боя");
        room.submit(CoopRoom.IDLE,true);
    }

    private static void motion(CoopBattle battle) throws IOException {
        var pilot=battle.pilot(1);
        double x=pilot.renderX(),y=pilot.renderY();
        var out=new ByteArrayOutputStream();
        FlightPrediction.write(new DataOutputStream(out),pilot);
        if (out.size()!=FlightPrediction.BYTES) throw new AssertionError("Motion size");
        var data=ByteBuffer.wrap(out.toByteArray());
        var view=new FlightPrediction();
        for (int keys:new int[]{1,33}) {
            view.reset();
            for (int i=0;i<=9;i++)
                view.update(data.rewind(),10,x,y,180,keys,x,y+60,1f/60,2);
            if ((keys==1?view.y()<=y:view.y()>=y) || Math.abs(view.angle())!=180)
                throw new AssertionError("Direction "+keys);
            double stop=view.y();
            for (int i=0;i<30;i++) view.update(data.rewind(),10,x,y,180,keys,x,y+60,1f/60,2);
            if (Math.abs(view.y()-stop)>.001) throw new AssertionError("Prediction horizon");
            view.update(data.rewind(),40,x-50,y-50,0,keys,x,y,.1,2);
            if (view.x()!=x-50 || view.y()!=y-50) throw new AssertionError("Reconnect");
            view.update(data.rewind(),42,x-40,y-50,0,0,x,y,1f/60,2);
            if (view.x()<=x-50 || view.x()>=x-40) throw new AssertionError("Correction");
            view.reset();
            view.update(data.rewind(),1,x,y,0,0,x,y,0,2);
            if (view.x()!=x || view.y()!=y) throw new AssertionError("Reset");
        }
        timing();
        // Равномерный полёт со скоростью 120 пикселей/с без торможения и тяги.
        data.putFloat(0,120).putFloat(4,0).putFloat(16,1);
        for (int fps:new int[]{30,60,120,144}) {
            view.reset();
            view.update(data.rewind(),1,x,y,0,0,x,y,0,2);
            for (int i=1;i<=fps;i++) {
                view.update(data.rewind(),1,x,y,0,0,x,y,1.0/fps,2);
                double expected=x+120*Math.min(.15,i/(double)fps);
                if (Math.abs(view.x()-expected)>.001) throw new AssertionError("Плавность "+fps+" Гц, кадр "+i);
            }
            // Хост публикует 30 снимков/с, частота монитора гостя независима.
            view.reset();
            double previous=x;
            for (int i=0;i<=fps;i++) {
                int tick=2*(i*30/fps);
                view.update(data.rewind(),tick,x+2*tick,y,0,0,x,y,1.0/fps,2);
                double dx=view.x()-previous;
                if (i>fps/2 && Math.abs(dx-120.0/fps)>.25)
                    throw new AssertionError("Рывок на новом снимке "+fps+" Гц, шаг "+dx);
                previous=view.x();
            }
            if (Math.abs(view.x()-x-124)>.9) throw new AssertionError("Лишний кадр упреждения "+fps);
        }
        if (x!=pilot.renderX() || y!=pilot.renderY()) throw new AssertionError("Host moved");
        System.out.println("Flight prediction: ship/world, horizon, reconnect, correction and reset passed");
    }

    private static void timing() {
        var clock=new SnapshotTiming();
        clock.advance(0,0,true);
        for (int i=1;i<=60;i++) {
            for (int j=0;j<3;j++) clock.advance(i*2-2,1.0/120,false);
            clock.advance(i*2,1.0/120,false);
        }
        if (clock.leadTicks()!=2 || Math.abs(clock.blendSeconds()-1f/30)>.001)
            throw new AssertionError("Повтор кадра искажает интервал");
        for (int i=1;i<=60;i++) clock.advance(120+i*6,.1,false);
        if (clock.leadTicks()!=6 || clock.blendSeconds()!=.08f) throw new AssertionError("Предел упреждения");
        for (int i=1;i<=60;i++) clock.advance(480+i*2,1.0/30,false);
        if (clock.leadTicks()!=2) throw new AssertionError("Возврат к штатной частоте");
        clock.advance(600,.3,false);
        if (!clock.advance(602,.06,false) || !clock.advance(603,.4,false)
                || !clock.advance(1,0,false) || clock.leadTicks()!=2)
            throw new AssertionError("Восстановление связи или рестарт");
    }
}
