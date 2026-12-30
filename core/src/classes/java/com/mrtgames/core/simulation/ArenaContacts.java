package com.mrtgames.core.simulation;

import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.coop.GamePanel;

import static com.mrtgames.core.coop.GamePanel.*;

/** Размещение и физический контакт. Урон и подбор обрабатываются своими системами. */
final class ArenaContacts {
    private static final int TOKEN=10;
    private final Player[] solo=new Player[1];
    private Player[] pilots;

    void prepare(Player[] team) {
        solo[0]=GamePanel.player;
        pilots=team==null?solo:team;
        placeNew();
    }

    private static boolean alive(Player p) { return p!=null && !p.isDead(); }

    void placeNew() {
        for (int i=0;i<enemies.size();i++) {
            var enemy=enemies.get(i);
            if (enemy.needsPlacement()) place(enemy,null,enemy.getX(),enemy.getY(),enemy.getR());
        }
        for (int i=0;i<powerUps.size();i++) {
            var token=powerUps.get(i);
            if (token.needsPlacement()) place(null,token,token.getX(),token.getY(),TOKEN+4);
        }
    }

    // Волну выстраиваем за верхней границей. Обломки ищут свободное место рядом с точкой распада.
    private void place(Enemy ship,PowerUp token,double x,double y,int r) {
        boolean inbound=ship!=null && y<0;
        int edge=token==null?r:Player.pickupMargin()+4;
        for (int ring=0;ring<=Math.max(fieldWidth(),HEIGHT)/12+1;ring++) {
            int steps=Math.max(1,ring*8);
            for (int k=0;k<steps;k++) {
                double angle=k*2*Math.PI/steps;
                double px=x+12*ring*Math.cos(angle), py=y+12*ring*Math.sin(angle);
                if (px<edge || px>fieldWidth()-edge) continue;
                if (inbound ? py> -r || py< -HEIGHT : py<edge || py>HEIGHT-edge) continue;
                if (!free(px,py,r,ship,token,null)) continue;
                if (ship!=null) ship.place(px,py);
                else token.place(px,py);
                return;
            }
        }
        // При полностью занятой арене сохраняем награду, затем выполняем обычное раздвижение.
        if (ship!=null) ship.place(x,y);
        else token.place(x,y);
    }

    void placePilot(Player pilot) {
        double x=pilot.renderX(), y=pilot.renderY();
        int margin=Player.pickupMargin();
        for (int ring=0;ring<=Math.max(fieldWidth(),HEIGHT)/16+1;ring++) {
            int count=Math.max(1,ring*8);
            for (int i=0;i<count;i++) {
                double angle=i*2*Math.PI/count;
                double dx=16*ring*Math.cos(angle), dy=16*ring*Math.sin(angle);
                if (x+dx<margin || y+dy<margin || x+dx>fieldWidth()-margin || y+dy>HEIGHT-margin) continue;
                if (free(x+dx,y+dy,pilot.getR(),null,null,pilot)) {
                    pilot.separate(dx,dy);
                    return;
                }
            }
        }
        separate();
    }

    private boolean free(double x,double y,int r,Enemy self,PowerUp item,Player returning) {
        for (var p:pilots) if (p!=returning && alive(p) && overlaps(x-p.renderX(),y-p.renderY(),r+p.getR()+3)) return false;
        for (int i=0;i<enemies.size();i++) {
            var e=enemies.get(i);
            if (e!=self && !e.needsPlacement() && !e.isDead() && overlaps(x-e.getX(),y-e.getY(),r+e.getR()+2)) return false;
        }
        for (int i=0;i<powerUps.size();i++) {
            var t=powerUps.get(i);
            if (t!=item && !t.needsPlacement() && !t.shouldRemove() && overlaps(x-t.getX(),y-t.getY(),r+TOKEN+4)) return false;
        }
        return true;
    }

    private static boolean overlaps(double dx,double dy,double reach) {
        return dx*dx+dy*dy<reach*reach;
    }

    // Несколько проходов позволяют разойтись группе и прижатию к стене.
    void separate() {
        for (int pass=0;pass<5;pass++) {
            boolean moved=false;
            for (int i=0;i<pilots.length;i++) {
                var a=pilots[i];
                if (!alive(a)) continue;
                for (int k=i+1;k<pilots.length;k++) {
                    var b=pilots[k];
                    if (!alive(b)) continue;
                    moved|=push(a,b,null,null,a.renderX(),a.renderY(),b.renderX(),b.renderY(),a.getR()+b.getR());
                }
            }
            for (int i=0;i<enemies.size();i++) {
                var e=enemies.get(i);
                if (e.isDead()) continue;
                for (var p:pilots) if (alive(p))
                    moved|=push(p,null,null,e,p.renderX(),p.renderY(),e.getX(),e.getY(),p.getR()+e.getR());
                for (int k=i+1;k<enemies.size();k++) {
                    var other=enemies.get(k);
                    if (!other.isDead()) moved|=push(null,null,e,other,e.getX(),e.getY(),other.getX(),other.getY(),e.getR()+other.getR());
                }
            }
            if (!moved) break;
        }
    }

    void separateTokens() {
        for (int i=0;i<powerUps.size();i++) {
            var t=powerUps.get(i);
            if (t.shouldRemove()) continue;
            for (int k=0;k<enemies.size();k++) {
                var e=enemies.get(k);
                if (!e.isDead()) repel(t,e.getX(),e.getY(),e.getR()+TOKEN);
            }
            for (int k=0;k<i;k++) {
                var other=powerUps.get(k);
                if (!other.shouldRemove()) repel(t,other.getX(),other.getY(),2*TOKEN);
            }
        }
    }

    private static void repel(PowerUp t,double x,double y,double reach) {
        double dx=t.getX()-x,dy=t.getY()-y;
        if (!overlaps(dx,dy,reach)) return;
        double distance=Math.hypot(dx,dy);
        t.place(x+(distance==0?reach:reach*dx/distance),y+(distance==0?0:reach*dy/distance));
    }

    private static boolean push(Player p,Player q,Enemy a,Enemy b,double x,double y,double u,double v,double reach) {
        double dx=u-x,dy=v-y;
        if (!overlaps(dx,dy,reach)) return false;
        double distance=Math.hypot(dx,dy);
        double shift=(reach-distance+.1)*.5;
        double sx=distance==0?shift:dx*shift/distance;
        double sy=distance==0?0:dy*shift/distance;
        if (p!=null) p.separate(-sx,-sy);
        else a.place(x-sx,y-sy);
        if (q!=null) q.separate(sx,sy);
        else b.place(u+sx,v+sy);
        return true;
    }
}
