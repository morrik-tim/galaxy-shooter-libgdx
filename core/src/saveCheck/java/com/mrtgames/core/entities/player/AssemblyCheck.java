package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.*;

import com.mrtgames.core.entities.enemy.EnemySprites;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.spawning.ShipSpec;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/** Контрольный лист собирается тем же кодом, который подготавливает спрайты для GPU. */
public final class AssemblyCheck {
    private static void growth() {
        for(GameMode mode:GameMode.values()) {
            var ship=new ShipProgress(); ship.reset(mode);
            double previous=ship.bodySize();
            for(int mark=1;mark<=12;mark++) {
                ship.earn(ship.xpToEvolution(),42+mark);
                check(ship.bodySize()>=previous && ship.bodySize()<=Evolution.MAX_SIZE,"Предел роста корпуса");
                check(Math.abs(ship.bodyHitbox()/ship.bodySize()-ship.evolution().hitbox()/ship.evolution().size())<1e-9,
                        "Сохранение бонуса коллизии PHANTOM");
                var restored=new ShipProgress(); restored.restore(mode,ship.snapshot());
                check(restored.bodySize()==ship.bodySize() && restored.bodyHitbox()==ship.bodyHitbox(),"Размер после сохранения");
                previous=ship.bodySize();
                ship.evolve(ship.evolution().choices(42+mark).get(mark%3),42+mark);
            }
            check(ship.bodySize()==Evolution.MAX_SIZE,"Рост остановлен на максимуме");
        }
    }
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void moduleCombat() {
        var tank = new ShipSpec(ShipSpec.Role.TANK, 1, ShipSpec.Rarity.COMMON, Set.of(), ShipSpec.Boss.NONE, 0, 7);
        var pilot = new Player();
        var ship = pilot.progress();
        var wings = Loadout.STOCK.with(Slot.LEFT_WING,Part.INFERNO_LEFT_WING)
                .with(Slot.RIGHT_WING,Part.INFERNO_RIGHT_WING);
        for (int angle : new int[]{0, 90, 180, 270}) {
            pilot.resetForNewRun(GameMode.NORMAL);
            ship.equip(wings);
            pilot.flight.headingDegrees = angle;
            double direction = Math.toRadians(angle - 150);
            double x = pilot.flight.x + 20 * Math.cos(direction);
            double y = pilot.flight.y + 20 * Math.sin(direction);
            pilot.gainArmor(1);
            while (pilot.getArmor()>0) pilot.takeImpact(tank, 1, x, y);
            check(ship.loadout().equals(wings) && pilot.recentModuleHit()==null, "Броня защищает крыло");
            pilot.takeImpact(tank, 1, x, y);
            check(pilot.recentModuleHit()==Slot.LEFT_WING && pilot.fault()==null
                    && ship.loadout().at(Slot.LEFT_WING).worn(), "Локальный удар при повороте " + angle);
            pilot.takeImpact(tank, 1, x, y);
            check(pilot.wingState(Slot.LEFT_WING)==Player.WingState.OFFLINE && pilot.fault()==null,
                    "Отказ крыла без второго штрафа");
            pilot.gainLife();
            check(ship.loadout().equals(wings) && pilot.recentModuleHit()==null, "Ремонт после удара");
        }
        pilot.resetForNewRun(GameMode.HARDCORE);
        ship.equip(wings);
        check(!pilot.canSwitchFire(), "Одна пушка без переключателя");
        check(pilot.wingState(Slot.LEFT_WING)==Player.WingState.PASSIVE && pilot.volleySize()==1
                && pilot.thrustFactor()>1, "Пассивная тяга на MK I");
        ship.earn(ship.xpToEvolution(),42);
        ship.evolve(ship.evolution().choices(42).get(0),42);
        int full = pilot.volleySize();
        check(pilot.canSwitchFire(), "Доступен залп с крыльями");
        ship.toggleFire();
        check(pilot.canSwitchFire() && pilot.volleySize() == 1, "Возврат из одиночного режима");
        ship.toggleFire();
        pilot.restoreFromCheckpoint(ship.snapshot(),0,0,0,3,GameMode.HARDCORE,1,0);
        check(!pilot.canSwitchFire() && pilot.volleySize() == 1, "Последний патрон");
        pilot.gainAmmo(10);
        check(pilot.wingState(Slot.RIGHT_WING)==Player.WingState.READY, "Орудия MK II");
        check(ship.roundFor(Slot.LEFT_WING)==Part.STOCK, "Базовые пули MK II");
        pilot.setShifting(true);
        for (int i=0;i<384;i++) pilot.update();
        check(pilot.wingState(Slot.LEFT_WING)==Player.WingState.RESERVE && pilot.volleySize()==full-2,
                "В резерве работают центральные пушки");
        pilot.setShifting(false);
        for (int i=0;i<72;i++) pilot.update();
        check(pilot.wingState(Slot.LEFT_WING)==Player.WingState.READY, "Возврат крыльев при 35%");
        ship.toggleFire();
        check(pilot.wingState(Slot.LEFT_WING)==Player.WingState.SINGLE && pilot.volleySize()==1, "Одиночный огонь");
        ship.toggleFire();
        pilot.restoreFromCheckpoint(ship.snapshot(),0,0,0,3,GameMode.HARDCORE,full-1,0);
        check(pilot.wingState(Slot.RIGHT_WING)==Player.WingState.AMMO
                && pilot.wingState(Slot.LEFT_WING)==Player.WingState.READY, "Последний патрон достаётся левому крылу");
        ship.damageModule(Slot.LEFT_WING);
        var left = new com.mrtgames.core.entities.Bullet(0,0,0,ship,false,Slot.LEFT_WING);
        var right = new com.mrtgames.core.entities.Bullet(0,0,0,ship,false,Slot.RIGHT_WING);
        check(left.wornWing && !right.wornWing, "Снижение урона только повреждённой пушки");
        ship.damageModule(Slot.LEFT_WING);
        check(pilot.wingState(Slot.RIGHT_WING)==Player.WingState.READY && pilot.volleySize()==full-1,
                "Правое крыло принимает свободный патрон");
        pilot.gainLife();
        ship.earn(ship.xpToEvolution(),42);
        ship.evolve(ship.evolution().choices(42).get(0),42);
        check(ship.roundFor(Slot.LEFT_WING)==Part.INCENDIARY, "Специализация крыла на MK III");
        pilot.gainAmmo(10);
        pilot.takeDamage(com.mrtgames.core.entities.player.progression.ShipFault.GUN_JAM);
        check(pilot.wingState(Slot.RIGHT_WING)==Player.WingState.JAMMED && pilot.volleySize()==full-1, "Клин");
        pilot.gainLife();
        pilot.takeDamage(com.mrtgames.core.entities.player.progression.ShipFault.EMP);
        check(pilot.wingState(Slot.LEFT_WING)==Player.WingState.EMP && pilot.volleySize()==full-2, "ЭМИ");
    }

