package com.mrtgames.core.simulation.combat;

import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.enemy.BossEncounter;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.entities.player.Player;
import com.mrtgames.core.entities.player.progression.RunStats;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.MissileSpec;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.spawning.ShipSpec;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.util.ArrayList;
import java.util.Random;
import java.util.Set;

import static com.mrtgames.core.coop.GamePanel.*;
import static com.mrtgames.core.entities.enemy.BossEncounter.Part.MISS;

/** Эталон — полный перебор в порядке списка, включая края поля и границы бортовых модулей. */
public final class CollisionCheck {
    static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static void compare(EnemyGrid grid, double x, double y) {
        int link = grid.first(x,y);
        int prev = -1;
        for (int i=0; i<enemies.size(); i++) {
            boolean candidate = link >= 0 && grid.target(link)==i;
            if (candidate) {
                check(i > prev, "Порядок целей");
                prev = i;
                link = grid.next(link);
            }
            var enemy = enemies.get(i);
            var part = enemy.contact(x,y,Bullet.radius());
            if (!enemy.isDead() && enemy.boss() != null) {
                double r = enemy.getR();
                var exact = enemy.boss().contact((x-enemy.getX())/r, (y-enemy.getY())/r, Bullet.radius()/r);
                check(part == exact, "Предварительный отсев изменил попадание в модуль");
            }
            if (part != MISS) check(candidate, "Пропущено попадание при " + x + ", " + y);
        }
        check(link == -1, "Лишняя или повторная цель");
    }

    private static void grid() {
        var grid = new EnemyGrid();
        var rng = new Random(87);
        for (int width : new int[]{400,1273,2240,401}) {
            enemies.clear();
            for (int i=0;i<180;i++) {
                var spec = new ShipSpec(ShipSpec.Role.values()[i%12],1+i%3,ShipSpec.Rarity.COMMON,
                        Set.of(),i<4 ? ShipSpec.Boss.values()[i] : ShipSpec.Boss.NONE,0,rng.nextLong());
                var e = new Enemy(spec,100);
                for (int tick=0,n=i<4?85:rng.nextInt(110);tick<n;tick++) e.update();
                e.resizeField(width/(double)fieldWidth());
                if (i%23==0) e.hit(10000000);
                enemies.add(e);
            }
            grid.build(enemies,width);
            for (int x=0;x<=width+48;x+=48) for (int y=0;y<=HEIGHT+48;y+=48) {
                compare(grid,x,y);
                compare(grid,Math.nextDown((double)x),Math.nextDown((double)y));
            }
            for (var e:enemies) {
                double d=e.getR()+Bullet.radius();
                compare(grid,e.getX(),e.getY());
                compare(grid,e.getX()+d,e.getY());
                compare(grid,e.getX()-d,e.getY());
                if (e.boss() != null) {
                    for (int sign : new int[]{-1, 1}) {
                        double edge = e.getX() + sign*d;
                        compare(grid,Math.nextDown(edge),e.getY());
                        compare(grid,Math.nextUp(edge),e.getY());
                    }
                }
                compare(grid,e.getX()+.7*e.getR(),e.getY());
                compare(grid,e.getX()-.7*e.getR(),e.getY());
            }
            for (int j=0;j<1000;j++) compare(grid,rng.nextDouble()*width,rng.nextDouble()*HEIGHT);
        }
        enemies.clear();
        grid.build(enemies,400);
        check(grid.first(0,0)==-1,"Индекс после очистки");
    }

