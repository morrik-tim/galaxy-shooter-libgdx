package com.mrtgames.core.simulation;

import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.effects.Explosion;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.simulation.combat.CombatResolver;
import com.mrtgames.core.simulation.combat.EnemyFire;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.WaveEvent;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * Содержит один шаг игровой логики; GamePanel вызывает его с фиксированной частотой отдельно от рисования.
 * Сущности и экраны пока доступны через общее состояние GamePanel для совместимости.
 */
public final class GameSimulation {
    // Время начала волны хранится в наносекундах боя, длительность для HUD — в миллисекундах.
    private long waveStartTimer;
    private long waveStartTimerDiff;
    private int waveNumber;
    private WaveEvent event = WaveEvent.NONE;
    private static final int SECOND = CombatClock.TICKS_PER_SECOND;
    private int eventClock;
    public boolean stormWarning() { return event == WaveEvent.SOLAR && eventClock >= 2 * SECOND && eventClock < 3 * SECOND; }
    public boolean stormActive() { return event == WaveEvent.SOLAR && eventClock >= 3 * SECOND; }
    public WaveEvent event() { return event; }
    private RivalFleet fleet = RivalFleet.EMPTY;
    public RivalFleet fleet() { return fleet; }
    private long runSeed;
    private boolean careerEnabled, practiceRun;
    private int careerTicks;
    public void enableCareer() { careerEnabled=true; }
    private com.mrtgames.core.save.PilotCareer career() {
        return new com.mrtgames.core.save.PilotCareer(com.mrtgames.core.screens.settings.GameSettings.pilotId());
    }
    public void markPractice() {
        practiceRun=true;
        saveCareerClock();
    }
    private void saveCareerClock() {
        if (!careerEnabled) return;
        try {
            var c=career(); String id=c.soloId(runSeed);
            c.checkpoint(id,Math.max(1,waveNumber),careerTicks,practiceRun);
            if(practiceRun || com.mrtgames.core.coop.DeveloperAccess.enabled()) c.discardPending(id);
            else if(waveNumber>0) {
                var p=GamePanel.player.progress();
                c.pending(new com.mrtgames.core.save.PilotCareer.Result(id,com.mrtgames.core.coop.BuildInfo.CHANNEL,
                        GamePanel.getGameMode(),1,GamePanel.player.getScore(),p.kills(),p.bosses(),0,0,waveNumber,careerTicks));
            }
        }
        catch (java.io.IOException e) { System.err.println("Не удалось записать таймер карьеры: "+e); }
    }
    public long runSeed() { return runSeed; }
    public void abandonCareer(long seed) {
        if(!careerEnabled) return;
        try { var c=career(); c.abandon(c.soloId(seed)); }
        catch(java.io.IOException e) { System.err.println("Не удалось завершить прерванный забег: "+e); }
    }
    private final PickupSystem pickups = new PickupSystem();
    private final EnemyFire fire = new EnemyFire();
    public EnemyFire fire() { return fire; }

    private final CombatResolver combat = new CombatResolver();

    public Rival rival() { return fleet.leader(); }

    private boolean waveStart = true;
    private static final int WAVE_DELAY = 3000;
    private static final int CARRIED_PICKUPS = 12;
    // Таймер рывка сохраняется, пока игрок удерживает кнопку.
    private boolean boostHeld;
    // Удаления в ArrayList выполняются пакетно, чтобы не сдвигать хвост списка для каждой сущности.
    private static final Predicate<Bullet> OUT_OF_BOUNDS_BULLET = bullet -> {
        if (!bullet.update()) return false;
        if (!bullet.missile && bullet.contacts() == 0) (bullet.shooter==null?GamePanel.player:bullet.shooter).buffs().bulletResult(false);
        return true;
    };
    private static final Predicate<Explosion> FINISHED_EXPLOSION = Explosion::update;
    private static final Predicate<PickupEffect> FINISHED_PICKUP_EFFECT = PickupEffect::update;
    private static final Predicate<Text> FINISHED_TEXT = Text::update;

    /** Сбрасывает номер и таймеры волн, замедления врагов и ускоренного рывка. */
    public void reset() {
        careerTicks=0;
        practiceRun=false;
        event = WaveEvent.NONE;
        waveStartTimer = 0L;
        waveStartTimerDiff = 0L;
        waveNumber = 0;
        runSeed = ThreadLocalRandom.current().nextLong();
        fleet = RivalFleet.EMPTY;
        boostHeld = false;
        fire.reset();
        pickups.reset();
        waveStart = true;
    }

    /** Подготавливает новый забег так, чтобы первый шаг начался с указанной сохранённой волны. */
    public void resumeAtWave(int wave, RivalFleet savedFleet, long seed) {
        if (wave < 1) {
            reset();
            return;
        }
        reset();
        runSeed = seed;
        if (careerEnabled) try {
            var c=career(); careerTicks=c.checkpointTicks(c.soloId(seed),wave); practiceRun=c.practice(c.soloId(seed));
        } catch (java.io.IOException e) { System.err.println("Не удалось восстановить таймер карьеры: "+e); }
        fleet = savedFleet;
        waveNumber = wave - 1;
    }

