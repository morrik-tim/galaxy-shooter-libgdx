package com.mrtgames.core.coop;

import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.entities.enemy.HullBreakup;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.save.ProgressSave;
import com.mrtgames.core.screens.menu.PartsMenu;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.simulation.GameSimulation;

import java.io.*;
import static com.mrtgames.core.coop.GamePanel.*;

/** Ведущий симулирует общую арену. Каждый пилот управляет своим кораблём и его развитием. */
final class CoopBattle {
    static final Sfx[] CUES={Sfx.FIRE,Sfx.HIT,Sfx.BOUNCE,Sfx.MISSILE,Sfx.DAMAGE,Sfx.ARMOR,
            Sfx.DEAD,Sfx.DETONATE,Sfx.PICKUP,Sfx.POWERUP,Sfx.WAVE,Sfx.BOSS,Sfx.TELEGRAPH,
            Sfx.FOLLOWUP,Sfx.RAGE,Sfx.CRITICAL,Sfx.BOSS_STRIKE};
    private final GamePanel panel = new GamePanel();
    private final GameSimulation sim;
    private final Player[] ships = new Player[4];
    private final CoopRoom.Peer[] links = new CoopRoom.Peer[4];
    // Ретранслятор принимает размеры 28 + 6*n. Номер снимка сохраняет выравнивание.
    private int snapshotId;
    static final int HEADER=280+Integer.BYTES+CoopFeedback.BYTES+4*com.mrtgames.core.rendering.PilotHud.BYTES;
    static final int SNAPSHOT_OFFSET=HEADER-108-CoopFeedback.BYTES-Integer.BYTES;
    static final int VERSION=0x47D8;
    // В канале голосов 1..3 оставлены для выбора улучшения.
    static final int PAUSE_WAIT=4, PAUSE_READY=5;
    static final int PLAY=0, PAUSE=1, LEVEL=2, OVER=3;
    private final int[] votes = new int[4];
    private final boolean[] pendingJoin = new boolean[4];
    private boolean rosterInitialized;
    int phase, tick;
    private int score, runId, peakPlayers;
    private String resultId=java.util.UUID.randomUUID().toString();
    private final int[] participation=new int[4], deaths=new int[4], rescues=new int[4];
    private final boolean[] wasDead=new boolean[4];
    private boolean practiceRun;
    String resultId() { return resultId; }
    private boolean returnLobby;
    static final int REPAIR_TICKS=240;
    static final double REPAIR_RADIUS=95;
    private final int[] repairTicks=new int[4], repairOwner={-1,-1,-1,-1};
    private final boolean[] repairing=new boolean[4];
    private static final double[] START = {1, .7, 1.3, 1.6};


    void restart() {
        if (phase!=PAUSE) return;
        java.util.Arrays.fill(repairTicks,0);
        java.util.Arrays.fill(repairOwner,-1);
        java.util.Arrays.fill(repairing,false);
        runId=(runId+1)&65535;
        resultId=java.util.UUID.randomUUID().toString();
        java.util.Arrays.fill(participation,0);
        java.util.Arrays.fill(deaths,0);
        java.util.Arrays.fill(rescues,0);
        java.util.Arrays.fill(wasDead,false);
        practiceRun=false;
        if (link!=null) link.controls=CoopRoom.IDLE;
        player=ships[0]=new Player();
        restartRun();
        for (int i=0;i<4;i++) {
            if (i>0 && ships[i]!=null) spawn(i);
            if (links[i]!=null) links[i].restart(runId);
            votes[i]=category[i]=lastAim[i]=0;
            switchHeld[i]=missileHeld[i]=false;
            parts[i]=null;
            java.util.Arrays.fill(offers[i],0);
            java.util.Arrays.fill(changes[i],0);
        }
        score=tick=peakPlayers=0;
        round=(round+1)%601;
        phase=PLAY;
    }

    void requestReturnLobby() { returnLobby=true; }

    boolean pendingJoin(int slot) { return slot>0 && slot<4 && pendingJoin[slot]; }

    void acceptJoin(int slot) {
        if (phase!=PAUSE || slot<1 || slot>3 || !pendingJoin[slot] || links[slot]==null || links[slot].seen==0) return;
        pendingJoin[slot]=false;
        roomName(slot);
        spawn(slot);
        round=(round+1)%601;
        java.util.Arrays.fill(votes,0);
        link.controls=CoopRoom.IDLE;
        for (var peer:links) if (peer!=null) peer.reset();
    }