    private static void penetration() {
        var ship = new ShipProgress();
        for (int level=0;level<=Perk.LIMIT;level++) {
            if (level>0) ship.upgrade(Perk.PIERCE);
            var shot = new Bullet(0,0,0,ship);
            var targets = new ArrayList<Enemy>();
            for (int i=0;i<=level;i++) {
                for (var previous : targets) check(!shot.registerHit(previous),"Повторное попадание");
                var target = new Enemy(ShipSpec.drone(i),1);
                targets.add(target);
                check(shot.registerHit(target) && shot.isConsumed()==(i==level),"Лимит пробития");
            }
        }
        ship.upgrade(Perk.BOUNCE);
        var missile = new Bullet(0,0,0,ship,true);
        check(!missile.piercing() && !missile.canBounce(),"Свойства ракеты");
        var shot = new Bullet(225,1,1,ship);
        check(shot.update() && !shot.reflected() && shot.canBounce(),"Угол не отражает пулю");
    }

    private static Enemy at(double x, double y) {
        return new Enemy(ShipSpec.drone(1),1) {
            @Override public double getX() { return x; }
            @Override public double getY() { return y; }
            @Override public BossEncounter.Part contact(double px,double py,double radius) {
                return Math.hypot(px-x,py-y) <= 10 ? BossEncounter.Part.CORE : MISS;
            }
        };
    }

    private static void ricochet() {
        bankRange();
        var ship = new ShipProgress();
        ship.upgrade(Perk.BOUNCE);
        var first = at(110,100);
        enemies.add(first);
        var alone = new Bullet(0,100,100,ship);
        check(alone.registerHit(first) && alone.bounceFrom(first) && alone.velocityX()==-7,"Отражение от корпуса");
        check(!alone.registerHit(first) && !alone.bounceFrom(first),"Повторный контакт");
        var victim = at(100,135);
        enemies.add(victim);
        var combat = new CombatResolver();
        var live = new Bullet(0,100,100,ship);
        bullets.add(live);
        int hp = victim.remainingHealth();
        combat.resolve(RivalFleet.EMPTY,1,42);
        check(live.reflected() && live.velocityY()==7 && victim.remainingHealth()==hp,"Смена курса после урона");
        for (int step=1;step<=4;step++) {
            check(!live.update(),"Пуля остаётся в поле");
            combat.resolve(RivalFleet.EMPTY,1,42);
            if (step<4) check(victim.remainingHealth()==hp,"Нет мгновенного урона");
        }
        check(bullets.isEmpty() && victim.remainingHealth()==hp-100,"Рикошет наносит один удар по второй цели");
        enemies.clear();
        first=at(110,100);
        enemies.add(first);
        var dead = at(100,103);
        dead.hit(100000);
        enemies.add(dead);
        var next = at(100,135);
        var last = at(170,135);
        enemies.add(last);
        enemies.add(next);
        ship.upgrade(Perk.BOUNCE);
        var shot = new Bullet(0,100,100,ship);
        check(shot.registerHit(first) && shot.bounceFrom(first) && shot.velocityY()==7,"К ближайшей живой цели");
        for (int i=0;i<5;i++) check(!shot.update(),"Полёт до второй цели");
        check(shot.registerHit(next) && shot.bounceFrom(next) && shot.velocityX()==7,"Исключение первой цели");
        check(!shot.registerHit(first) && !shot.registerHit(next) && !shot.canBounce(),"История попаданий");
        check(shot.registerHit(last) && shot.isConsumed() && shot.contacts()==3,"Два отскока и три попадания");
        enemies.clear();
    }