    private static void combatBuffs() {
        var pilot = new Player();
        var effects = pilot.buffs();
        int base = pilot.damagePercent();
        for (int i=0; i<4; i++) effects.bulletResult(true);
        effects.bulletResult(false);
        effects.bulletResult(true);
        check(pilot.damagePercent()==base, "Промах прерывает серию");
        for (int i=0; i<4; i++) effects.bulletResult(true);
        check(effects.focusSeconds()==3 && pilot.damagePercent()==Math.round(base*1.1), "Фокус");
        int cooling = pilot.coolingRate();
        for (int i=0; i<119; i++) effects.tick(true);
        check(pilot.coolingRate()==cooling, "Раннее охлаждение");
        effects.tick(true);
        check(pilot.coolingRate()==cooling+3, "Охлаждение на скорости");
        double initial = pilot.volleysPerSecond();
        pilot.gainArmor(1);
        pilot.takeDamage();
        check(pilot.volleysPerSecond()>initial && effects.emergencySeconds()==0, "Ответ на потерю брони");
        effects.hullHit(26,100);
        check(effects.emergencySeconds()==0, "Запас корпуса выше порога");
        effects.hullHit(25,100);
        check(pilot.damagePercent()==Math.round(base*1.3), "Совместное усиление урона");
        for (int i=0; i<300; i++) effects.tick(false);
        effects.hullHit(10,100);
        check(pilot.damagePercent()==base && pilot.coolingRate()==cooling && pilot.volleysPerSecond()==initial,
                "Таймеры истекли, аварийное усиление не повторяется");
        pilot.rechargeForWave();
        effects.hullHit(20,100);
        check(effects.emergencySeconds()==5, "Новая волна");
        pilot.rechargeForWave();
        check(pilot.damagePercent()==base, "Сброс временного усиления");
    }

