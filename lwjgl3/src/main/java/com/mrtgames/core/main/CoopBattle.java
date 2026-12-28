package com.mrtgames.core.main;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.menu.PartsMenu;
import com.mrtgames.core.simulation.GameSimulation;

import java.io.*;
import static com.mrtgames.core.main.GamePanel.*;

/** Прототип сопровождения. Командир ведёт забег, ведомые добавляют огонь в общую симуляцию. */
final class CoopBattle {
    private final GamePanel panel = new GamePanel();
    private final GameSimulation sim;
    private final Player[] ships = new Player[4];
    private final CoopRoom.Peer[] links = new CoopRoom.Peer[4];
    static final int HEADER=136+4*com.mrtgames.core.rendering.PilotHud.BYTES;
    static final int VERSION=0x4760;
    static final int PLAY=0, PAUSE=1, LEVEL=2, OVER=3;
    private final int[] votes = new int[4];
    int phase, level=1, tick;
    private int score;
    private CoopRoom link;

    boolean linked() { return link!=null; }

    void pause() {
        if (phase==PLAY || phase==PAUSE) phase=phase==PLAY?PAUSE:PLAY;
    }

    private boolean alive(int i) { return ships[i]!=null && !ships[i].isDead(); }

    private final boolean[] switchHeld=new boolean[4];
    private final boolean[] missileHeld=new boolean[4];
    private final int[] lastAim=new int[4];

    private CoopRoom.Input command(int i) {
        var cmd=i==0 ? link.controls : links[i].current();
        boolean toggle=cmd.x()==1277;
        if (phase==PLAY && toggle && !switchHeld[i] && ships[i].canSwitchFire()) ships[i].progress().toggleFire();
        switchHeld[i]=toggle;
        boolean missile=cmd.x()==1278;
        if (phase==PLAY && missile && !missileHeld[i]) {
            int before=bullets.size();
            ships[i].launchMissile();
            if (bullets.size()>before) bullets.get(before).shooter=ships[i];
        }
        missileHeld[i]=missile;
        if (missile || toggle) return new CoopRoom.Input(cmd.keys(),lastAim[i],cmd.y());
        if (cmd.x()<=1273) lastAim[i]=cmd.x();
        return cmd;
    }

    private void choose() {
        boolean complete=true;
        for (int i=0;i<4;i++) if (alive(i)) {
            var cmd=command(i);
            if (cmd.x()==1280 && cmd.y()==level%601 && cmd.keys()>=1 && cmd.keys()<=3)
                votes[i]=cmd.keys();
            if (votes[i]==0) complete=false;
        }
        if (!complete) return;
        for (int i=0;i<4;i++) if (alive(i)) {
            var pilot=ships[i];
            if (votes[i]==3) { pilot.gainLife(); pilot.gainArmor(1); }
            else pilot.improveWeapon(votes[i]==1);
        }
        java.util.Arrays.fill(votes,0);
        phase=PLAY;
    }
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final DataOutputStream out = new DataOutputStream(bytes);

    CoopBattle(GameMode mode) throws IOException {
        var profile = ProgressSave.coop();
        if (!profile.ready()) throw new IOException(profile.statusMessage());
        sim = panel.initializeRun(profile);
        resizeArena(1280, 720);
        while (getSelectedMode()!=java.util.Objects.requireNonNull(mode)) toggleSelectedMode();
        restartRun();
        ships[0] = player;
    }

    void close() { panel.dispose(); }

    private static void control(Player pilot, CoopRoom.Input input) {
        mouseX = input.x();
        mouseY = input.y();
        pilot.setWorldRelative(true);
        pilot.setUp((input.keys() & 1) != 0);
        pilot.setLeft((input.keys() & 2) != 0);
        pilot.setDown((input.keys() & 4) != 0);
        pilot.setRight((input.keys() & 8) != 0);
        pilot.setFiring((input.keys() & 16) != 0);
    }