    private static void bankRange() {
        var ship = new ShipProgress();
        var gear = Loadout.STOCK.with(Loadout.Slot.HULL, Loadout.Part.RICOCHET_HULL)
                .with(Loadout.Slot.COCKPIT, Loadout.Part.RICOCHET_COCKPIT);
        ship.equip(gear);
        var source = at(110, 100);
        enemies.clear();
        enemies.add(source);
        enemies.add(at(100, 140));
        var edge = new Bullet(0, 100, 100, ship);
        check(edge.registerHit(source) && edge.bounceFrom(source) && edge.velocityY() == 7,
                "Цель на границе радиуса комплекта");
        enemies.set(1, at(100, 141));
        var outside = new Bullet(0, 100, 100, ship);
        check(outside.registerHit(source) && outside.bounceFrom(source) && outside.velocityX() == -7,
                "Дальняя цель не отменяет физическое отражение");
        ship.upgrade(Perk.BOUNCE);
        var mixed = new Bullet(0, 100, 100, ship);
        ship.damageModule(Loadout.Slot.HULL);
        ship.damageModule(Loadout.Slot.HULL);
        check(mixed.registerHit(source) && mixed.bounceFrom(source) && Math.abs(mixed.velocityY() - 7) < 1e-10,
                "Сначала работает обычный перк");
        enemies.add(at(170, 100));
        check(mixed.registerHit(enemies.get(1)) && mixed.bounceFrom(enemies.get(1)) && Math.abs(mixed.velocityY() + 7) < 1e-10,
                "Второй отскок ограничен радиусом комплекта на момент выстрела");
        var broken = new Bullet(0, 100, 100, ship);
        check(broken.registerHit(source) && broken.bounceFrom(source) && !broken.canBounce(),
                "Отключение комплекта после повреждения");
        check(!new Bullet(0, 100, 100, ship, true).canBounce(), "Ракеты не отскакивают");
        enemies.clear();
    }

    private static void guidance() {
        enemies.clear();
        var dead = at(100,99);
        dead.hit(100000);
        enemies.add(dead);
        enemies.add(at(100,70));
        enemies.add(at(100,120));
        enemies.add(at(100,80));
        var missile = new Bullet(0,100,100,player.progress(),true);
        missile.update();
        check(Math.abs(missile.velocityY()-5*Math.sin(.18))<1e-12,"Живая ближайшая цель и приоритет при равенстве");
        enemies.clear();
        double vx=missile.velocityX(), vy=missile.velocityY();
        missile.update();
        check(vx==missile.velocityX() && vy==missile.velocityY(),"Полёт без цели");
    }

    private static void order(int targets, int shots) {
        // Серии попаданий предыдущего сценария не должны усиливать следующий залп.
        player.resetForNewRun(GameMode.NORMAL);
        enemies.clear();
        bullets.clear();
        pickupEffects.clear();
        powerUps.clear();
        var hits = new ArrayList<Integer>();
        for (int i=0;i<targets;i++) {
            int index=i;
            enemies.add(new Enemy(ShipSpec.drone(52),1) {
                @Override public void hitByShot(int damage, BossEncounter.Part part) {
                    hits.add(index);
                    check(hits.size() > 1 && damage == 100, "Урон пули после ракеты");
                }
                @Override public void hitByMissile(int damage, BossEncounter.Part part) {
                    check(hits.isEmpty() && damage == 400, "Первое попадание ракеты");
                    hits.add(index);
                }
            });
        }
        int x=(int)enemies.get(0).getX();
        var combat=new CombatResolver();
        var ship=player.progress();
        ship.upgrade(Perk.PIERCE);
        bullets.add(new Bullet(0,x,-2,ship,true));
        bullets.add(new Bullet(0,x,-2,ship));
        for (int i=2;i<shots;i++) bullets.add(new Bullet(0,200,300,ship));
        combat.resolve(RivalFleet.EMPTY,1,42);
        check(hits.equals(java.util.List.of(0,0,1)) && bullets.size()==shots-2,"Порядок попаданий при перекрытии");
        bullets.clear();
        var token = new PowerUp(1,80,200);
        powerUps.add(token);
        for (int i=0;i<shots;i++) bullets.add(new Bullet(0,80,200,player.progress()));
        combat.resolve(RivalFleet.EMPTY,1,42);
        check(token.isDestroyed() && bullets.size()==shots-3 && pickupEffects.size()==1,"Три пули уничтожают бонус");
    }

