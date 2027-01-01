package com.mrtgames.core.entities.player;

import com.mrtgames.core.rendering.VisualQuality.Detail;
import com.mrtgames.core.rendering.sprites.CombatFx;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.rendering.sprites.ShipAssembly;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Общие для всех забегов изображения, предпросмотр эволюции и эффекты корабля. */
public final class PlayerArt {
    private static final BufferedImage NORMAL = loadImage("/com/mrtGames/res/img/ship.png");
    private static final BufferedImage DAMAGED = loadImage("/com/mrtGames/res/img/ship2.png");
    private static final double DAMAGE_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 40_000_000.0;
    private static final int DAMAGE_SHAKE_X_AMPLITUDE = 3;
    private static final int DAMAGE_SHAKE_Y_AMPLITUDE = 2;

    private PlayerArt() {}

    static int hitOffsetX(long elapsed) {
        return elapsed<0 ? 0 : (int)Math.round(Math.sin(elapsed*DAMAGE_SHAKE_ANGULAR_SPEED)*DAMAGE_SHAKE_X_AMPLITUDE);
    }

    static int hitOffsetY(long elapsed) {
        return elapsed<0 ? 0 : (int)Math.round(Math.cos(elapsed*DAMAGE_SHAKE_ANGULAR_SPEED*1.3)*DAMAGE_SHAKE_Y_AMPLITUDE);
    }

    public static void drawPreview(Graphics2D g, PlayerDesign model) {
        PlayerModules.draw(g,model,NORMAL,false);
    }

    /** Рисует двигатели позади повёрнутого корабля и мигающий спрайт защиты при попадании. */
    public static void draw(Graphics2D g, Player player, ShipAtlas ships) {
        ShipFlight flight = player.flight;
        ShipProgress progress = player.progress();
        ShipFault fault = player.fault();
        int faultTicks = player.faultTicks();
        long elapsed=player.hitElapsedNanos();
        boolean recovering=elapsed>=0;
        double drawCenterX = flight.x + hitOffsetX(elapsed);
        double drawCenterY = flight.y + Player.SPRITE_CENTER_OFFSET_Y + hitOffsetY(elapsed);
        int stage = HullDamage.stage((double) progress.hp() / progress.maxHp());
        var sprite = sprite(player,recovering,stage);
        if (ships != null && drawHull(ships,sprite,design,flight,drawCenterX,drawCenterY,player.scale(),
                flight.headingDegrees,stage,flight.muzzle(),player.overheated(),progress.breachThroughWave()>0,
                fault,faultTicks,player.faultDuration(),CombatClock.nanos())) return;
        Graphics2D shipGraphics = (Graphics2D) g.create();
        shipGraphics.translate(drawCenterX, drawCenterY);
        shipGraphics.scale(player.scale(), player.scale());
        shipGraphics.rotate(Math.toRadians(flight.headingDegrees));
        shipGraphics.drawImage(sprite,-16,-16,32,32,null);
        HullDamage.drawPlume(shipGraphics,stage,Player.SPRITE_HEIGHT/2.0,0);
        if (progress.breachThroughWave() > 0) {
            shipGraphics.setColor(UiTheme.CYAN);
            int drift = (int) (flight.flamePhase * 2) % 7;
            shipGraphics.drawLine(-6 - drift, 3 + drift, -9 - drift, 5 + drift);
        }
        if (fault != null) {
            // Искры привязаны к месту поломки на повёрнутом корпусе.
            int side = fault == ShipFault.DRIVE ? 0 : (faultTicks / 18 % 2 == 0 ? -1 : 1);
            int x0 = side * 9;
            int y0 = switch (fault) {
                case DRIVE -> 10;
                case MANEUVER -> 8;
                case OVERHEAT, GUN_JAM -> -5;
                case EMP -> 0;
            };
            for (int i = 0; i < 3; i++) {
                int age = (player.faultDuration() - faultTicks + 5 * i) % 15;
                shipGraphics.setColor(i == 0 ? UiTheme.GOLD : UiTheme.DANGER);
                shipGraphics.fillRect(x0 + (side + i - 1) * age / 4, y0 + age / 2, 1, 2);
            }
        }
        shipGraphics.dispose();
    }

    // Состояния попадания и прочности используют одну сборку одного и того же корпуса.
    private static final java.util.LinkedHashMap<PlayerDesign,BufferedImage[]> MODELS =
            new java.util.LinkedHashMap<>(32,.75f,true);
    private static Evolution lastEvolution;
    private static int lastLevel, lastArmor, lastPower;
    private static PlayerDesign design;
    private static BufferedImage[] current;

    public static BufferedImage prepare(Player player,boolean hit) {
        return sprite(player,hit,0);
    }

    static BufferedImage sprite(Player player, boolean hit, int stage) {
        var ship = player.progress();
        if (design == null || design.loadout() != ship.loadout() || lastEvolution != ship.evolution() || lastLevel != ship.level()
                || lastArmor != player.getArmor() || lastPower != player.getPowerLevel()) {
            lastEvolution = ship.evolution();
            lastLevel = ship.level();
            lastArmor = player.getArmor();
            lastPower = player.getPowerLevel();
            design = PlayerDesign.of(ship,lastArmor,lastPower,ship.loadout());
            current = MODELS.computeIfAbsent(design, k -> new BufferedImage[2]);
            if (MODELS.size()>32) MODELS.remove(MODELS.keySet().iterator().next());
        }
        int index = hit ? 1 : 0;
        if (current[index] == null) {
            current[index] = assemble(design,hit);
        }
        return HullDamage.sprite(current[index],stage);
    }

