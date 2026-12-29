package com.mrtgames.core.verification.balance;

import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.SimulationFixture;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.*;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import static com.mrtgames.core.coop.GamePanel.*;
import static com.mrtgames.core.entities.player.progression.RunStats.Key.*;

/** Независимые бои с одинаковыми волнами и прицеливанием. Не заменяют непрерывный забег. */
public final class BuildBalance {
    private static Loadout build(SetName set) {
        Loadout parts=Loadout.STOCK;
        if (set!=SetName.NONE) for (Slot slot : Slot.values()) {
            for (Part part : Part.values()) if (part.slot==slot && part.set==set) {
                parts=parts.with(slot,part);
                break;
            }
            if (parts.count(set)==5) break;
        }
        return parts;
    }

    public static void main(String[] args) {
        if (!GameDataDirectory.resolve("progress.sav").getParent().endsWith("build-balance"))
            throw new IllegalStateException("Нужна изолированная папка");
        var sim=SimulationFixture.start(new ProgressSave());
        for (var mode : GameMode.values()) {
            while (getSelectedMode()!=mode) toggleSelectedMode();
            for (var set : SetName.values()) {
                var gear=build(set);
                long gun=0, missile=0, blast=0, fire=0, repaired=0;
                int lost=0, stalled=0, dry=0, frames=0, rounds=0, broken=0;
                for (int wave=1;wave<=200;wave++) {
                    restartRun();
                    long seed=2389L+wave;
                    sim.resumeAtWave(wave,RivalFleet.EMPTY,seed);
                    var ship=player.progress();
                    for (int i=0;i<(wave-1)/40;i++) {
                        ship.earn(ship.xpToEvolution(),seed);
                        player.evolve(ship.evolution().choices(seed).get(0),seed);
                    }
                    ship.equip(gear);
                    player.restoreFromCheckpoint(ship.snapshot(),0,Math.min(5,wave/20),0,4,mode,500,ship.maxArmor());
                    if ((wave > 120) != (ship.evolution().ability() != null))
                        throw new AssertionError("Порог способности MK IV на волне " + wave);
                    while (ship.hp()<ship.maxHp()) player.gainLife();
                    if (mode!=getGameMode() || ship.hp()!=ship.maxHp()) throw new AssertionError("Начальные условия");
                    long baseline=ship.stats().get(REPAIRED);
                    int tick=0;
                    Enemy previous=null;
                    double lastX=0, lastY=0;
                    while (!player.isDead() && sim.getWaveNumber()<=wave && tick<5400) {
                        tick++;
                        if (ship.ready()) player.evolve(ship.evolution().choices(seed).get(0),seed);
                        Enemy target=null;
                        double best=Double.MAX_VALUE;
                        for (var e:enemies) {
                            double d=Math.hypot(e.getX()-player.getX(),e.getY()-player.getY());
                            if (d<best) { target=e; best=d; }
                        }
                        if (target!=null) {
                            // При затяжной погоне берём упреждение, без патронов идём на таран.
                            boolean chase = tick > 2700 && enemies.size() == 1;
                            boolean ram = chase && player.getAmmo() == 0;
                            double lead = chase && previous == target ? Math.min(45, best / 7) : 0;
                            mouseX=(int)(target.getX() + lead * (target.getX() - lastX));
                            mouseY=(int)(target.getY() + lead * (target.getY() - lastY));
                            previous=target;
                            lastX=target.getX();
                            lastY=target.getY();
                            player.setFiring(best<430);
                            player.setRight(!ram && best<175);
                            player.setUp(ram || best>230);
                            player.setDown(!ram && best<100);
                            if (tick%120==0 && (target.boss()!=null || enemies.size()>=4)) player.launchMissile();
                        }
                        sim.update();
                    }
                    if (player.isDead()) lost++;
                    else if (sim.getWaveNumber()<=wave) {
                        stalled++;
                        System.out.printf("TIMEOUT,%s,%s,%d,%d,%d,%s%n", mode, set, wave, player.getAmmo(),
                                enemies.size(), enemies.isEmpty() ? "-" : enemies.get(0).spec().role());
                    }
                    if (player.getAmmo()==0) dry++;
                    if (ship.loadout().needsRepair()) broken++;
                    frames+=tick;
                    var stats=ship.stats();
                    rounds+=stats.get(FIRED);
                    gun+=stats.get(GUN);
                    missile+=stats.get(MISSILE);
                    blast+=stats.get(BLAST);
                    fire+=stats.get(FIRE);
                    repaired+=stats.get(REPAIRED)-baseline;
                }
                if (lost+stalled>=200 || (!mode.hasLimitedAmmo() && dry>0)) throw new AssertionError(mode+" "+set);
                System.out.printf("LAB,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",mode,set,lost,stalled,dry,broken,frames,rounds,gun,missile,blast,fire,repaired);
            }
        }
    }
}