    static Enemy missileTarget(int x, ShipSpec.Boss boss, boolean shield) {
        return new Enemy(new ShipSpec(ShipSpec.Role.TANK,3,shield ? ShipSpec.Rarity.ENHANCED : ShipSpec.Rarity.COMMON,
                shield ? Set.of(ShipSpec.Mod.SHIELD) : Set.of(),boss,0,9),100) {
            @Override public double getX() { return x; }
            @Override public double getY() { return 100; }
            @Override public BossEncounter.Part contact(double px,double py,double radius) {
                return Math.hypot(px-x,py-100) <= 10 ? BossEncounter.Part.CORE : MISS;
            }
        };
    }

    private static void fireAttribution() {
        var first = player;
        var second = new Player();
        var target = missileTarget(100, ShipSpec.Boss.NONE, false);
        var fire = RunStats.Key.FIRE;
        long before = first.progress().stats().get(fire);
        target.ignite(9);
        try {
            player = second;
            target.ignite(2);
            for (int i=0;i<60;i++) target.update();
            check(first.progress().stats().get(fire)==before+9 && second.progress().stats().get(fire)==0,
                    "Слабый поджог не перехватывает урон первого пилота");
            target.ignite(12);
            player = first;
            for (int i=0;i<60;i++) target.update();
            check(first.progress().stats().get(fire)==before+9 && second.progress().stats().get(fire)==12,
                    "Урон усиленного пожара получает второй пилот");
        } finally {
            player = first;
        }
    }