    void rejectJoin(int slot) {
        if (slot<1 || slot>3 || !pendingJoin[slot]) return;
        pendingJoin[slot]=false;
        link.requestKick(slot,false);
    }

    private void roomName(int slot) {
        if (links[slot]!=null && !links[slot].name.isBlank()) link.names[slot]=links[slot].name;
        else link.names[slot]="P"+(slot+1);
    }

    private void spawn(int slot) {
        ships[slot]=new Player();
        ships[slot].resetForNewRun(getGameMode());
        ships[slot].resizeField(START[slot]);
    }
    private CoopRoom link;

    boolean linked() { return link!=null; }

    void pause() {
        if (phase!=PLAY) return;
        phase=PAUSE;
        round=(round+1)%601;
        java.util.Arrays.fill(votes,0);
    }

    private void updatePause() {
        for (boolean pending:pendingJoin) if (pending) return;
        boolean everyoneReady=true;
        for (int i=0;i<ships.length;i++) {
            if (!active(i)) {
                votes[i]=0;
                if (links[i]!=null) links[i].reset();
                continue;
            }
            if (isBot(i)) votes[i]=1;
            else {
                var input=i==0 ? link.controls : links[i].current(false);
                votes[i]=input.x()==1280 && input.y()==round && input.keys()==PAUSE_READY ? 1 : 0;
            }
            everyoneReady &= votes[i]==1;
        }
        if (!everyoneReady) return;
        java.util.Arrays.fill(votes,0);
        phase=PLAY;
    }

    Player pilot(int slot) { return ships[slot]; }

    private boolean alive(int i) { return ships[i]!=null && !ships[i].isDead(); }
    private boolean connected(int i) {
        return i==0 || isBot(i) || links[i]!=null && links[i].seen!=0;
    }
    private boolean active(int i) { return alive(i) && connected(i); }
    // Слоты остаются прежними: сохранённый корабль не является участником физики.
    private final Player[] activeShips=new Player[4];

    private final boolean[] switchHeld=new boolean[4];
    private final boolean[] missileHeld=new boolean[4];
    private final int[] lastAim=new int[4];

    private CoopRoom.Input command(int i) {
        var cmd=i==0 ? link.controls : isBot(i) ? botCommand(i) : links[i].current(phase==PLAY);
        repairing[i]=phase==PLAY && cmd.x()==1276;
        if (repairing[i]) return new CoopRoom.Input(cmd.keys()&~16,lastAim[i],cmd.y());
        if (link.trace!=null) link.trace.log(System.nanoTime(),"apply",i,tick,CoopTrace.key(cmd),0);
        // Голос содержит номер раунда вместо координаты. В бою старый голос игнорируем.
        if (phase==LEVEL) return cmd;
        boolean toggle=cmd.x()==1277;
        if (phase==PLAY && toggle && !switchHeld[i] && ships[i].canSwitchFire()) ships[i].progress().toggleFire();
        switchHeld[i]=toggle;
        boolean missile=cmd.x()==1278;
        if (phase==PLAY && missile && !missileHeld[i]) {
            ships[i].launchMissile();
        }
        missileHeld[i]=missile;
        if (missile || toggle) return new CoopRoom.Input(cmd.keys(),lastAim[i],cmd.y());
        if (cmd.x()<=1273) {
            lastAim[i]=Math.round(Math.min(1271,cmd.x())*fieldWidth()/1271f);
            return new CoopRoom.Input(cmd.keys(),lastAim[i],cmd.y());
        }
        return CoopRoom.IDLE;
    }

    private boolean isBot(int i) { return i>0 && (link.botMask & (1<<i))!=0; }

    private CoopRoom.Input botCommand(int i) {
        var target=enemies.stream().filter(e -> !e.isDead()).min(java.util.Comparator.comparingDouble(e ->
                Math.hypot(e.getX()-ships[i].getX(),e.getY()-ships[i].getY()))).orElse(null);
        if (target == null) return CoopRoom.IDLE;
        double dx=target.getX()-ships[i].getX();
        double dy=target.getY()-ships[i].getY();
        int x=Math.max(0,Math.min(1271,(int)Math.round(target.getX()*1271/fieldWidth())));
        // Бот двигается к цели, но меняет направление короткими сериями,
        // чтобы не застревать в постоянном левом/правом цикле.
        int movement;
        if (Math.abs(dy)>55) movement=dy<0?1:4;
        else if (Math.abs(dx)>55) movement=dx<0?2:8;
        else movement=((tick/75+i)%2==0?1:4);
        // Стреляет очередями: при потере цели или между очередями не создаёт огонь.
        int keys=(tick%120)<72 ? 16 : 0;
        keys|=movement;
        return new CoopRoom.Input(keys,x,Math.max(0,Math.min(600,(int)Math.round(target.getY()))));
    }

