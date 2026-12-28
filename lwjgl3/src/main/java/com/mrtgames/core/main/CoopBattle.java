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
    private final LanRoom.Peer[] links = new LanRoom.Peer[4];
    private final int[] respawn = new int[4];
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final DataOutputStream out = new DataOutputStream(bytes);

    CoopBattle() throws IOException {
        var profile = ProgressSave.coop();
        if (!profile.ready()) throw new IOException(profile.statusMessage());
        sim = panel.initializeRun(profile);
        resizeArena(1280, 720);
        restartRun();
        ships[0] = player;
    }

    void close() { panel.dispose(); }

    private static void control(Player pilot, LanRoom.Input input) {
        mouseX = input.x();
        mouseY = input.y();
        pilot.setWorldRelative(true);
        pilot.setUp((input.keys() & 1) != 0);
        pilot.setLeft((input.keys() & 2) != 0);
        pilot.setDown((input.keys() & 4) != 0);
        pilot.setRight((input.keys() & 8) != 0);
        pilot.setFiring((input.keys() & 16) != 0);
    }

    void step(LanRoom room) {
        if (player.isDead()) return;
        for (int i = 1; i < ships.length; i++) {
            var peer = room.peers.get(i);
            if (peer == null || peer.seen == 0) {
                ships[i] = null;
                continue;
            }
            if (links[i] != peer || ships[i] == null) {
                links[i] = peer;
                respawn[i] = 0;
                ships[i] = new Player();
                ships[i].resetForNewRun(getGameMode());
                ships[i].resizeField(i == 1 ? .7 : i == 2 ? 1.3 : 1.6);
            }
            var pilot = ships[i];
            if (pilot.isDead()) {
                if (--respawn[i] <= 0) ships[i] = null;
                continue;
            }
            control(pilot, peer.current());
            pilot.update();
            for (var enemy : enemies) {
                if (!pilot.isVulnerable()) break;
                double x = enemy.getX() - pilot.getX(), y = enemy.getY() - pilot.getY();
                double radius = pilot.getR() + enemy.getR();
                if (x*x + y*y <= radius*radius) pilot.takeDamage();
            }
            for (int n = 0; pilot.isVulnerable() && n < sim.fire().size(); n++) {
                var shot = sim.fire().shot(n);
                if (Math.hypot(shot.x()-pilot.getX(), shot.y()-pilot.getY()) <= pilot.getR()+5)
                    pilot.takeDamage();
            }
            if (pilot.isDead()) respawn[i] = 300;
        }
        control(player, room.controls);
        var progress = player.progress();
        if (progress.ready()) player.evolve(progress.evolution().choices(sim.runSeed()).get(0), sim.runSeed());
        while (progress.awaitingPart()) progress.choosePart(new PartsMenu(sim.runSeed(), progress).choice());
        sim.update();
    }

    private void dot(int kind, double x, double y, double radius) throws IOException {
        out.writeByte(kind);
        out.writeShort((int)x);
        out.writeShort((int)y);
        out.writeByte(Math.max(2, Math.min(255, (int)radius)));
    }

    byte[] snapshot() throws IOException {
        bytes.reset();
        out.writeInt(fieldWidth());
        out.writeInt(sim.getWaveNumber());
        out.writeInt(player.getScore());
        for (var ship : ships) out.writeInt(ship == null ? -1 : ship.progress().hp());
        for (int i = 0; i < ships.length; i++) {
            var ship = ships[i];
            if (ship != null && !ship.isDead()) dot(i, ship.getX(), ship.getY(), ship.getR());
        }
        for (var enemy : enemies) dot(enemy.boss() == null ? 4 : 5, enemy.getX(), enemy.getY(), enemy.getR());
        for (var b : bullets) dot(6, b.getX(), b.getY(), b.getR());
        for (var bonus : powerUps) dot(7, bonus.getX(), bonus.getY(), bonus.getR());
        for (int i = 0; i < sim.fire().size(); i++) {
            var shot = sim.fire().shot(i);
            dot(8, shot.x(), shot.y(), 5);
        }
        return bytes.toByteArray();
    }
}