    /** Запускает отсчёт перед волной и обновляет контрольную точку забега. */
    public void beginWave(int number) {
        // Оставляем свежие жетоны. Внутри волны бонусы по-прежнему не исчезают по таймеру.
        int excess = GamePanel.powerUps.size() - CARRIED_PICKUPS;
        if (excess > 0) GamePanel.powerUps.subList(0, excess).clear();
        if (team==null) beginPilotWave(GamePanel.player,number);
        else for (var pilot:team) if (pilot!=null && !pilot.isDead()) beginPilotWave(pilot,number);
        fire.beginWave();
        waveNumber = number;
        if (number>1) (number%10==0 || number%25==0 ? Sfx.BOSS : Sfx.WAVE).play();
        // Начало волны — граница автосохранения. Восстанавливаем независимые последовательности
        // для добычи и очков, чтобы подбор жетона не менял награду за следующего врага.
        long waveSeed = runSeed ^ (0x9E3779B97F4A7C15L * number);
        combat.seedRewards(waveSeed);
        pickups.seedScores(~waveSeed);
        event = WaveEvent.at(number,runSeed);
        eventClock = 0;
        waveStart = false;
        waveStartTimer = CombatClock.nanos();
        waveStartTimerDiff = 0L;
        GamePanel.saveProgress();
        if (team==null) saveCareerClock();
    }

    public int getWaveNumber() {
        return waveNumber;
    }

    /** Удержание кнопки через паузу не перезапускает восьмисекундный рывок. */
    public void setBoostHeld(boolean held) {
        if (boostHeld == held) return;
        boostHeld = held;
        GamePanel.player.setShifting(held);
    }

    public long getWaveStartTimer() {
        return waveStartTimer;
    }

    public long getWaveStartTimerDiff() {
        return waveStartTimerDiff;
    }

    public int getWaveDelay() {
        return WAVE_DELAY;
    }

    public boolean isSlowDownActive() {
        return pickups.slowActive();
    }

    public long getSlowDownTimerDiff() {
        return pickups.slowElapsed();
    }

    public int getSlowDownLength() {
        return PickupSystem.SLOW_DOWN_LENGTH;
    }

    /** Выполняет один шаг симуляции: волны, движение, столкновения, бонусы и таймеры эффектов. */
    public void update() { update(false); }

    private static void beginPilotWave(Player pilot,int number) {
        pilot.clearFault();
        pilot.rechargeForWave();
        pilot.progress().beginWave(number);
    }

    private final ArenaContacts contacts=new ArenaContacts();
    private Player[] team;
    private java.util.function.IntConsumer controls;

    public void revive(Player pilot,double position) {
        pilot.reviveForWave(waveNumber,position);
        contacts.placePilot(pilot);
    }

    public void updateTeam(Player[] pilots,java.util.function.IntConsumer input) {
        var lead=GamePanel.player;
        team=pilots;
        controls=input;
        try { update(true); }
        finally { GamePanel.player=lead; team=null; controls=null; }
    }

    private Player closest(double x,double y,Player fallback) {
        if (team==null) return fallback;
        double best=Double.POSITIVE_INFINITY;
        for (var pilot:team) if (pilot!=null && !pilot.isDead()) {
            double dx=pilot.getX()-x,dy=pilot.getY()-y;
            double distance=dx*dx+dy*dy;
            if (distance<best) { best=distance; fallback=pilot; }
        }
        return fallback;
    }