    private static void ammunition() {
        fireAttribution();
        var nose = Loadout.Slot.NOSE;
        var arsenal = new ShipProgress();
        for (var round : new Loadout.Part[]{Loadout.Part.STOCK, Loadout.Part.AP, Loadout.Part.INCENDIARY,
                Loadout.Part.ENERGY, Loadout.Part.CRYO, Loadout.Part.EXPLOSIVE, Loadout.Part.IMPULSE, Loadout.Part.CORROSIVE}) {
            arsenal.equip(round == Loadout.Part.STOCK ? Loadout.STOCK : Loadout.STOCK.with(nose, round));
            check(new Bullet(0,100,100,arsenal,false,nose).round == round, "Тип снаряда носового орудия " + round);
        }
        var burning = missileTarget(100, ShipSpec.Boss.NONE, false);
        burning.hitByShot(100, BossEncounter.Part.CORE, Loadout.Part.INCENDIARY);
        int initial = burning.remainingHealth();
        for (int tick=1;tick<=300;tick++) {
            burning.update();
            check(burning.remainingHealth()==initial-25*Math.min(4,tick/60) && burning.burning()==(tick<240),
                    "Четыре тика пожара без лишнего урона");
        }
        for (var kind : new ShipSpec.Boss[]{ShipSpec.Boss.NONE, ShipSpec.Boss.MINI}) {
            var cold = missileTarget(100,kind,false);
            var shielded = missileTarget(100,kind,true);
            cold.hitByShot(100,BossEncounter.Part.CORE,Loadout.Part.CRYO);
            shielded.hitByShot(100,BossEncounter.Part.CORE,Loadout.Part.ENERGY);
            int duration = kind == ShipSpec.Boss.NONE ? 180 : 90;
            for (int tick=1;tick<=duration;tick++) {
                cold.update();
                shielded.update();
                check(cold.chilled()==(tick<duration) && shielded.overloaded()==(tick<duration),
                        "Длительность холода и перегрузки " + kind);
            }
        }
        var core = BossEncounter.Part.CORE;
        for (var round : new Loadout.Part[]{Loadout.Part.IMPULSE, Loadout.Part.CORROSIVE}) {
            var gear = Loadout.STOCK.with(Loadout.Slot.NOSE, round);
            check(Loadout.decode(gear.encode()).ammo(Loadout.Slot.NOSE) == round, "Сохранение типа пуль");
            var shield = missileTarget(100, ShipSpec.Boss.NONE, true);
            shield.hitByShot(100, core, round);
            check(!shield.pulsed() && !shield.corroding(), "Щит блокирует спецэффекты");
        }
        var tank = new Enemy(new ShipSpec(ShipSpec.Role.TANK,3,ShipSpec.Rarity.ENHANCED,
                Set.of(ShipSpec.Mod.ARMOR),ShipSpec.Boss.NONE,0,9),100);
        int hp = tank.remainingHealth();
        tank.hitByShot(100,core,Loadout.Part.CORROSIVE);
        check(tank.corroding() && tank.remainingHealth()==hp, "Кислота на броне");
        for (int i=0;i<60;i++) tank.update();
        tank.hitByShot(100,core,Loadout.Part.STOCK);
        check(tank.remainingHealth()==hp-100, "Коррозия снимает оставшуюся пластину");
        tank.hitByShot(100,core,Loadout.Part.AP);
        check(tank.remainingHealth()==hp-225, "Бронебойное попадание по разъеденному корпусу");
        for (int i=0;i<120;i++) tank.update();
        check(!tank.corroding(), "Окончание коррозии");

        for (boolean pierce : new boolean[]{true,false}) {
            var ship = new ShipProgress();
            ship.upgrade(pierce ? Perk.PIERCE : Perk.BOUNCE);
            var first = missileTarget(100,ShipSpec.Boss.NONE,false);
            var second = missileTarget(110,ShipSpec.Boss.NONE,false);
            second.hitByShot(10,core,Loadout.Part.CORROSIVE);
            hp = second.remainingHealth();
            enemies.add(first);
            enemies.add(second);
            var bullet = new Bullet(0,105,100,ship);
            bullets.add(bullet);
            var resolver = new CombatResolver();
            resolver.resolve(RivalFleet.EMPTY,1,1);
            if (!pierce) resolver.resolve(RivalFleet.EMPTY,1,1);
            check(hp-second.remainingHealth()==(pierce ? 125 : 100), "Пробитие и отскок по разъеденному корпусу");
            enemies.clear();
            bullets.clear();
        }

        var shield = missileTarget(100, ShipSpec.Boss.NONE, true);
        hp = shield.remainingHealth();
        shield.hitByShot(100,core,Loadout.Part.ENERGY);
        check(shield.overloaded() && shield.remainingHealth()==hp, "Перегрузка щита");
        shield.hitByShot(100,core,Loadout.Part.ENERGY);
        check(shield.remainingHealth()==hp-125, "Энергия против перегруженного щита");

        for (boolean hot : new boolean[]{true,false}) {
            var target = missileTarget(100,ShipSpec.Boss.NONE,false);
            var first = hot ? Loadout.Part.INCENDIARY : Loadout.Part.CRYO;
            var second = hot ? Loadout.Part.CRYO : Loadout.Part.INCENDIARY;
            hp = target.remainingHealth();
            target.hitByShot(100,core,first);
            target.hitByShot(100,core,second);
            target.hitByShot(100,core,first);
            check(target.burning() && target.chilled() && target.remainingHealth()==hp-320,
                    "Термошок в обоих направлениях, один раз за секунду");
        }
        for (var boss : new ShipSpec.Boss[]{ShipSpec.Boss.NONE, ShipSpec.Boss.MINI}) {
            var target = missileTarget(100,boss,false);
            target.hitByShot(100,core,Loadout.Part.IMPULSE);
            int duration = boss == ShipSpec.Boss.NONE ? 60 : 30;
            for (int i=1;i<duration;i++) target.update();
            check(target.pulsed(), "Длительность импульса");
            target.update();
            check(!target.pulsed(), "Окончание импульса");
        }
    }