    void step(CoopRoom room) {
        link=room;
        for (int i=1;i<4;i++) {
            var peer=room.peers.get(i);
            if (peer!=null && !peer.name.isBlank()) room.names[i]=peer.name;
        }
        if (phase==OVER) return;
        for (int i=1;i<4;i++) {
            var peer=room.peers.get(i);
            if (peer==links[i] || peer!=null && peer.seen==0) continue;
            links[i]=peer;
            votes[i]=0;
            ships[i]=null;
            if (peer!=null) {
                ships[i]=new Player();
                ships[i].resetForNewRun(getGameMode());
                ships[i].resizeField(i==1?.7:i==2?1.3:1.6);
            }
        }
        int lead=0;
        while (lead<4 && !alive(lead)) lead++;
        if (lead==4) { phase=OVER; return; }
        if (phase==PAUSE) return;
        if (phase==LEVEL) { choose(); return; }
        tick++;
        player=ships[lead];
        states=STATES.PLAY;
        for (int i=0;i<4;i++) if (alive(i) && i!=lead) {
            var pilot=ships[i];
            var cmd=command(i);
            control(pilot,cmd.x()>=1279?CoopRoom.IDLE:cmd);
            int before=bullets.size();
            pilot.update();
            for (int b=before;b<bullets.size();b++) bullets.get(b).shooter=pilot;
            for (var enemy: enemies) {
                if (!pilot.isVulnerable()) break;
                if (Math.hypot(enemy.getX()-pilot.getX(),enemy.getY()-pilot.getY())<=pilot.getR()+enemy.getR())
                    pilot.takeDamage();
            }
            sim.fire().intercept(pilot,sim.getWaveNumber());
            if (!pilot.isDead()) {
                player=pilot;
                int previousScore=pilot.getScore();
                sim.collectForTeammate();
                score+=pilot.getScore()-previousScore;
                player=ships[lead];
            }
        }
        var cmd=command(lead);
        control(player,cmd.x()>=1279?CoopRoom.IDLE:cmd);
        for (int i=0;i<4;i++) if (alive(i)) {
            var progress=ships[i].progress();
            long seed=sim.runSeed()^i;
            if (progress.ready()) ships[i].evolve(progress.evolution().choices(seed).get(0),seed);
            while (progress.awaitingPart()) progress.choosePart(new PartsMenu(seed,progress).choice());
        }
        int previous=player.getScore();
        sim.update(true);
        score+=player.getScore()-previous;
        for (int i=0;i<4;i++) if (i!=lead && alive(i)) {
            var pilot=ships[i];
            if (sim.getWaveNumber()>level || tick==1) {
                pilot.clearFault();
                pilot.rechargeForWave();
                pilot.progress().beginWave(sim.getWaveNumber());
            }
            pilot.progress().earn(sim.earnedExperience(),sim.runSeed()^i);
        }
        for (var shot:bullets) {
            if (shot.shooter==null) shot.shooter=player;
            if (!room.friendly || shot.isConsumed()) continue;
            for (var target:ships) {
                if (target==null || target==shot.shooter || target.isDead() || !target.isVulnerable()) continue;
                if (Math.hypot(target.getX()-shot.getX(),target.getY()-shot.getY())<=target.getR()+shot.getR()) {
                    target.takeDamage();
                    shot.consume();
                    break;
                }
            }
        }
        if (!alive(0) && !alive(1) && !alive(2) && !alive(3)) {
            phase=OVER;
            clearSavedProgress();
        } else if (sim.getWaveNumber()>level) {
            level=sim.getWaveNumber();
            phase=LEVEL;
        }
    }

    // Размер записи кратен шести для совместимости с транспортом ретранслятора.
    private void entity(int kind,double x,double y,double radius,int a,int b,int c) throws IOException {
        if (bytes.size()+12>65536) return;
        out.writeByte(kind);
        out.writeShort((int)x);
        out.writeShort((int)y);
        out.writeByte(Math.max(1,Math.min(255,(int)radius)));
        out.writeShort(a);
        out.writeShort(b);
        out.writeShort(c);
    }

    byte[] snapshot() throws IOException {
        bytes.reset();
        out.writeInt(fieldWidth());
        out.writeInt(sim.getWaveNumber());
        out.writeInt(score);
        for (var ship:ships) out.writeInt(ship==null?-1:ship.progress().hp());
        link.writeNames(out);
        out.writeInt(tick);
        out.writeByte(phase);
        out.writeBoolean(link.friendly);
        for (int vote:votes) out.writeByte(vote);
        out.writeShort(VERSION+getGameMode().ordinal());
        for (var pilot:ships) com.mrtgames.core.rendering.PilotHud.write(out,pilot);
        if (bytes.size()!=HEADER) throw new IOException("Invalid HUD size");
        for (int i=0;i<4;i++) if (alive(i)) {
            var ship=ships[i];
            entity(i,ship.getX(),ship.getY(),ship.getR(),(int)ship.heading(),ship.progress().maxHp(),ship.getArmor()+256*Math.min(255,ship.missiles));
        }
        for (var enemy:enemies) {
            var spec=enemy.spec();
            entity(4,enemy.getX(),enemy.getY(),enemy.getR(),spec.role().ordinal(),
                    spec.rank()+16*spec.boss().ordinal(),Math.floorMod(spec.seed(),3));
        }
        for (var b:bullets) entity(6,b.getX(),b.getY(),b.getR(),(int)Math.toDegrees(Math.atan2(b.velocityY(),b.velocityX())),b.missile?1:0,0);
        for (var item:powerUps) entity(7,item.getX(),item.getY(),16,item.getType(),0,0);
        for (int i=0;i<sim.fire().size();i++) {
            var shot=sim.fire().shot(i);
            entity(8,shot.x(),shot.y(),5,0,0,0);
        }
        var fire=sim.fire();
        if (fire.shooter()!=null) for (int i=0;i<fire.rays();i++)
            entity(10,fire.shooter().getX(),fire.shooter().getY(),1,(int)Math.toDegrees(fire.direction(i)),(int)(100*fire.progress()),0);
        for (var fx:explosions) entity(9,fx.centerX(),fx.centerY(),fx.radius(),0,0,0);
        return bytes.toByteArray();
    }
}