    private final PartsMenu[] parts=new PartsMenu[4];
    private final int[][] offers=new int[4][3];
    private final int[][] changes=new int[4][9];
    private final int[] category=new int[4];
    private int round;

    private void prepareChoices() {
        boolean any=false;
        for (int i=0;i<4;i++) {
            votes[i]=category[i]=0;
            parts[i]=null;
            if (!active(i)) continue;
            var progress=ships[i].progress();
            long seed=sim.runSeed()^i;
            if (progress.ready()) {
                category[i]=2;
                var list=progress.evolution().choices(seed);
                for (int k=0;k<3;k++) offers[i][k]=list.get(k).ordinal();
            } else if (progress.awaitingPart()) {
                category[i]=1;
                parts[i]=new PartsMenu(seed,progress);
                for (int k=0;k<3;k++) {
                    var item=parts[i].option(k);
                    var next=parts[i].design(k);
                    var pilot=ships[i];
                    offers[i][k]=item.ordinal()+256*next.at(item.slot).rank();
                    changes[i][3*k]=pilot.damagePercent(next)-pilot.damagePercent();
                    changes[i][3*k+1]=(int)Math.round(10*(pilot.payloadKg(next)-pilot.payloadKg()));
                    changes[i][3*k+2]=(int)Math.round(1000*(pilot.thrustFactor(next)-pilot.thrustFactor()));
                }
            }
            any|=category[i]!=0;
        }
        if (any) {
            round=(round+1)%601;
            phase=LEVEL;
        } else phase=PLAY;
    }

    private void choose() {
        boolean complete=true;
        for (int i=0;i<4;i++) if (active(i) && category[i]!=0) {
            var cmd=command(i);
            if (isBot(i)) votes[i]=1;
            else if (cmd.x()==1280 && cmd.y()==round && cmd.keys()>=1 && cmd.keys()<=3)
                votes[i]=cmd.keys();
            if (votes[i]==0) complete=false;
        }
        if (!complete) return;
        for (int i=0;i<4;i++) if (active(i) && category[i]!=0) {
            var pilot=ships[i];
            long seed=sim.runSeed()^i;
            int k=votes[i]-1;
            if (category[i]==2) pilot.evolve(pilot.progress().evolution().choices(seed).get(k),seed);
            else pilot.progress().choosePart(parts[i].design(k));
        }
        prepareChoices();
    }
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final DataOutputStream out = new DataOutputStream(bytes);

    CoopBattle(GameMode mode) throws IOException { this(mode,1273); }

    CoopBattle(GameMode mode,int width) throws IOException {
        var profile = ProgressSave.coop();
        if (!profile.ready()) throw new IOException(profile.statusMessage());
        sim = panel.initializeRun(profile);
        resizeField(width);
        while (getSelectedMode()!=java.util.Objects.requireNonNull(mode)) toggleSelectedMode();
        restartRun();
        ships[0] = player;
    }

    void close() { panel.dispose(); }

    /** Lab-only commands are applied to the authoritative host simulation. */
    void debugWave(int direction) {
        practiceRun=true;
        int target = Math.max(1, sim.getWaveNumber()) + direction;
        if (target < 1) return;
        bullets.clear();
        explosions.clear();
        pickupEffects.clear();
        texts.clear();
        powerUps.clear();
        enemies.clear();
        sim.beginWave(target);
    }

    void debugUpgrade(com.mrtgames.core.entities.player.progression.ShipProgress.SystemType system) {
        practiceRun=true;
        if (ships[0] != null) ships[0].progress().debugUpgrade(system);
    }

    void debugExperience() {
        practiceRun=true;
        if (ships[0] != null) {
            var ship = ships[0].progress();
            ship.earn(ship.xpToEvolution(), sim.runSeed());
        }
    }

    private static void control(Player pilot, CoopRoom.Input input) {
        mouseX = input.x();
        mouseY = input.y();
        pilot.setWorldRelative((input.keys()&32)!=0);
        pilot.setShifting((input.keys()&64)!=0);
        pilot.setUp((input.keys() & 1) != 0);
        pilot.setLeft((input.keys() & 2) != 0);
        pilot.setDown((input.keys() & 4) != 0);
        pilot.setRight((input.keys() & 8) != 0);
        pilot.setFiring((input.keys() & 16) != 0);
    }