    private static void missiles() {
        player = new Player() { @Override public boolean isVulnerable() { return false; } };
        var ship = player.progress();
        var slot = Loadout.Slot.LEFT_SIDE;
        var gear = Loadout.STOCK.with(slot, Loadout.Part.ARSENAL_LEFT_SIDE);
        ship.equip(gear);
        check(MissileSpec.forShip(ship,slot).level()==0, "Базовая ракета");
        for (int i=0; i<2; i++) {
            ship.earn(ship.xpToEvolution(),42);
            ship.evolve(ship.evolution().choices(42).get(0),42);
        }
        var first = MissileSpec.forShip(ship,slot);
        check(first.level()==1 && first.head()==MissileSpec.Head.CLUSTER, "Открытие кассеты");
        ship.stats().add(RunStats.Key.MISSILE, MissileSpec.SECOND);
        check(MissileSpec.forShip(ship,slot).level()==2, "Второй уровень");
        ship.stats().add(RunStats.Key.MISSILE, MissileSpec.THIRD-MissileSpec.SECOND);
        var last = MissileSpec.forShip(ship,slot);
        check(last.level()==3 && last.speed()>first.speed() && last.turn()>first.turn()
                && last.radius()>first.radius(), "Рост характеристик ракет");
        var restored = new ShipProgress();
        restored.restore(GameMode.NORMAL,ship.snapshot());
        check(last.equals(MissileSpec.forShip(restored,slot)), "Восстановление ракет");
        bullets.clear();
        player.launchMissile();
        check(player.missiles==0 && bullets.size()==1 && bullets.get(0).guidance.equals(last),"Один пуск");
        ship.damageModule(slot);
        ship.damageModule(slot);
        check(MissileSpec.forShip(ship,slot).head()==MissileSpec.Head.STANDARD
                && bullets.get(0).guidance.equals(last), "Отказ установки после пуска");
        explosions = new ArrayList<>();
        for (var part : new Loadout.Part[]{Loadout.Part.ARSENAL_LEFT_SIDE, Loadout.Part.INFERNO_LEFT_SIDE,
                Loadout.Part.PLASMA_LEFT_SIDE, Loadout.Part.CRYO_LEFT_SIDE}) {
            enemies.clear();
            bullets.clear();
            ship.equip(Loadout.STOCK.with(slot,part));
            boolean emp = part == Loadout.Part.PLASMA_LEFT_SIDE;
            var boss = missileTarget(100,ShipSpec.Boss.FLAGSHIP,emp);
            enemies.add(boss);
            for (int i=0;i<4;i++) enemies.add(missileTarget(130+i,ShipSpec.Boss.NONE,emp));
            var far = missileTarget(350,ShipSpec.Boss.NONE,false);
            enemies.add(far);
            int before = boss.remainingHealth(), nearby = far.remainingHealth();
            bullets.add(new Bullet(0,100,100,ship,true,slot));
            new CombatResolver().resolve(RivalFleet.EMPTY,100,9);
            check(far.remainingHealth()==nearby && !far.chilled(), "Граница взрыва");
            if (emp) check(boss.overloaded() && enemies.get(1).overloaded(), "ЭМИ");
            if (part==Loadout.Part.CRYO_LEFT_SIDE) check(boss.chilled() && enemies.get(1).chilled(), "Криополе");
            if (part==Loadout.Part.INFERNO_LEFT_SIDE) check(enemies.get(4).remainingHealth()<nearby,"Термобарическая волна");
            if (part==Loadout.Part.ARSENAL_LEFT_SIDE) {
                check(enemies.get(3).remainingHealth()<nearby && enemies.get(4).remainingHealth()==nearby,"Три фрагмента");
                check(before-boss.remainingHealth()==ship.evolution().bossDamage(player.damagePercent()*ship.active().missileFactor()),
                        "Один прямой удар по боссу");
            }
        }
        enemies.clear();
    }

    private static void tracking() {
        for (int course : new int[]{0, 1, -1}) {
            int[] tick = {0}, hits = {0};
            player = new Player() {
                @Override public int getX() { return 200 + course * (tick[0]-198); }
                @Override public int getY() { return 280; }
                @Override public double stepX() { return course; }
                @Override public void takeEnemyShot(ShipSpec spec, int wave, double x, double y) { hits[0]++; }
            };
            var fire = new EnemyFire();
            enemies.clear();
            enemies.add(new Enemy(ShipSpec.drone(1),3) {
                @Override public double getX() { return 100 + 2 * (tick[0]-150); }
                @Override public double getY() { return 80; }
                @Override public boolean canShoot() { return true; }
            });
            for (tick[0]=1;tick[0]<=300;tick[0]++) fire.update(3,false);
            check(hits[0]==1, "Стрельба в движении, курс " + course);
        }
        enemies.clear();
    }

