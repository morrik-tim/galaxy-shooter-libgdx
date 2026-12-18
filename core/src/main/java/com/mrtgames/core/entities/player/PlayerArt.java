package com.mrtgames.core.entities.player;

import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.effects.HullDamage;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.ui.UiTheme;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Общие для всех забегов изображения, предпросмотр эволюции и эффекты корабля. */
public final class PlayerArt {
    private static final BufferedImage NORMAL = loadImage("/com/mrtGames/res/img/ship.png");
    private static final BufferedImage DAMAGED = loadImage("/com/mrtGames/res/img/ship2.png");
    private static final int SPRITE_WIDTH = 23;
    private static final double DAMAGE_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 40_000_000.0;
    private static final int DAMAGE_SHAKE_X_AMPLITUDE = 3;
    private static final int DAMAGE_SHAKE_Y_AMPLITUDE = 2;

    private PlayerArt() {}

    public static void drawPreview(Graphics2D g, Evolution model) {
        drawHull(g, model, NORMAL);
    }

    /** Рисует двигатели позади повёрнутого корабля и мигающий спрайт защиты при попадании. */
    public static void draw(Graphics2D g, Player player, ShipAtlas ships) {
        ShipFlight flight = player.flight;
        ShipProgress progress = player.progress();
        ShipFault fault = player.fault();
        int faultTicks = player.faultTicks();
        boolean recovering = !player.isVulnerable();
        int shakeX = 0;
        int shakeY = 0;
        if (recovering) {
            // Смещается только изображение: координаты движения и столкновений игрока не меняются.
            double phase = (CombatClock.nanos() - player.getRecoveryStartedAtNanos()) * DAMAGE_SHAKE_ANGULAR_SPEED;
            shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SHAKE_X_AMPLITUDE);
            shakeY = (int) Math.round(Math.cos(phase * 1.3) * DAMAGE_SHAKE_Y_AMPLITUDE);
        }

        double drawCenterX = flight.x + shakeX;
        double drawCenterY = flight.y + Player.SPRITE_CENTER_OFFSET_Y + shakeY;
        if (flight.up && !flight.down) drawMainEngineFlame(g, player, drawCenterX, drawCenterY);
        if (flight.down && !flight.up) drawReversePuffs(g, player, drawCenterX, drawCenterY);
        if (flight.left != flight.right) drawRotationPuffs(g, player, drawCenterX, drawCenterY, flight.left ? 1 : -1);

