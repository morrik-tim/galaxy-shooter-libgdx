package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.spawning.ShipSpec;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;

import static com.mrtgames.core.coop.GamePanel.*;

/** Две камеры на одних часах, настоящий TLS-ретранслятор. Запуск только с -PcoopTrace. */
final class CoopTraceProbe {
    static void run(GalaxyShooterGame game,int w,int h) {
        try (var a=new CoopRoom(""); var b=new CoopRoom(a.code)) {
            if ((CoopBattle.HEADER-28)%6!=0) throw new AssertionError("GS01");
            var host=new CoopLab(a,true,game);
            var guest=new CoopLab(b,false,game);
            host.create();
            try {
                host.resize(w,h);
                long deadline=System.nanoTime()+6_000_000_000L;
                while (a.peers.get(1)==null && System.nanoTime()<deadline) Thread.sleep(5);
                if (a.peers.get(1)==null) throw new AssertionError("Нет подключения");
                host.advanceHost(1f/60);
                while (b.frame.length<CoopBattle.HEADER && System.nanoTime()<deadline) Thread.sleep(5);
                if (b.frame.length<CoopBattle.HEADER) throw new AssertionError("Нет первого снимка");
                guest.create();
                guest.resize(w,h);
                long next=System.nanoTime();
                for (int i=0;i<720;i++) {
                    if (a.error!=null || b.error!=null) throw new AssertionError("Соединение прервано");
                    if (i==90 || i==300 || i==510) scene(i==300);
                    if (i>=510) {
                        while (bullets.size()<350)
                            bullets.add(new Bullet(270,20+bullets.size()%25,300+bullets.size()%200,player.progress(),false));
                        while (explosions.size()<35) explosions.add(new Explosion(30+explosions.size()*30,260,8,48));
                    }
                    // Уникальные координаты отличают команды без изменения формата пакета.
                    b.controls=new CoopRoom.Input(0,200+2*(i%450),260+2*(i/450));
                    b.trace.log(System.nanoTime(),"input",1,-1,CoopTrace.key(b.controls),0);
                    host.advanceHost(1f/60);
                    host.present(a.frame,1f/60);
                    guest.present(b.frame,1f/60);
                    Gdx.gl.glFlush();
                    if (host.hostBattle().tick!=i+2) throw new AssertionError("Бой остановился "+i);
                    next=Math.max(next+16_666_667L,System.nanoTime());
                    LockSupport.parkNanos(next-System.nanoTime());
                }
                if (Gdx.gl.glGetError()!=0) throw new AssertionError("OpenGL");
            } finally { guest.dispose(); host.dispose(); }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    static void scene(boolean boss) {
        enemies.clear();
        for (int i=0;i<(boss?1:8);i++) {
            var spec=new ShipSpec(boss?ShipSpec.Role.GUARDIAN:ShipSpec.Role.SCOUT,boss?3:1,
                    boss?ShipSpec.Rarity.LEGENDARY:ShipSpec.Rarity.COMMON,
                    boss?Set.of(ShipSpec.Mod.ARMOR,ShipSpec.Mod.REGEN,ShipSpec.Mod.SHIELD,ShipSpec.Mod.RESIST):Set.of(),
                    boss?ShipSpec.Boss.DREADNOUGHT:ShipSpec.Boss.NONE,0,33+i);
            var enemy=new Enemy(spec,boss?25:1);
            enemy.place((i+1)*fieldWidth()/(boss?2:9),80);
            enemies.add(enemy);
        }
    }
}