    private static void enemyFire() {
        var fire = new EnemyFire();
        player = new Player() {
            @Override public int getX() { return 200; }
            @Override public int getY() { return 460; }
        };
        int hull = player.progress().hp();
        var scout = new Enemy(new ShipSpec(ShipSpec.Role.SCOUT, 1, ShipSpec.Rarity.COMMON,
                Set.of(), ShipSpec.Boss.NONE, 0, 7), 3);
        enemies.add(scout);
        for (int i=0; i<100 && !scout.canShoot(); i++) scout.update();
        for (int i=0; i<360; i++) fire.update(2,false);
        check(fire.shooter()==null && fire.size()==0, "Ранний огонь");
        for (int i=0; i<150; i++) fire.update(3,false);
        check(fire.shooter()==scout && fire.size()==0, "Предупреждение разведчика");
        enemies.clear();
        fire.update(3,false);
        check(fire.shooter()==null, "Отмена выстрела");
        enemies.add(scout);
        for (int i=0; i<198; i++) fire.update(3,false);
        check(fire.size()==1, "Одиночный выстрел");
        var shot = fire.shot(0);
        double x = shot.x(), y = shot.y();
        fire.update(3,true);
        check(Math.abs(Math.hypot(shot.x()-x,shot.y()-y)-.96)<.001, "Замедление выстрела");
        for (int i=0; i<200; i++) fire.update(3,false);
        check(player.getArmor()==0 && hull==player.progress().hp() && fire.size()==0, "Броня поглощает выстрел");
        player.takeEnemyShot(scout.spec(),3,0,0);
        check(hull-player.progress().hp()==10, "Лёгкое попадание");
        for (var type : ShipSpec.Boss.values()) {
            if (type==ShipSpec.Boss.NONE) continue;
            fire.reset();
            enemies.clear();
            var boss = new Enemy(new ShipSpec(ShipSpec.Role.FIGHTER,1,ShipSpec.Rarity.COMMON,
                    Set.of(),type,0,9),100);
            enemies.add(boss);
            for (int i=0; i<400 && boss.boss().clock()<BossEncounter.WARNING; i++) {
                boss.update();
                fire.update(100,false);
            }
            check(fire.shooter()==boss && fire.size()==0, "Подготовка залпа " + type);
            boss.update();
            fire.update(100,false);
            check(fire.size()==1+2*type.ordinal(), "Размер залпа " + type);
            for (int i=0; i<40; i++) boss.update();
            check(boss.boss().exposed(), "Окно контратаки " + type);
            int before = boss.remainingHealth();
            boss.hit(100);
            check(before-boss.remainingHealth()==150, "Уязвимое ядро");
        }
        enemies.clear();
    }

    public static void main(String[] args) {
        player = new Player() { @Override public boolean isVulnerable() { return false; } };
        enemies=new ArrayList<>();
        bullets=new ArrayList<>();
        powerUps=new ArrayList<>();
        pickupEffects=new ArrayList<>();
        com.mrtgames.core.entities.enemy.BossTacticsCheck.run();
        com.mrtgames.core.entities.enemy.SquadCheck.run();
        com.mrtgames.core.entities.enemy.NemesisCheck.run();
        ammunition();
        grid();
        penetration();
        ricochet();
        guidance();
        order(5,16);
        order(6,15);
        order(6,16);
        order(32,32);
        tracking();
        enemyFire();
        missiles();
        SynergyCheck.run();
        System.out.println("Collision checks passed");
    }
}