    public void update(boolean cooperative) {
        CombatClock.advance();
        updateWave();
        if (!cooperative && careerEnabled && careerTicks<Integer.MAX_VALUE) careerTicks++;
        contacts.prepare(team);
        if (event == WaveEvent.SOLAR && waveStartTimer == 0L) {
            eventClock = (eventClock + 1) % (4 * SECOND);
            if (stormActive()) GamePanel.player.suppress();
        }
        var lead=GamePanel.player;
        if (team!=null && stormActive()) for (var pilot:team)
            if (pilot!=null && pilot!=lead && !pilot.isDead()) pilot.suppress();
        if (team==null) {
            lead.update();
            pickups.checkSupply();
        } else {
            for (int i=0;i<team.length;i++) {
                var pilot=team[i];
                if (pilot==null || pilot.isDead()) continue;
                GamePanel.player=pilot;
                int before=GamePanel.bullets.size();
                controls.accept(i);
                pilot.update();
                for (int k=before;k<GamePanel.bullets.size();k++) GamePanel.bullets.get(k).shooter=pilot;
                pickups.checkSupply(i);
            }
            GamePanel.player=lead;
        }
        GamePanel.bullets.removeIf(OUT_OF_BOUNDS_BULLET);
        for (int index = 0, size = GamePanel.enemies.size(); index < size; index++) {
            var enemy=GamePanel.enemies.get(index);
            GamePanel.player=closest(enemy.getX(),enemy.getY(),lead);
            enemy.update(team);
            GamePanel.player=lead;
        }
        contacts.placeNew();
        pickups.move(team);
        fleet = combat.resolve(fleet, waveNumber, runSeed,team);
        if (team!=null) for (var pilot:team) if (pilot!=null && pilot!=lead && !pilot.isDead()) {
            GamePanel.player=pilot;
            fleet=CombatResolver.resolveImpact(fleet,waveNumber);
            GamePanel.player=lead;
        }
        contacts.placeNew();
        contacts.separate();
        var shooter=fire.shooter();
        if (shooter!=null) GamePanel.player=closest(shooter.getX(),shooter.getY(),lead);
        fire.update(waveNumber, pickups.slowActive());
        if (team!=null) for (var pilot:team) if (pilot!=null && !pilot.isDead()) {
            if (pilot!=GamePanel.player) fire.intercept(pilot,waveNumber);
        }
        GamePanel.player=lead;
        pickups.collect();
        if (team!=null) for (var pilot:team) if (pilot!=null && pilot!=lead && !pilot.isDead()) {
            GamePanel.player=pilot;
            pickups.collect();
            GamePanel.player=lead;
        }
        contacts.separateTokens();
        // После разрушения корпуса ремонт уже не может вернуть корабль в бой.
        if (!cooperative && GamePanel.player.isDead()) {
            GamePanel.clearSavedProgress();

            // Удержание огня в момент гибели не должно нажать кнопку на экране поражения.
            GamePanel.leftMouse = false;
            GamePanel.states = GamePanel.STATES.GAMEOVER;
            String resultId=null;
            if (careerEnabled && !practiceRun && !com.mrtgames.core.coop.DeveloperAccess.enabled()) try {
                var c=career(); resultId=c.soloId(runSeed);
                var progress=GamePanel.player.progress();
                c.record(new com.mrtgames.core.save.PilotCareer.Result(resultId,com.mrtgames.core.coop.BuildInfo.CHANNEL,
                        GamePanel.getGameMode(),1,GamePanel.player.getScore(),progress.kills(),progress.bosses(),1,0,
                        Math.max(1,getWaveNumber()),careerTicks));
            } catch (java.io.IOException e) { System.err.println("Не удалось записать карьеру: "+e); }
            GamePanel.scores.finish(GamePanel.getGameMode(), GamePanel.player.getScore(), getWaveNumber(),resultId,!practiceRun);
        }
        GamePanel.explosions.removeIf(FINISHED_EXPLOSION);
        GamePanel.pickupEffects.removeIf(FINISHED_PICKUP_EFFECT);
        GamePanel.texts.removeIf(FINISHED_TEXT);
        pickups.updateSlowDown();
        GamePanel.updateBestScore();
    }

    private void updateWave() {
        // Новая волна начинается после уничтожения всех врагов; перед следующим составом есть пауза.
        if (waveStartTimer == 0L && GamePanel.enemies.isEmpty()) {
            if (event != WaveEvent.NONE && !GamePanel.player.isDead()) {
                // Начало следующей волны сохраняет награду вместе с новым номером волны.
                GamePanel.player.addScore(event.score);
                GamePanel.player.gainAmmo(WaveEvent.AMMO_REWARD);
                if (team!=null) for (var pilot:team)
                    if (pilot!=null && pilot!=GamePanel.player && !pilot.isDead()) pilot.gainAmmo(WaveEvent.AMMO_REWARD);
            }
            beginWave(waveNumber + 1);
        } else if (waveStartTimer != 0L) {
            waveStartTimerDiff = (CombatClock.nanos() - waveStartTimer) / 1000000L;
            if (waveStartTimerDiff >= WAVE_DELAY) {
                waveStart = true;
                waveStartTimer = 0L;
                waveStartTimerDiff = 0L;
            }
        }
        if (waveStart && GamePanel.enemies.isEmpty()) {
            CreateNewEnemies.spawnFleet(GamePanel.enemies, waveNumber, fleet, runSeed);
            if (event == WaveEvent.DEBRIS) {
                // Две ремонтные детали по краям, броня и ракета ближе к центру.
                for (int i = 1; i <= 5; i++) {
                    int type = switch (i) {
                        case 1, 5 -> PowerUp.TYPE_SCRAP;
                        case 3 -> PowerUp.TYPE_MISSILE;
                        default -> PowerUp.TYPE_ARMOR;
                    };
                    double x = GamePanel.fieldWidth() * i / 6.0;
                    double y = GamePanel.HEIGHT * (i % 2 == 0 ? .6 : .35);
                    GamePanel.powerUps.add(PowerUp.drop(type, x, y));
                }
            }
        }
    }
}