    void step(CoopRoom room) {
        link=room;
        practiceRun |= room.botMask!=0;
        if (phase==OVER) return;
        for (int i=1;i<4;i++) {
            // Свободный слот, занятый тестовым ботом, можно заменить игроком
            // при входе по коду в уже идущий забег.
            if (isBot(i) && room.peers.get(i)!=null) room.botMask &= ~(1<<i);
            if (isBot(i)) {
                if (ships[i]==null) spawn(i);
                room.names[i]="BOT"+(i+1);
                links[i]=null;
                continue;
            }
            var peer=room.peers.get(i);
            if (peer!=null && peer.seen==0) {
                peer.reset();
                continue;
            }
            if (peer==links[i]) {
                if (peer!=null && !peer.name.isBlank()) room.names[i]=peer.name;
                continue;
            }
            links[i]=peer;
            room.names[i]=peer==null || peer.name.isBlank()?"P"+(i+1):peer.name;
            lastAim[i]=0;
            switchHeld[i]=missileHeld[i]=false;
            parts[i]=null;
            java.util.Arrays.fill(offers[i],0);
            java.util.Arrays.fill(changes[i],0);
            votes[i]=category[i]=0;
            ships[i]=null;
            participation[i]=deaths[i]=rescues[i]=0;
            wasDead[i]=false;
            // Начальный состав комнаты принят при запуске. Все последующие
            // подключения требуют решения хоста независимо от фазы боя.
            pendingJoin[i]=peer!=null && rosterInitialized;
            repairTicks[i]=0; repairOwner[i]=-1; repairing[i]=false;
            if (peer!=null && !pendingJoin[i]) spawn(i);
        }
        rosterInitialized=true;
        if (phase==PLAY) for (boolean pending:pendingJoin) if (pending) { pause(); break; }
        int lead=0;
        while (lead<4 && !active(lead)) lead++;
        if (lead==4) {
            // Ждём резервного живого пилота; поражение только после потери всей команды.
            if (!alive(0) && !alive(1) && !alive(2) && !alive(3)) phase=OVER;
            return;
        }
        if (phase==PAUSE) {
            updatePause();
            return;
        }
        if (phase==LEVEL) { choose(); return; }
        tick++;
        // Уход игрока не должен переводить набранные командой очки в меньшую категорию.
        int participants=0;
        for (var ship:ships) if (ship!=null) participants++;
        peakPlayers=Math.max(peakPlayers,participants);
        player=ships[lead];
        states=STATES.PLAY;
        int previous=teamScore();
        java.util.Arrays.fill(repairing,false);
        for (int i=0;i<4;i++) activeShips[i]=connected(i)?ships[i]:null;
        for (int i=0;i<4;i++) if (active(i)) participation[i]++;
        sim.updateTeam(activeShips,i->{
            var cmd=command(i);
            control(ships[i],cmd);
        });
        score+=teamScore()-previous;
        int wave=sim.getWaveNumber();
        repairAllies();
        for (var shot:bullets) {
            if (shot.shooter==null) shot.shooter=player;
            if (!room.friendly || shot.isConsumed()) continue;
            for (var target:activeShips) {
                if (target==null || target==shot.shooter || target.isDead() || !target.isVulnerable()) continue;
                if (Math.hypot(target.getX()-shot.getX(),target.getY()-shot.getY())<=target.getR()+shot.getR()) {
                    target.takeDamage();
                    shot.consume();
                    break;
                }
            }
        }
        if (room.friendly) bullets.removeIf(com.mrtgames.core.entities.Bullet::isConsumed);
        for (int i=0;i<4;i++) if (ships[i]!=null) {
            boolean dead=ships[i].isDead();
            if (dead && !wasDead[i]) deaths[i]++;
            wasDead[i]=dead;
        }
        if (!alive(0) && !alive(1) && !alive(2) && !alive(3)) {
            phase=OVER;
            clearSavedProgress();
            if (peakPlayers>=2 && !practiceRun && GameSettings.publishing()) {
                var result=new com.mrtgames.core.save.ArcadeScores.Entry(
                        room.names[0],Math.max(0,score),Math.max(1,wave));
                GameSettings.rankings().enqueue(room.mode,peakPlayers,result,resultId);
            }
        } else {
            for (int i=0;i<4;i++) if (active(i) && (ships[i].progress().ready() || ships[i].progress().awaitingPart())) {
                prepareChoices();
                break;
            }
        }
    }

