package com.mrtgames.core.coop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Последовательно меняет размер одного скрытого окна, сохраняя один и тот же бой. */
final class CoopResizeCheck {
    private final CoopRoom room=new CoopRoom(), guest=new CoopRoom();
    private final CoopLab host, client;
    private final int arena;
    private final int[][] sizes;
    private int index, width, height;
    private long deadline;

    CoopResizeCheck(GalaxyShooterGame game,int w,int h) {
        sizes=new int[][]{{w,h},{960,540},{1024,768},{480,900},{801,801},{1280,720},{w,h}};
        host=new CoopLab(room,true,game);
        host.create();
        arena=GamePanel.fieldWidth();
        for (int i=1;i<4;i++) {
            var peer=new CoopRoom.Peer();
            peer.accept(CoopRoom.IDLE);
            room.peers.set(i,peer);
        }
        host.startMatch();
        host.advanceHost(1f/60);
        guest.slot=1;
        guest.frame=room.frame;
        client=new CoopLab(guest,false,game);
        client.create();
        resize(w,h);
        deadline=System.nanoTime()+5_000_000_000L;
    }

    void resize(int w,int h) {
        width=w;
        height=h;
        host.resize(w,h);
        client.resize(w,h);
    }

    boolean advance() {
        if (index==sizes.length) return true;
        int[] size=sizes[index];
        if (width!=size[0] || height!=size[1] || Gdx.graphics.getBackBufferWidth()!=width
                || Gdx.graphics.getBackBufferHeight()!=height) {
            if (System.nanoTime()>deadline) throw new AssertionError("Нет события resize "+index);
            return false;
        }
        var battle=host.hostBattle();
        int tick=battle.tick;
        host.advanceHost(1f/60);
        if (battle.tick!=tick+1 || GamePanel.fieldWidth()!=arena) throw new AssertionError("Арена изменилась");
        for (var view:new CoopLab[]{host,client}) {
            String role=view==host?"host":"client";
            CoopReference.capture("resize-"+index+"-"+role,view,room.frame,width,height);
            checkAim(view,width,height,arena,view==host);
        }
        System.out.printf("Resize %dx%d arena=%d tick=%d%n",width,height,arena,battle.tick);
        if (++index==sizes.length) return true;
        deadline=System.nanoTime()+5_000_000_000L;
        if (!Gdx.graphics.setWindowedMode(sizes[index][0],sizes[index][1]))
            throw new AssertionError("Отказ изменения размера");
        return false;
    }

    // Независимо вычисляем границы FitViewport в координатах окна.
    static void checkAim(CoopLab view,int width,int height,int arena,boolean host) {
        int hudWidth=Math.min(arena,switch (width) {
            case 480 -> 525;
            case 801 -> 840;
            case 1024 -> 1072;
            default -> 1301;
        });
        float zoom=arena/(float)hudWidth;
        int top=Math.round((hudWidth==525?288:hudWidth<1120?144:72)*zoom);
        int bottom=Math.round((hudWidth<930?96:60)*zoom);
        int full=top+600+bottom;
        double scale=Math.min(width/(double)arena,height/(double)full);
        int vw=(int)Math.round(arena*scale), vh=(int)Math.round(full*scale);
        for (int x:new int[]{0,arena/2,arena-1}) for (int y:new int[]{0,300,599}) {
            var at=new Vector2((width-vw)/2+x*vw/(float)arena,
                    height-(height-vh)/2-vh+(top+y)*vh/(float)full);
            view.screenToHud(at);
            if (Math.abs(at.x-x)>.01 || Math.abs(at.y-y-56)>.01)
                throw new AssertionError("Прицел "+x+","+y+" -> "+at);
        }
        var button=new Vector2((width-vw)/2+(hudWidth-24)*vw/(float)hudWidth,
                height-(height-vh)/2-bottom*.5f*vh/full);
        view.screenToHud(button);
        if (view.overPause(button)!=host || view.overPause(button.sub(22*zoom,0)))
            throw new AssertionError("Границы паузы при ширине "+width);
    }

    void close() {
        client.dispose();
        host.dispose();
        try { guest.close(); room.close(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