        Graphics2D shipGraphics = (Graphics2D) g.create();
        shipGraphics.translate(drawCenterX, drawCenterY);
        shipGraphics.scale(player.scale(), player.scale());
        shipGraphics.rotate(Math.toRadians(flight.headingDegrees));
        int stage = HullDamage.stage((double) progress.hp() / progress.maxHp());
        var sprite = HullDamage.sprite(recovering ? DAMAGED : NORMAL, stage);
        if (ships == null || !ships.submit(composedHull(progress.evolution(), sprite, stage + (recovering ? 5 : 0)), drawCenterX,
                drawCenterY, 16 * player.scale(), flight.headingDegrees, 1)) {
            drawHull(shipGraphics, progress.evolution(), sprite);
        }
        HullDamage.drawPlume(shipGraphics, stage, Player.SPRITE_HEIGHT / 2.0, 0);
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
                int age = (fault.duration - faultTicks + 5 * i) % 15;
                shipGraphics.setColor(i == 0 ? UiTheme.GOLD : UiTheme.DANGER);
                shipGraphics.fillRect(x0 + (side + i - 1) * age / 4, y0 + age / 2, 1, 2);
            }
        }
        shipGraphics.dispose();
    }

    // При смене поколения меняются крылья и маркировка. Храним только текущую модель.
    private static Evolution cachedModel;
    private static final BufferedImage[] HULLS = new BufferedImage[10];

    private static BufferedImage composedHull(Evolution model, BufferedImage sprite, int index) {
        if (model != cachedModel) {
            cachedModel = model;
            java.util.Arrays.fill(HULLS, null);
        }
        if (HULLS[index] == null) {
            var image = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB_PRE);
            var g = image.createGraphics();
            g.translate(64, 64);
            g.scale(4, 4);
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            drawHull(g, model, sprite);
            g.dispose();
            HULLS[index] = image;
        }
        return HULLS[index];
    }

    /** Превью и боевой спрайт собираются из одних и тех же деталей. */
    private static void drawHull(Graphics2D g, Evolution model, BufferedImage sprite) {
        var hull = model.current();
        if (hull != null) {
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            for (int side : new int[]{-1, 1}) {
                var wing = (Graphics2D) g.create();
                wing.scale(side, 1);
                // Контур правой консоли зеркально повторяется слева.
                var outline = switch (hull) {
                    case INTERCEPTOR -> new int[]{3,5, 9,-12, 10,3, 7,10};
                    case DESTROYER -> new int[]{4,5, 8,-8, 10,-8, 10,-3, 13,-3, 12,8, 6,10};
                    case FORTRESS -> new int[]{3,1, 6,-6, 10,-5, 13,1, 12,8, 5,10};
                    case PHANTOM -> new int[]{4,3, 12,-8, 9,1, 13,10, 6,7};
                    case VANGUARD -> new int[]{3,0, 11,-7, 10,0, 13,5, 8,10};
                    case TITAN -> new int[]{4,2, 9,-2, 14,-2, 14,8, 11,11, 5,10};
                    case REAPER -> new int[]{4,3, 11,-2, 13,-9, 14,2, 10,9, 5,9};
                    case OVERDRIVE -> new int[]{4,3, 9,-3, 12,1, 12,10, 6,10};
                    case GUARDIAN -> new int[]{3,1, 8,-5, 12,0, 13,6, 7,10};
                    case SINGULARITY -> new int[]{4,2, 11,-4, 13,4, 9,10, 5,6};
                };
                var path = new Path2D.Double();
                path.moveTo(outline[0], outline[1]);
                for (int i = 2; i < outline.length; i += 2) path.lineTo(outline[i], outline[i + 1]);
                path.closePath();
                wing.setPaint(new java.awt.GradientPaint(6, -3, new Color(0xffc334), 11, 9, new Color(0xac3106)));
                wing.fill(path);
                wing.setColor(hull.color);
                wing.setStroke(new java.awt.BasicStroke(.65f));
                wing.draw(path);
                var clip = wing.getClip();
                wing.clip(path);
                wing.setColor(new Color(0x142b46));
                wing.fillPolygon(new int[]{7, 10, 13, 9}, new int[]{7, -5, 7, 10}, 4);
                wing.setColor(hull.color);
                wing.drawLine(9, 6, 10, -1);
                wing.setClip(clip);
                if (hull == Evolution.Hull.OVERDRIVE || hull == Evolution.Hull.TITAN) {
                    wing.setColor(new Color(0x142b46));
                    wing.fillRoundRect(7, 8, 5, 3, 2, 2);
                    wing.setColor(hull.color);
                    wing.fillRect(8, 10, 3, hull == Evolution.Hull.OVERDRIVE ? 4 : 1);
                }
                wing.dispose();
            }
        }
        if (sprite != null) g.drawImage(sprite, -SPRITE_WIDTH / 2, -Player.SPRITE_HEIGHT / 2, SPRITE_WIDTH, Player.SPRITE_HEIGHT, null);
        if (hull == null) return;
        g.setColor(new Color(0x142b46));
        g.fillOval(-3, -6, 6, 6);
        g.setColor(hull.color);
        g.fillOval(-2, -5, 4, 4);
        for (int i = 0; i < Math.min(4, model.mark() - 1); i++) g.fillRect(-1, 1 + i * 2, 2, 1);
        if (hull == Evolution.Hull.GUARDIAN || hull == Evolution.Hull.SINGULARITY) {
            g.setStroke(new java.awt.BasicStroke(.5f));
            g.drawOval(-13, -13, 26, 26);
        }
    }

    /** Рисует короткое красно-оранжевое пламя основного двигателя при нажатом W. */
    private static void drawMainEngineFlame(Graphics2D g, Player player, double centerX, double centerY) {
        ShipFlight flight = player.flight;
        double pulse = 0.5 + 0.5 * Math.sin(flight.flamePhase);
        float outerLength = (float) (7.0 + pulse * 4.0);
        Graphics2D flameGraphics = (Graphics2D) g.create();
        flameGraphics.translate(centerX, centerY);
        flameGraphics.scale(player.scale(), player.scale());
        flameGraphics.rotate(Math.toRadians(flight.headingDegrees));
        drawFlameShape(flameGraphics, outerLength, 4.2f,
                new Color(235, 43, 30, 210));
        drawFlameShape(flameGraphics, outerLength * 0.72f, 2.8f,
                new Color(255, 112, 23, 235));
        drawFlameShape(flameGraphics, outerLength * 0.43f, 1.3f,
                UiTheme.GOLD);
        flameGraphics.dispose();
    }

    /** Строит узкое пламя локально за соплом, чтобы оно поворачивалось вместе с корпусом. */
    private static void drawFlameShape(Graphics2D g, float length,
            float width, Color color) {
        final float startY = 10.0f;
        Path2D.Float flame = new Path2D.Float();
        flame.moveTo(-width * 0.5f, startY);
        flame.curveTo(-width * 0.7f, startY + length * 0.35f,
                -width * 0.35f, startY + length * 0.8f, 0.0f, startY + length);
        flame.curveTo(width * 0.35f, startY + length * 0.8f,
                width * 0.7f, startY + length * 0.35f, width * 0.5f, startY);
        flame.closePath();
        g.setColor(color);
        g.fill(flame);
    }

    /** Показывает мягкие бело-голубые пшики маневрового сопла при повороте A/D. */
    private static void drawRotationPuffs(Graphics2D g, Player player, double centerX, double centerY, int side) {
        ShipFlight flight = player.flight;
        double pulse = 0.5 + 0.5 * Math.sin(flight.flamePhase * 1.7 + 0.8);
        Graphics2D puffGraphics = (Graphics2D) g.create();
        puffGraphics.translate(centerX, centerY);
        puffGraphics.scale(player.scale(), player.scale());
        puffGraphics.rotate(Math.toRadians(flight.headingDegrees));
        for (int puff = 0; puff < 4; puff++) {
            double distance = 1.5 + puff * (1.7 + pulse * 0.5);
            int size = 4 - puff / 2;
            int alpha = 205 - puff * 38;
            int puffX = (int) Math.round(side * (9.0 + distance));
            int puffY = (int) Math.round(1.0 + distance * 0.45);
            puffGraphics.setColor(new Color(136, 215, 255, Math.max(45, alpha / 2)));
            puffGraphics.fillOval(puffX - size / 2 - 1, puffY - size / 2 - 1, size + 2, size + 2);
            puffGraphics.setColor(new Color(239, 249, 255, alpha));
            puffGraphics.fillOval(puffX - size / 2, puffY - size / 2, size, size);
        }
        puffGraphics.dispose();
    }

    /** Показывает короткие холодные струи у носа при тяге в сторону кормы. */
    private static void drawReversePuffs(Graphics2D g, Player player, double centerX, double centerY) {
        ShipFlight flight = player.flight;
        double pulse = 0.5 + 0.5 * Math.sin(flight.flamePhase * 1.4);
        Graphics2D puffGraphics = (Graphics2D) g.create();
        puffGraphics.translate(centerX, centerY);
        puffGraphics.scale(player.scale(), player.scale());
        puffGraphics.rotate(Math.toRadians(flight.headingDegrees));
        for (int engineSide : new int[] {-1, 1}) {
            for (int puff = 0; puff < 3; puff++) {
                double distance = 1.5 + puff * (1.8 + pulse * 0.4);
                int size = 4 - puff / 2;
                int alpha = 205 - puff * 48;
                int puffX = (int) Math.round(engineSide * (3.0 + distance * 0.35));
                int puffY = (int) Math.round(-9.0 - distance);
                puffGraphics.setColor(new Color(136, 215, 255, Math.max(45, alpha / 2)));
                puffGraphics.fillOval(puffX - size / 2 - 1, puffY - size / 2 - 1,
                        size + 2, size + 2);
                puffGraphics.setColor(new Color(239, 249, 255, alpha));
                puffGraphics.fillOval(puffX - size / 2, puffY - size / 2, size, size);
            }
        }
        puffGraphics.dispose();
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