    private int teamScore() {
        int total=0;
        for (var pilot:ships) if (pilot!=null) total+=pilot.getScore();
        return total;
    }

    private void repairAllies() {
        boolean[] used=new boolean[4];
        for (int target=0;target<4;target++) {
            int owner=-1;
            if (ships[target]!=null && connected(target) && !alive(target)) {
                for (int rescuer=0;rescuer<4;rescuer++) {
                    if (!used[rescuer] && active(rescuer) && repairing[rescuer]
                            && Math.hypot(ships[rescuer].getX()-ships[target].getX(),
                            ships[rescuer].getY()-ships[target].getY())<=REPAIR_RADIUS) {
                        owner=rescuer;
                        break;
                    }
                }
            }
            if (owner<0 || owner!=repairOwner[target]) repairTicks[target]=0;
            repairOwner[target]=owner;
            if (owner>=0) {
                used[owner]=true;
                if (++repairTicks[target]>=REPAIR_TICKS) {
                    rescues[owner]++;
                    ships[target].rescue();
                    repairing[target]=false;
                    repairTicks[target]=0;
                    repairOwner[target]=-1;
                }
            }
        }
    }

    // Размер записи кратен шести для совместимости с транспортом ретранслятора.
    private void entity(int kind,double x,double y,double radius,int a,int b,int c) throws IOException {
        if (bytes.size()+12>65536) return;
        out.writeByte(kind);
        out.writeShort((int)Math.round(16*x));
        out.writeShort((int)Math.round(16*y));
        out.writeByte(Math.max(1,Math.min(255,(int)radius)));
        out.writeShort(a);
        out.writeShort(b);
        out.writeShort(c);
    }

    // Переменный хвост выравниваем так же, как записи объектов.
    private void label(int kind,double x,double y,int age,int duration,int rgb,String value) throws IOException {
        byte[] text=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int size=(text.length+12)/12*12;
        if (size==0 || size>255*12 || bytes.size()+12+size>65536) return;
        entity(kind,x,y,size/12,age,(duration&65535),rgb&65535);
        out.writeByte(rgb>>>16);
        out.write(text);
        for (int i=text.length+1;i<size;i++) out.writeByte(0);
    }