    private static int hash(BufferedImage image) {
        return Arrays.hashCode(image.getRGB(0,0,128,128,null,0,128));
    }

    /** Все восемь отсеков в боевом масштабе модели и после открытия бортовых установок. */
    private static void moduleDamage() throws Exception {
        var pilot = new Player();
        var ship = pilot.progress();
        var gear = Loadout.STOCK;
        for (Part part : Part.values()) if (part != Part.STOCK && !gear.installed(part.slot))
            gear = gear.with(part.slot,part);
        var sheet = new BufferedImage(8*128,6*128,BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        g.setColor(new Color(0x051428));
        g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
        for (int row=0; row<2; row++) {
            if (row==1) for (int i=0;i<2;i++) {
                ship.earn(ship.xpToEvolution(),42);
                ship.evolve(ship.evolution().choices(42).get(0),42);
            }
            for (Slot slot : Slot.values()) {
                ship.equip(gear);
                var clean = PlayerArt.sprite(pilot,false,0);
                ship.damageModule(slot);
                var worn = PlayerArt.sprite(pilot,false,0);
                ship.damageModule(slot);
                var broken = PlayerArt.sprite(pilot,false,0);
                check(hash(worn)!=hash(clean) && hash(broken)!=hash(worn) && hash(broken)!=hash(clean),
                        "Стадии износа " + slot);
                check(PlayerDesign.preview(pilot,ship.loadout()).loadout().at(slot).broken(),"Схема "+slot);
                check(broken == PlayerArt.sprite(pilot,false,0),"Кэш " + slot);
                for (int y=0;y<128;y++) for (int x=0;x<128;x++) {
                    int alpha = clean.getRGB(x,y) >>> 24;
                    // SrcAtop округляет полупрозрачную кромку. Прозрачный фон должен оставаться пустым.
                    int a = worn.getRGB(x,y) >>> 24, b = broken.getRGB(x,y) >>> 24;
                    if ((alpha==0)!=(a==0) || (alpha==0)!=(b==0) || Math.abs(alpha-a)>2 || Math.abs(alpha-b)>2)
                        throw new AssertionError("Силуэт " + slot + " " + x + "," + y + " " + alpha + "/" + a + "/" + b);
                }
                ship.repair();
                check(hash(clean)==hash(PlayerArt.sprite(pilot,false,0)),"След после ремонта "+slot);
                int x = slot.ordinal()*128, y = row*384;
                g.drawImage(clean,x,y,null);
                g.drawImage(worn,x,y+128,null);
                g.drawImage(broken,x,y+256,null);
            }
        }
        g.dispose();
        ImageIO.write(sheet,"png",new File("module-damage.png"));
    }

    private static void movement() {
        var pilot = new Player();
        var flight = pilot.flight;
        var oldX = GamePanel.mouseX;
        var oldY = GamePanel.mouseY;
        try {
            double x = flight.x, y = flight.y;
            GamePanel.mouseX = (int)x;
            GamePanel.mouseY = (int)y+80;
            pilot.setUp(true);
            flight.advance(pilot);
            check(Math.abs(flight.headingDegrees)==180 && flight.y>y, "Мгновенный разворот");
            pilot.setWorldRelative(true);
            // Проверяем все четыре направления прицела, в том числе стрельбу назад на ходу.
            int[][] axes = {{0,-1},{0,1},{-1,0},{1,0}};
            for (var aim : axes) {
                GamePanel.mouseX = (int)x + aim[0]*80;
                GamePanel.mouseY = (int)(y+Player.SPRITE_CENTER_OFFSET_Y) + aim[1]*80;
                for (var move : axes) {
                    flight.reset();
                    flight.up=move[1]<0;
                    flight.down=move[1]>0;
                    flight.left=move[0]<0;
                    flight.right=move[0]>0;
                    flight.advance(pilot);
                    check(Math.signum(flight.x-x)==move[0] && Math.signum(flight.y-y)==move[1],
                            "Тяга по осям игрового поля");
                    double angle = Math.toRadians(flight.headingDegrees);
                    check(aim[0]*Math.sin(angle)-aim[1]*Math.cos(angle)>.999, "Нос следует за мышью");
                    if (aim[1]==1 && flight.up) check(flight.forwardJet<0, "Тормозные сопла при движении спиной");
                }
            }
            flight.reset();
            flight.up=true;
            GamePanel.mouseX=(int)x;
            GamePanel.mouseY=(int)y+80;
            for (int i=0;i<30;i++) flight.advance(pilot);
            check(flight.y<y && flight.x==x,"Движение вверх при прицеле внизу");
            pilot.setWorldRelative(false);
            flight.reset();
            flight.up=true;
            flight.advance(pilot);
            check(flight.y>y, "Возврат к управлению относительно носа");
            GamePanel.mouseX=(int)x;
            GamePanel.mouseY=(int)(y+Player.SPRITE_CENTER_OFFSET_Y);
            double angle = flight.headingDegrees;
            flight.advance(pilot);
            check(Math.abs(flight.headingDegrees-angle)<1e-8, "Центр прицела");
        } finally {
            GamePanel.mouseX=oldX;
            GamePanel.mouseY=oldY;
        }
    }

    private static void engineering() {
        var thermal = new ShipEngineering();
        var ship = new ShipProgress();
        var power = new Reactor();
        var emp = com.mrtgames.core.entities.player.progression.ShipFault.EMP;
        thermal.volley(0, ship, power, null);
        check(thermal.percent()==0, "Холостой спуск");
        for (int i=0;i<60;i++) thermal.volley(1,ship,power,null);
        check(thermal.percent()==55 && thermal.venting() && power.percent()==80, "Аварийная продувка");
        for (int i=0;i<30;i++) thermal.volley(1,ship,power,null);
        check(thermal.hot() && power.percent()==80, "Повторная продувка запрещена");
        for (int i=0;i<100;i++) thermal.tick(ship,power,null);
        check(!thermal.hot() && thermal.percent()==35, "Остывание до 35%");
        thermal.repair();
        check(thermal.percent()==0 && thermal.cooldownSeconds()>0, "Ремонт не сбрасывает таймер продувки");
        var gear = Loadout.STOCK.with(Slot.STERN,Part.INFERNO_STERN).with(Slot.COCKPIT,Part.PLASMA_COCKPIT)
                .with(Slot.HULL,Part.BASTION_HULL);
        check(ShipEngineering.cooling(gear)==9 && ShipEngineering.cooling(gear.damage(Slot.STERN))==8
                && ShipEngineering.cooling(gear.damage(Slot.STERN).damage(Slot.STERN))==5,"Повреждение охлаждения");
        check(ShipEngineering.stabilizedDuration(gear,300)==270 && ShipEngineering.stabilizedDuration(gear.upgrade(Slot.COCKPIT),300)==240,
                "Защита кабины от ЭМИ");
        ship.equip(gear);
        ship.breach(1);
        thermal.reset();
        for (int i=0;i<360;i++) thermal.tick(ship,power,emp);
        check(ship.breachThroughWave()>0 && !thermal.sealing(),"ЭМИ блокирует герметизацию");
        for (int i=0;i<360;i++) thermal.tick(ship,power,null);
        check(ship.breachThroughWave()==0 && power.percent()==60,"Герметизация за счёт реактора");
        power.emp();
        for (int i=0;i<70;i++) thermal.volley(1,ship,power,null);
        check(thermal.hot() && power.percent()==35, "Недостаточно энергии для продувки");
        thermal.reset();
        var pilot = new Player();
        pilot.resetForNewRun(GameMode.NORMAL);
        pilot.progress().equip(gear.upgrade(Slot.COCKPIT));
        while (pilot.getArmor()>0) pilot.takeDamage();
        pilot.takeDamage(emp);
        check(pilot.faultTicks()==240 && pilot.faultDuration()==240, "Защита кабины в бою");
        pilot.gainLife();
        pilot.takeDamage(com.mrtgames.core.entities.player.progression.ShipFault.MANEUVER);
        check(pilot.faultDuration()==com.mrtgames.core.entities.player.progression.ShipFault.MANEUVER.duration*8/10,
                "Стабилизатор маневровых двигателей");
        check(!thermal.hot() && thermal.cooldownSeconds()==0 && thermal.percent()==0, "Сброс тепла");
    }

    private static void reactor() {
        var reactor = new Reactor();
        var gear = Loadout.STOCK;
        for (int i=1;i<480;i++) check(reactor.tick(gear,true,false), "Форсаж закончился раньше срока");
        check(!reactor.tick(gear,true,false) && reactor.percent()==0 && reactor.reserve(), "Разряд");
        for (int i=0;i<47;i++) reactor.tick(gear,false,false);
        check(!reactor.canBoost(),"Ранний запуск");
        reactor.tick(gear,false,false);
        check(reactor.canBoost() && reactor.percent()==10,"Минимальный заряд форсажа");
        for (int i=0;i<119;i++) reactor.tick(gear,false,false);
        check(reactor.reserve(),"Ранний выход из резерва");
        reactor.tick(gear,false,false);
        check(!reactor.reserve() && reactor.percent()==35,"Выход из резерва");
        reactor.fill();
        for (int i=0;i<40;i++) reactor.fire(2);
        check(reactor.percent()==20 && reactor.reserve(),"Отключение крыльев");
        var core = gear.with(Slot.HULL, Part.PLASMA_HULL);
        var worn = core.damage(Slot.HULL);
        var broken = worn.damage(Slot.HULL);
        check(reactor.recoverySeconds(core.upgrade(Slot.HULL)) < reactor.recoverySeconds(core)
                && reactor.recoverySeconds(core) < reactor.recoverySeconds(worn)
                && reactor.recoverySeconds(worn) < reactor.recoverySeconds(gear)
                && reactor.recoverySeconds(broken)==16, "Выработка и резервная шина");
        reactor.fill();
        reactor.emp();
        for (int i=0;i<300;i++) reactor.tick(gear,false,true);
        check(reactor.percent()==75, "Остановка генерации при ЭМИ");
        for (int i=0;i<240;i++) reactor.tick(broken,false,false);
        check(reactor.percent()==100, "Аварийное питание");
    }

    private static void sets() {
        var cannon = Loadout.STOCK.with(Slot.NOSE, Part.CANNON);
        var wornGun = cannon.damage(Slot.NOSE);
        var gunner = new Player();
        gunner.resetForNewRun(GameMode.NORMAL);
        gunner.progress().equip(cannon);
        double rate = gunner.volleysPerSecond();
        gunner.progress().damageModule(Slot.NOSE);
        double wornRate = gunner.volleysPerSecond();
        gunner.progress().damageModule(Slot.NOSE);
        check(rate > wornRate && wornRate > gunner.volleysPerSecond() && gunner.volleysPerSecond() > 0,
                "Повреждение носа и резервное орудие");
        gunner.gainLife();
        check(gunner.volleysPerSecond() == rate, "Восстановление скорострельности");
        check(Math.abs(wornGun.damageFactor() - 1.075) < 1e-8, "Ослабление бонуса пушки");
        var lighter = Loadout.STOCK.with(Slot.NOSE, Part.INCENDIARY);
        check(lighter.damageFactor()==lighter.damage(Slot.NOSE).damageFactor(), "Штраф не уменьшается");
        check(Loadout.decode("NOSE:CANNON:1:OFF").at(Slot.NOSE).broken(), "Отключение из старой версии");
        var report = new ShipProgress();
        report.equip(wornGun);
        report.equip(wornGun.upgrade(Slot.NOSE));
        var stats = report.stats().snapshot();
        check(stats.equals(com.mrtgames.core.entities.player.progression.RunStats.Snapshot.decode(
                stats.encode(),stats.encodeHistory())), "Прочность в истории замен");
        var sets = new SetName[]{SetName.INFERNO, SetName.BASTION, SetName.ARSENAL, SetName.DEADEYE};
        for (int[] sizes : new int[][]{{5,3},{4,4},{2,2,2,2},{8}}) {
            for (int start=0; start<4; start++) {
                Loadout ship = Loadout.STOCK;
                int index=0;
                for (int group=0; group<sizes.length; group++) {
                    var set=sets[(group+start)%4];
                    for (int i=0; i<sizes[group]; i++) {
                        Slot slot=Slot.values()[index++];
                        var part=java.util.Arrays.stream(Part.values()).filter(v -> v.slot==slot && v.set==set).findFirst().orElseThrow();
                        ship=ship.with(slot,part);
                        check(ship.tier(set)==Math.min(i,4), "Порог " + set);
                    }
                }
                check(ship.equals(Loadout.decode(ship.encode())), "Смешанные комплекты");
                check(ship.with(Slot.NOSE, Part.STOCK).count(sets[start])==sizes[0]-1,"Снятие детали");
            }
        }
    }

    private static void trophies() {
        var ship = new ShipProgress();
        for (int i=0; i<9; i++) {
            ship.onKill(true);
            var menu = new com.mrtgames.core.screens.menu.PartsMenu(5,ship);
            menu.select(2);
            var reward = menu.choice();
            check(!ship.loadout().equals(reward), "Трофей меняет сборку");
            check(Loadout.decode(reward.encode()).equals(reward), "Сохранение трофея");
            ship.choosePart(reward);
        }
        for (Part part : Part.values()) if (part.trophy()) {
            var module = ship.loadout().at(part.slot);
            check(module.part()==part && module.rank()==Loadout.MAX_RANK, "Все трофеи улучшены");
        }
        ship.onKill(true);
        var menu = new com.mrtgames.core.screens.menu.PartsMenu(5,ship);
        menu.select(2);
        check(!menu.choice().equals(ship.loadout()), "Доступная замена после всех трофеев");
    }

    public static void main(String[] args) throws Exception {
        growth();
        trophies();
        sets();
        HullAbilityCheck.run();
        moduleCombat();
        combatBuffs();
        moduleDamage();
        reactor();
        engineering();
        movement();
        for (SetName set : SetName.values()) {
            if (set==SetName.NONE) continue;
            Loadout gear=Loadout.STOCK;
            for (Part part : Part.values()) {
                if (part.set!=set || gear.installed(part.slot)) continue;
                gear=gear.with(part.slot,part);
                int n=gear.count(set);
                check(gear.tier(set)==Math.min(4,n-1),"Ступень " + set);
                if (n==1) {
                    var pilot=new ShipProgress();
                    pilot.equip(gear);
                    for (int seed=0;seed<50;seed++) {
                        var menu=new com.mrtgames.core.screens.menu.PartsMenu(seed,pilot);
                        menu.select(1);
                        check(menu.choice().count(set)==2,"Продолжение сборки " + set);
                    }
                }
                if (n==5) {
                    var worn=gear.damage(part.slot);
                    check(worn.needsRepair() && worn.tier(set)==4 && worn.massKg()==gear.massKg()
                            && Loadout.decode(worn.encode()).equals(worn) && worn.repaired().equals(gear),"Износ "+set);
                    var broken=worn.damage(part.slot);
                    check(broken.damage(part.slot)==broken && Loadout.decode(broken.encode()).equals(broken),"Отключение "+set);
                    check(broken.tier(set)==3 && Loadout.decode(broken.encode()).repaired().equals(gear),"Ремонт "+set);
                    break;
                }
            }
            check(gear.tier(set)==4,"Полный комплект "+set);
        }
        var leech = new ShipProgress();
        leech.equip(Loadout.STOCK.with(Slot.HULL,Part.REAPER_HULL).with(Slot.STERN,Part.REAPER_STERN));
        leech.damage();
        int beforeHeal=leech.hp();
        for(int i=0;i<3;i++) leech.onKill(false);
        check(leech.hp()==beforeHeal,"Ранний ремонт");
        leech.onKill(false);
        check(leech.hp()==beforeHeal+1,"Ремонт за серию");
        var swift=Loadout.STOCK.with(Slot.COCKPIT,Part.VELOCITY_COCKPIT).with(Slot.HULL,Part.VELOCITY_HULL);
        check(Math.abs(swift.thrustFactor()-1.03)<1e-8,"Бонус тяги");
        for (var part : Part.values()) {
            if (part==Part.STOCK) continue;
            var base=Loadout.STOCK.with(part.slot,part);
            var max=base.upgrade(part.slot).upgrade(part.slot);
            check(max.count(part.set)==1 && max.massKg()==base.massKg(),"Вес и комплект");
            double delta=part.improvesThrust() ? max.thrustFactor()-base.thrustFactor() : max.damageFactor()-base.damageFactor();
            check(Math.abs(delta-.06)<1e-8,"Прирост III ранга");
            check(max.damage(part.slot).repaired().equals(max),"Ранг после ремонта");
            try {
                max.upgrade(part.slot);
                throw new AssertionError("Превышение максимума");
            } catch (IllegalArgumentException expected) { }
        }
        var masteryHistory = new java.util.ArrayList<com.mrtgames.core.entities.player.progression.Evolution.Hull>();
        for (int i=1;i<=5;i++) {
            var hull = com.mrtgames.core.entities.player.progression.Evolution.Hull.DESTROYER;
            masteryHistory.add(hull);
            var evo = new com.mrtgames.core.entities.player.progression.Evolution(masteryHistory);
            check(evo.link(hull.affinity(),1)==Math.min(i,2),"Повторная специализация");
            check(evo.link(hull.affinity(),0)==(i>=3 ? 1 : 0),"Встроенный перк");
            check(evo.setPower(Loadout.STOCK)==1,"Штатная сборка");
            check((evo.setPower(Loadout.STOCK.with(Slot.NOSE,Part.AP).with(Slot.HULL,Part.DEADEYE_HULL))>1)==(i>=4),"Мастерство комплекта");
        }
        var player = new Player();
        var ship = player.progress();
        var initial = PlayerArt.sprite(player,false,0);
        check(initial == PlayerArt.sprite(player,false,0),"Повторная сборка");
        check(hash(initial)!=hash(PlayerArt.sprite(player,true,0)),"Индикация попадания");
        check(hash(initial)!=hash(PlayerArt.sprite(player,false,4)),"Повреждения");
        double load = player.payloadKg(), thrust = player.thrustFactor();
        int damage = player.damagePercent();
        check(Slot.values().length == 8, "Восемь частей");
        for (var slot : Slot.values()) check(ship.loadout().at(slot).part() == Part.STOCK, "Базовая часть");
        var nose = ship.loadout().with(Slot.NOSE, Part.CANNON);
        var both = nose.with(Slot.STERN, Part.TURBINE);
        check(player.damagePercent(nose) > damage && player.damagePercent() == damage, "Предпросмотр без установки");
        ship.equip(nose);
        int armed = hash(PlayerArt.sprite(player,false,0));
        check(player.payloadKg() == load + 20 && player.thrustFactor() < thrust && armed != hash(initial), "Тяжёлое орудие");
        ship.equip(both);
        check(player.payloadKg() == load + 30 && player.thrustFactor() > thrust &&
                armed != hash(PlayerArt.sprite(player,false,0)), "Ускоритель");
        for (int i = 0; i < 100; i++) {
            ship.equip(nose);
            ship.equip(both);
        }
        ship.equip(both.with(Slot.NOSE, Part.STOCK).with(Slot.STERN, Part.STOCK));
        check(player.payloadKg() == load && player.thrustFactor() == thrust && player.damagePercent() == damage
                && initial == PlayerArt.sprite(player,false,0), "Обратимость замены");
        for (String invalid : List.of("NOSE:TURBINE:1", "NOSE:CANNON:0", "NOSE:CANNON:4", "NOSE:CANNON:1,NOSE:CANNON:1")) {
            try { Loadout.decode(invalid); throw new AssertionError(invalid); }
            catch (IllegalArgumentException expected) { }
        }
        for (var system : ShipProgress.SYSTEMS) {
            var levels = new Integer[]{1,1,1,1,1,1};
            levels[system.ordinal()]++;
            ship.restore(GameMode.NORMAL,new ShipProgress.Snapshot(List.of(levels),0,100,false));
            check(hash(initial)!=hash(PlayerArt.sprite(player,false,0)),system.name());
        }
        player.resetForNewRun(GameMode.NORMAL);
        check(initial == PlayerArt.sprite(player,false,0),"Повторное использование корпуса");
        player.takeDamage();
        check(hash(initial)!=hash(PlayerArt.sprite(player,false,0)),"Расход брони");
        player.resetForNewRun(GameMode.NORMAL);
        ship.earn(7000,42);
        check(ship.ready(),"Порог эволюции");
        var before = ship.snapshot();
        var choice = ship.evolution().choices(42).get(0);
        var preview = PlayerDesign.preview(player,GameMode.NORMAL,choice,42);
        check(before.equals(ship.snapshot()),"Предпросмотр изменил забег");
        player.evolve(choice,42);
        check(preview.equals(PlayerDesign.preview(player,ship.loadout())),"Модель после выбора");

        var sheet = new BufferedImage(768,640,BufferedImage.TYPE_INT_RGB);
        var g=sheet.createGraphics();
        g.setColor(new Color(0x051224));
        g.fillRect(0,0,768,640);
        g.drawImage(initial,0,0,null);
        var max=List.of(10,5,5,5,10,5);
        for (int i=0;i<11;i++) {
            var history=i==0 ? List.<Evolution.Hull>of() : List.of(Evolution.Hull.values()[i-1]);
            player.restoreFromCheckpoint(new ShipProgress.Snapshot(max,0,100,false,history),
                    0,0,0,3,GameMode.NORMAL,-1,4);
            var model=PlayerArt.sprite(player,false,0);
            g.drawImage(model,(i+1)%6*128,(i+1)/6*128,null);
        }
        for (int i=0;i<15;i++) {
            var role=ShipSpec.Role.values()[i%12];
            var boss=i<12 ? ShipSpec.Boss.NONE : ShipSpec.Boss.values()[i-11];
            var spec=new ShipSpec(role,i%3+1,ShipSpec.Rarity.COMMON,Set.of(),boss,0,i);
            EnemySprites.drawPreview(g,spec,i%6*128+64,320+i/6*128,112);
        }
        for (int i=0;i<3;i++) g.drawImage(PlayerArt.sprite(player,i==2,2+i),384+128*i,512,null);
        g.dispose();
        ImageIO.write(sheet,"png",new File("ships.png"));
        System.out.println("Ship assembly checks passed");
    }
}