    static boolean drawHull(ShipAtlas ships, BufferedImage sprite, PlayerDesign model, ShipFlight flight,
                            double drawCenterX, double drawCenterY, double scale, double heading, int stage,
                            float flash, boolean hot, boolean leak, ShipFault fault, int faultTicks, int duration, long time) {
        return drawHull(ships,sprite,model,flight,drawCenterX,drawCenterY,scale,heading,stage,flash,hot,leak,
                fault,faultTicks,duration,time,1f);
    }

    static boolean drawHull(ShipAtlas ships, BufferedImage sprite, PlayerDesign model, ShipFlight flight,
                            double drawCenterX, double drawCenterY, double scale, double heading, int stage,
                            float flash, boolean hot, boolean leak, ShipFault fault, int faultTicks, int duration,
                            long time, float alpha) {
        var fx=ships.effects().at(drawCenterX,drawCenterY,scale,heading,1);
        engines(fx,flight,model.thrust());
        if (ships.detail()!=Detail.LOW && flight.exhaust>.015f)
            fx.glow(0,12,13+7*flight.exhaust,INNER,.62*flight.exhaust);
        if (flash>0) {
            double radians=Math.toRadians(heading);
            double tip=Player.SPRITE_HEIGHT*.5*scale;
            ships.flash(drawCenterX+Math.sin(radians)*tip,drawCenterY-Math.cos(radians)*tip,28,flash);
            for (int i=0;i<flight.firedBarrels;i++) {
                double x=(i-(flight.firedBarrels-1)*.5)*Player.BARREL_SPACING;
                if (ships.detail()!=Detail.LOW) fx.glow(x,-11.5,10,UiTheme.GOLD,.50*flash);
                fx.dot(x,-11.5,4.5,UiTheme.GOLD,.58*flash);
                fx.line(x,-12,5*flash,1.6,90,WHITE,flash);
            }
        }
        if (ships.hull(sprite,
                drawCenterX,drawCenterY,16*scale,heading,alpha,stage,hot)) {
            ships.playerLights(flight.exhaust,flash);
            if (stage >= 3) HullDamage.plume(fx.at(drawCenterX,drawCenterY,scale*Player.SPRITE_HEIGHT/100,heading,1),stage,0);
            fx.at(drawCenterX,drawCenterY,scale,heading,1);
            if (ships.detail() != Detail.LOW && model.loadout().needsRepair())
                ModuleDamage.sparks(fx, model, time);
            if (leak) {
                int drift=(int)(flight.flamePhase*2)%7;
                fx.line(-7.5-drift,4+drift,4,1,146,UiTheme.CYAN,1);
            }
            if (fault != null) {
                int side=fault==ShipFault.DRIVE ? 0 : (faultTicks/18%2==0 ? -1 : 1);
                int y=switch(fault) {
                    case DRIVE -> 10;
                    case MANEUVER -> 8;
                    case OVERHEAT, GUN_JAM -> -5;
                    case EMP -> 0;
                };
                for (int i=0; i<3; i++) {
                    int age=(duration-faultTicks+5*i)%15;
                    fx.line(side*9+(side+i-1)*age/4,y+age/2,2,1,90,i==0 ? UiTheme.GOLD : UiTheme.DANGER,1);
                }
            }
            return true;
        }
        return false;
    }

    static BufferedImage assemble(PlayerDesign model,boolean hit) {
        return ShipAssembly.bake(128,32,g -> PlayerModules.draw(g,model,hit ? DAMAGED : NORMAL,hit));
    }

    private static final Color OUTER = new Color(235,43,30), INNER = new Color(255,112,23);
    private static final Color BLUE = new Color(136,215,255), WHITE = new Color(239,249,255);

    private static void engines(CombatFx fx, ShipFlight f, int thrust) {
        if (f.forwardJet > .2) {
            double length=9+thrust*.7+2*Math.sin(f.flamePhase);
            fx.fire(0,10,5+thrust*.6,length,OUTER,.82);
            fx.fire(0,10,3.3,length*.72,INNER,.92);
            fx.fire(0,10,1.6,length*.43,UiTheme.GOLD,1);
        }
        if (f.forwardJet < -.2) {
            double step=2+.2*Math.sin(f.flamePhase*1.4);
            for (int side=-1; side<=1; side+=2) for (int i=0; i<3; i++) {
                double d=1.5+i*step;
                puff(fx,side*(3+d*.35),-9-d,4-i/2,205-i*48);
            }
        }
        if (Math.abs(f.lateralJet) > .2) {
            double step=1.95+.25*Math.sin(f.flamePhase*1.7+.8);
            for (int i=0; i<4; i++) {
                double d=1.5+i*step;
                puff(fx,(f.lateralJet < 0 ? 1 : -1)*(9+d),1+d*.45,4-i/2,205-i*38);
            }
        }
    }

    private static void puff(CombatFx fx,double x,double y,int size,int alpha) {
        if (fx.detail()!=Detail.LOW) fx.dot(x,y,size+2,BLUE,Math.max(45,alpha/2)/255.0);
        fx.dot(x,y,size,WHITE,alpha/255.0);
    }

    private static BufferedImage loadImage(String resourcePath) {
        try (InputStream input = PlayerArt.class.getResourceAsStream(resourcePath)) {
            if (input == null) return null;
            BufferedImage image = ImageIO.read(input);
            // Уменьшаем большими ступенями один раз, чтобы при поворотах не мерцали тонкие края.
            while (image != null && image.getWidth() > 320) {
                var smaller = new BufferedImage(image.getWidth() / 2, image.getHeight() / 2,
                        BufferedImage.TYPE_INT_ARGB_PRE);
                var graphics = smaller.createGraphics();
                graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                        java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(image, 0, 0, smaller.getWidth(), smaller.getHeight(), null);
                graphics.dispose();
                image = smaller;
            }
            return image;
        }
        catch (java.io.IOException e) {
            return null;
        }
    }

}