    byte[] snapshot() throws IOException {
        bytes.reset();
        out.writeInt(fieldWidth());
        out.writeInt(sim.getWaveNumber());
        out.writeInt(score);
        for (var ship:ships) out.writeInt(ship==null?-1:ship.progress().hp());
        link.writeNames(out);
        out.writeInt(tick);
        // Старший бит фазы — одноразовый сигнал хоста вернуть всех в лобби.
        // Низкие семь бит сохраняют прежние значения PLAY/PAUSE/LEVEL/OVER.
        out.writeByte(phase | (returnLobby?128:0));
        out.writeBoolean(link.friendly);
        for (int i=0;i<4;i++) {
            boolean disconnected=links[i]!=null && links[i].seen==0;
            out.writeByte(votes[i] | (pendingJoin[i]?32:0) |
                    (links[i]!=null && links[i].waiting()?128:0) | (disconnected?64:0));
        }
        out.writeShort(VERSION+getGameMode().ordinal());
        for (int i=0;i<4;i++) com.mrtgames.core.rendering.PilotHud.write(out,ships[i],0);
        out.writeInt(sim.getWaveStartTimer()==0?-1:(int)sim.getWaveStartTimerDiff());
        out.writeInt(sim.getWaveDelay());
        out.writeInt(sim.event().ordinal());
        for (int i=0;i<4;i++) out.writeByte(alive(i)?Math.round(255*ships[i].engineDemand()):0);
        for (var cue:CUES) out.writeByte(cue.sequence());
        out.writeByte((sim.stormActive()?1:0)|(sim.isSlowDownActive()?2:0)|(sim.stormWarning()?4:0));
        out.writeShort(runId);
        out.writeInt(++snapshotId);
        CoopFeedback.write(out,ships,tick);
        out.writeInt(round);
        for (int i=0;i<4;i++) {
            out.writeShort(category[i]);
            for (int item:offers[i]) out.writeShort(item);
            for (int stat:changes[i]) out.writeShort(stat);
        }
        if (bytes.size()!=HEADER) throw new IOException("Invalid HUD size");
        for (int i=0;i<4;i++) if (ships[i]!=null) {
            var ship=ships[i];
            entity(i,ship.renderX(),ship.renderY(),ship.getR(),(int)Math.round(64*Math.IEEEremainder(ship.heading(),360)),ship.progress().maxHp(),ship.getArmor()+256*Math.min(255,ship.missiles));
            com.mrtgames.core.entities.player.FlightPrediction.write(out,ship);
            com.mrtgames.core.entities.player.PilotArt.write(out,ship);
        }
        for (var enemy:enemies) {
            if (bytes.size()+84>65536) break;
            var spec=enemy.spec();
            entity(4,enemy.getX(),enemy.getY(),enemy.getR(),spec.role().ordinal(),
                    spec.rank()+16*spec.boss().ordinal(),0);
            enemy.writeView(out);
        }
        for (int i=1;i<4;i++) if (links[i]!=null && links[i].seen==0)
            entity(16,0,0,0,i,links[i].reserveSeconds,0);
        for (int i=0;i<4;i++) if (ships[i]!=null) {
            if(practiceRun) { label(17,0,0,i,1,0,resultId+"|practice"); continue; }
            var progress=ships[i].progress();
            var result=new com.mrtgames.core.save.PilotCareer.Result(resultId,BuildInfo.CHANNEL,getGameMode(),
                    Math.max(1,peakPlayers),ships[i].getScore(),progress.kills(),progress.bosses(),deaths[i],
                    rescues[i],Math.max(1,sim.getWaveNumber()),participation[i]);
            label(17,0,0,i,0,0,resultId+"|"+result.encode());
        }
        for (var b:bullets) {
            int owner=0;
            for(int i=1;i<4;i++) if(b.shooter!=null && b.shooter==ships[i]) owner=i;
            int visual=(com.mrtgames.core.rendering.sprites.ProjectileRenderer.skin(b)<<12)|(b.visualTier<<8)|(owner<<10);
            entity(6,b.getX(),b.getY(),Math.hypot(b.velocityX(),b.velocityY())*8,
                    (int)Math.toDegrees(Math.atan2(b.velocityY(),b.velocityX())),
                    ((System.identityHashCode(b)>>>16)&255)|visual,System.identityHashCode(b));
        }
        for (var item:powerUps) entity(7,item.getX(),item.getY(),16,item.getType(),0,0);
        for (int i=0;i<sim.fire().size();i++) {
            var shot=sim.fire().shot(i);
            entity(8,shot.x(),shot.y(),16*Math.hypot(shot.dx(),shot.dy()),(int)Math.toDegrees(Math.atan2(shot.dy(),shot.dx())),System.identityHashCode(shot)>>>16,System.identityHashCode(shot));
        }
        var fire=sim.fire();
        if (fire.shooter()!=null) for (int i=0;i<fire.rays();i++)
            entity(10,fire.shooter().getX(),fire.shooter().getY(),1,(int)Math.toDegrees(fire.direction(i)),(int)(100*fire.progress()),fire.shooter().boss()!=null && fire.shooter().boss().comboStep()==2?1:0);
        for (var fx:explosions) {
            if (fx instanceof HullBreakup wreck) {
                if (bytes.size()+12+HullBreakup.VIEW_BYTES>65536) break;
                entity(9,fx.centerX(),fx.centerY(),fx.radius(),fx.age(),fx.sourceId()>>>16,fx.sourceId());
                wreck.writeView(out);
            } else entity(9,fx.centerX(),fx.centerY(),fx.radius(),-1-fx.age(),0,fx.limit());
        }
        for (var fx:pickupEffects) entity(11,fx.centerX(),fx.centerY(),1,
                (int)Math.round(1000*fx.progress()),fx.rgb()>>>16,fx.rgb());
        for (var text:texts) label(12,text.centerX(),text.centerY(),(int)text.age(),(int)text.duration(),text.rgb(),text.message());
        if (sim.rival()!=null) label(13,0,0,0,0,0,sim.fleet().encode());
        if (sim.isSlowDownActive()) entity(14,0,0,1,(int)sim.getSlowDownTimerDiff(),sim.getSlowDownLength(),0);
        for (int i=0;i<4;i++) if (ships[i]!=null && !alive(i))
            entity(15,ships[i].getX(),ships[i].getY(),(int)REPAIR_RADIUS,i,repairTicks[i],repairOwner[i]);
        return bytes.toByteArray();
    }
}
