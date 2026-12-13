package com.mrtgames.core.rendering;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.entities.ShipProgress;
import com.mrtgames.core.entities.Perk;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.ui.UiTheme;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.Stroke;
import java.io.IOException;
import java.net.URL;

/** Рисует игровое поле, эффекты и интерфейс в буфер Java2D для последующей передачи в LibGDX. */
public final class GameRenderer {
    private static final Color BACKGROUND_COLOR = new Color(0, 0, 25);
    private static final Color SPACE_DARK_OVERLAY = new Color(0, 0, 25, 60);
    private static final Color SLOW_OVERLAY_COLOR = new Color(255, 255, 255, 30);
    private static final Color LIFE_COLOR = new Color(255, 127, 181);
    private static final Color HUD_BAND_OVERLAY = new Color(1, 3, 10, 145);
    private static final Color HUD_PANEL_BACKGROUND = new Color(3, 6, 12, 150);
    private static final Color HUD_PANEL_BORDER = new Color(102, 188, 220, 100);
    private static final Color HUD_PANEL_HIGHLIGHT = new Color(160, 220, 245, 42);
    private static final Color HUD_BAND_SEPARATOR = new Color(92, 175, 215, 72);
    private static final BasicStroke HUD_PANEL_STROKE = new BasicStroke(1.0f);
    private static final Color[] WAVE_COLORS = createWaveColors();
    private static final int PAUSE_BUTTON_WIDTH = 32;
    private static final int PAUSE_BUTTON_HEIGHT = 32;
    private static final int STARFIELD_IMAGE_WIDTH = 400;
    private static final int STARFIELD_IMAGE_HEIGHT = 600;

    private final AnimatedGifBackground starfieldImage;
    private final long starfieldStartNanos = System.nanoTime();
    private final int starfieldDrawX;
    private final int starfieldDrawY;
    private final int starfieldDrawWidth;
    private final int starfieldDrawHeight;
    private final int hudBackdropDrawX;
    private final int hudBackdropDrawY;
    private final int hudBackdropDrawWidth;
    private final int hudBackdropDrawHeight;
    private boolean pauseButtonHovered;

    public GameRenderer() {
        double scale = Math.max(
                (double) GamePanel.WIDTH / STARFIELD_IMAGE_WIDTH,
                (double) GamePanel.HEIGHT / STARFIELD_IMAGE_HEIGHT);
        this.starfieldDrawWidth = (int) Math.ceil(STARFIELD_IMAGE_WIDTH * scale);
        this.starfieldDrawHeight = (int) Math.ceil(STARFIELD_IMAGE_HEIGHT * scale);
        this.starfieldDrawX = (GamePanel.WIDTH - this.starfieldDrawWidth) / 2;
        this.starfieldDrawY = (GamePanel.HEIGHT - this.starfieldDrawHeight) / 2;
        double frameScale = Math.max(
                (double) GamePanel.WIDTH / STARFIELD_IMAGE_WIDTH,
                (double) GamePanel.FRAME_HEIGHT / STARFIELD_IMAGE_HEIGHT);
        this.hudBackdropDrawWidth = (int) Math.ceil(STARFIELD_IMAGE_WIDTH * frameScale);
        this.hudBackdropDrawHeight = (int) Math.ceil(STARFIELD_IMAGE_HEIGHT * frameScale);
        this.hudBackdropDrawX = (GamePanel.WIDTH - this.hudBackdropDrawWidth) / 2;
        this.hudBackdropDrawY = (GamePanel.FRAME_HEIGHT - this.hudBackdropDrawHeight) / 2;
        URL starfield = GameRenderer.class.getResource("/com/mrtGames/res/img/space-flythrough-background.gif");
        if (starfield == null) {
            throw new IllegalStateException("Не найден GIF-фон игры: space-flythrough-background.gif");
        }
        try {
            this.starfieldImage = AnimatedGifBackground.load(starfield, STARFIELD_IMAGE_WIDTH, STARFIELD_IMAGE_HEIGHT);
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось загрузить GIF-фон игры", exception);
        }
    }

    /** Заполняет полосы HUD приглушёнными звёздами и отделяет их тонкой линией от игрового поля. */
    public void renderHudBackdrop(Graphics2D g, boolean dimForHud) {
        int bottomBandY = GamePanel.HUD_TOP_HEIGHT + GamePanel.HEIGHT;
        Color oldColor = g.getColor();
        Shape oldClip = g.getClip();
        long elapsedNanos = System.nanoTime() - starfieldStartNanos;

        g.clipRect(0, 0, GamePanel.WIDTH, GamePanel.HUD_TOP_HEIGHT);
        starfieldImage.draw(g, hudBackdropDrawX, hudBackdropDrawY,
                hudBackdropDrawWidth, hudBackdropDrawHeight, elapsedNanos);
        g.setClip(oldClip);

        g.clipRect(0, bottomBandY, GamePanel.WIDTH, GamePanel.HUD_BOTTOM_HEIGHT);
        starfieldImage.draw(g, hudBackdropDrawX, hudBackdropDrawY,
                hudBackdropDrawWidth, hudBackdropDrawHeight, elapsedNanos);
        g.setClip(oldClip);

        if (dimForHud) {
            g.setColor(HUD_BAND_OVERLAY);
            g.fillRect(0, 0, GamePanel.WIDTH, GamePanel.HUD_TOP_HEIGHT);
            g.fillRect(0, bottomBandY, GamePanel.WIDTH, GamePanel.HUD_BOTTOM_HEIGHT);
            g.setColor(HUD_BAND_SEPARATOR);
            g.drawLine(0, GamePanel.HUD_TOP_HEIGHT, GamePanel.WIDTH, GamePanel.HUD_TOP_HEIGHT);
            g.drawLine(0, bottomBandY, GamePanel.WIDTH, bottomBandY);
        }
        g.setColor(oldColor);
    }

    /** Рисует зацикленный GIF-фон, подогнанный к размеру игрового поля. */
    public void renderBackground(Graphics2D g) {
        g.setColor(BACKGROUND_COLOR);
        g.fillRect(0, 0, GamePanel.WIDTH, GamePanel.HEIGHT);
        starfieldImage.draw(g, starfieldDrawX, starfieldDrawY, starfieldDrawWidth, starfieldDrawHeight,
                System.nanoTime() - starfieldStartNanos);
        g.setColor(SPACE_DARK_OVERLAY);
        g.fillRect(0, 0, GamePanel.WIDTH, GamePanel.HEIGHT);
    }

    /** Подсвечивает кнопку паузы и переводит игру в меню при нажатии на неё. */
    public void updatePauseButton(int mouseX, int mouseY, boolean leftMouse) {
        int centerX = GamePanel.WIDTH - 24;
        int centerY = GamePanel.HEIGHT + GamePanel.HUD_BOTTOM_HEIGHT / 2;
        pauseButtonHovered = UiTheme.contains(mouseX, mouseY, centerX, centerY,
                PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT);
        if (pauseButtonHovered && leftMouse) GamePanel.states = GamePanel.STATES.MENU;
    }

    /** Рисует только игровое поле: интерфейс выводится отдельно за его границами. */
    public void render(Graphics2D g, GameSimulation simulation) {
        renderWorld(g);
        renderEffectsAndPower(g, simulation);
    }

    private void renderWorld(Graphics2D g) {
        int i;
        for (i = 0; i < GamePanel.bullets.size(); ++i) {
            GamePanel.bullets.get(i).draw(g);
        }
        for (i = 0; i < GamePanel.enemies.size(); ++i) {
            GamePanel.enemies.get(i).draw(g);
        }
        GamePanel.player.draw(g);
    }

    /** Рисует бонусы, взрывы, всплывающий текст, индикатор волны и уровень оружия. */
    private void renderEffectsAndPower(Graphics2D g, GameSimulation simulation) {
        int i;
        if (simulation.isSlowDownActive()) {
            g.setColor(SLOW_OVERLAY_COLOR);
            g.fillRect(0, 0, GamePanel.WIDTH, GamePanel.HEIGHT);
        }
        for (i = 0; i < GamePanel.powerUps.size(); ++i) {
            GamePanel.powerUps.get(i).draw(g);
        }
        for (i = 0; i < GamePanel.explosions.size(); ++i) {
            GamePanel.explosions.get(i).draw(g);
        }
        for (i = 0; i < GamePanel.pickupEffects.size(); ++i) {
            GamePanel.pickupEffects.get(i).draw(g);
        }
        for (i = 0; i < GamePanel.texts.size(); ++i) {
            GamePanel.texts.get(i).draw(g);
        }
        if (simulation.getWaveStartTimer() != 0L) {
            long progressNanos = Math.max(0L, Math.min(simulation.getWaveDelay(), simulation.getWaveStartTimerDiff()));
            int alpha = (int) Math.round(220.0 * Math.sin(Math.PI * progressNanos / simulation.getWaveDelay()));
            alpha = Math.max(0, Math.min(255, alpha));
            int wave = simulation.getWaveNumber();
            var rival = simulation.rival();
            String group = CreateNewEnemies.group(wave).name();
            int center = GamePanel.WIDTH / 2;
            int mid = GamePanel.HEIGHT / 2;
            int waveY = mid + (rival == null ? -3 : -29);
            UiTheme.drawPanel(g, center, mid, 280, rival == null ? 74 : 128);
            UiTheme.drawCenteredText(g, "WAVE  " + wave, center, waveY, UiTheme.VALUE_FONT, WAVE_COLORS[alpha]);
            UiTheme.drawCenteredText(g, group, center, waveY + 19, UiTheme.LABEL_FONT, UiTheme.MUTED);
            if (rival != null) {
                g.setColor(HUD_PANEL_BORDER);
                g.drawLine(center - 99, mid + 1, center + 99, mid + 1);
                UiTheme.drawCenteredText(g, rival.name() + " RETURNS  /  LV " + rival.level(), center,
                        mid + 22, UiTheme.LABEL_FONT, UiTheme.CYAN);
                UiTheme.drawCenteredText(g, rival.title().label, center, mid + 46, UiTheme.BUTTON_FONT, UiTheme.GOLD);
            }
        }
    }

    /** Отображает счётчики в полосах над и под игровым полем. */
    public void renderHud(Graphics2D g, GameSimulation simulation) {
        var player = GamePanel.player;
        var ship = player.progress();
        int wave = simulation.getWaveNumber();
        int percent = (int) Math.ceil(100.0 * ship.hp() / ship.maxHp());
        drawHudPanel(g, 74, 36, 138, 66);
        drawHudPanel(g, 326, 36, 138, 66);
        boolean leaking = ship.breachThroughWave() > 0;
        String hullLabel = leaking ? "LEAK  " + percent + "%" : "HULL  " + percent + "%";
        UiTheme.drawCenteredText(g, hullLabel, 74, 21, UiTheme.LABEL_FONT, leaking ? UiTheme.DANGER : LIFE_COLOR);
        UiTheme.drawProgressBar(g, 17, 28, 114, 7, ship.hp() / (double) ship.maxHp(), LIFE_COLOR);
        UiTheme.drawCenteredText(g, "ARMOR  " + player.getArmor() + " / " + ship.maxArmor(),
                74, 55, UiTheme.LABEL_FONT, UiTheme.GOLD);
        UiTheme.drawCenteredText(g, "WAVE", 200, 18, UiTheme.LABEL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, Integer.toString(wave), 200, 42,
                wave < 100000 ? UiTheme.VALUE_FONT : UiTheme.SMALL_FONT, UiTheme.CYAN);
        UiTheme.drawCenteredText(g, "SCORE  " + player.getScore(), 200, 61, UiTheme.LABEL_FONT, UiTheme.TEXT);
        boolean max = ship.ready();
        UiTheme.drawCenteredText(g, ship.evolution().label() + "   LV " + ship.level(), 326, 21, UiTheme.LABEL_FONT, UiTheme.CYAN);
        UiTheme.drawProgressBar(g, 269, 28, 114, 7, max ? 1 : ship.xp() / (double) ship.required(), UiTheme.CYAN);
        String resource = GamePanel.getGameMode().hasLimitedAmmo()
                ? "AMMO " + player.getAmmo() + "  MSL " + player.missiles
                : "MSL " + player.missiles;
        UiTheme.drawCenteredText(g, resource, 326, 48, UiTheme.SMALL_FONT, UiTheme.TEXT);
        UiTheme.drawCenteredText(g, "LOAD " + Math.round(player.payloadKg()) + " KG", 326, 63,
                UiTheme.SMALL_FONT, player.thrustFactor() < 1 ? UiTheme.GOLD : UiTheme.CYAN);

        int bottomCenterY = GamePanel.HUD_TOP_HEIGHT + GamePanel.HEIGHT + GamePanel.HUD_BOTTOM_HEIGHT / 2;
        drawHudPanel(g, 200, bottomCenterY, 390, 90);
        var notice = ship.notice();
        var fault = player.fault();
        for (var system : ShipProgress.SYSTEMS) {
            int x = 36 + 57 * system.ordinal();
            if (fault != null && fault.system == system) {
                int seconds = (int) Math.ceil(player.faultTicks() / GamePanel.UPDATE_RATE);
                UiTheme.drawCenteredText(g, system.label, x, bottomCenterY - 27, UiTheme.LABEL_FONT, UiTheme.DANGER);
                UiTheme.drawCenteredText(g, seconds + "s", x, bottomCenterY - 12, UiTheme.LABEL_FONT, UiTheme.DANGER);
                UiTheme.drawProgressBar(g, x - 20, bottomCenterY - 9, 40, 4,
                        player.faultTicks() / (double) fault.duration, UiTheme.DANGER);
                continue;
            }
            boolean highlight = notice != null && notice.system() == system;
            Color accent = highlight ? UiTheme.GOLD : UiTheme.CYAN;
            UiTheme.drawCenteredText(g, system.label, x, bottomCenterY - 27, UiTheme.LABEL_FONT,
                    highlight ? accent : UiTheme.MUTED);
            drawSystemIcon(g, system, x - 9, bottomCenterY - 14, accent);
            UiTheme.drawCenteredText(g, Integer.toString(ship.rank(system)), x + 8, bottomCenterY - 8,
                    UiTheme.BODY_FONT, accent);
        }
        int active = 0;
        for (var perk : Perk.ALL) if (ship.perk(perk) > 0) active++;
        int perkX = 178 - (active - 1) * 43;
        for (var perk : Perk.ALL) {
            if (ship.perk(perk) == 0) continue;
            UiTheme.drawCenteredText(g, perk.name() + " " + ship.perk(perk) + (ship.effectivePerk(perk) > ship.perk(perk) ? "+1" : ""), perkX, bottomCenterY + 12,
                    UiTheme.LABEL_FONT, perk.color);
            perkX += 86;
        }
        int statusY = bottomCenterY + (active > 0 ? 30 : 20);
        if (fault != null && fault.duration - player.faultTicks() < 90) {
            UiTheme.drawCenteredText(g, "DAMAGE   /   " + fault.label, 178, statusY + 4,
                    UiTheme.LABEL_FONT, UiTheme.DANGER);
        } else if (notice != null) {
            UiTheme.drawCenteredText(g, "LV UP   /   " + notice.message(), 178, statusY + 4,
                    UiTheme.LABEL_FONT, UiTheme.GOLD);
        } else {
            drawRunStatus(g, simulation, statusY);
        }

        int pauseX = GamePanel.WIDTH - 24;
        UiTheme.drawButton(g, "", pauseX, bottomCenterY, PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT,
                pauseButtonHovered, false);
        g.setColor(UiTheme.CYAN);
        g.fillRoundRect(pauseX - 6, bottomCenterY - 7, 4, 14, 3, 3);
        g.fillRoundRect(pauseX + 2, bottomCenterY - 7, 4, 14, 3, 3);
    }

    private static void drawRunStatus(Graphics2D g, GameSimulation simulation, int statusY) {
        var player = GamePanel.player;
        var ship = player.progress();
        if (simulation.isSlowDownActive()) drawStatusBar(g, "SLOW", simulation.getSlowDownTimerDiff(),
                simulation.getSlowDownLength(), 50, statusY, UiTheme.BLUE);
        if (simulation.isShiftActive()) drawStatusBar(g, "DASH", simulation.getShiftDiffTimer(),
                simulation.getShiftLength(), 306, statusY, UiTheme.GOLD);
        var rival = simulation.rival();
        String status = GamePanel.isHardcoreRun() ? "F   /   " + (ship.single() ? "SINGLE" : "VOLLEY")
                : "DMG  " + player.damagePercent() + "%   /   x" + player.volleySize();
        if (rival != null && !GamePanel.isHardcoreRun()) status = rival.name() + " L" + rival.level();
        UiTheme.drawCenteredText(g, status, 178, statusY + 4, UiTheme.LABEL_FONT, UiTheme.MUTED);
    }

    /** Рисует затемнённую стеклянную подложку, через которую видны звёзды на фоне. */
    private static void drawHudPanel(Graphics2D g, int centerX, int centerY, int width, int height) {
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();
        g.setColor(HUD_PANEL_BACKGROUND);
        g.fillRoundRect(x, y, width, height, 20, 20);
        g.setStroke(HUD_PANEL_STROKE);
        g.setColor(HUD_PANEL_BORDER);
        g.drawRoundRect(x, y, width - 1, height - 1, 20, 20);
        g.setColor(HUD_PANEL_HIGHLIGHT);
        g.drawLine(x + 16, y + 2, x + width - 17, y + 2);
        g.setStroke(oldStroke);
        g.setColor(oldColor);
    }

    private static void drawSystemIcon(Graphics2D g, ShipProgress.SystemType system, int x, int y, Color color) {
        g.setColor(color);
        switch (system) {
            case POWER -> {
                g.drawOval(x - 5, y - 5, 10, 10);
                g.fillOval(x - 2, y - 2, 4, 4);
            }
            case VOLLEY -> {
                for (int i = -1; i <= 1; i++) g.drawLine(x + i * 2, y + 5, x + i * 5, y - 5);
            }
            case THRUST -> {
                for (int d = -1; d <= 4; d += 5) {
                    g.drawLine(x - 5, y + d, x, y + d - 4);
                    g.drawLine(x, y + d - 4, x + 5, y + d);
                }
            }
            case HANDLING -> {
                g.drawLine(x - 5, y, x + 5, y);
                for (int i = -1; i <= 1; i += 2) {
                    g.drawLine(x + 5 * i, y, x + 2 * i, y - 4);
                    g.drawLine(x + 5 * i, y, x + 2 * i, y + 4);
                }
            }
            case HULL -> {
                g.fillRect(x - 5, y - 1, 11, 3);
                g.fillRect(x - 1, y - 5, 3, 11);
            }
            case ARMOR -> {
                g.drawLine(x - 5, y - 5, x + 5, y - 5);
                for (int i = -1; i <= 1; i += 2) {
                    g.drawLine(x + 5 * i, y - 5, x + 4 * i, y + 2);
                    g.drawLine(x + 4 * i, y + 2, x, y + 5);
                }
            }
        }
    }

    /** Рисует короткий индикатор активного эффекта с компактной подписью. */
    private static void drawStatusBar(Graphics2D g, String label, long elapsed, long duration,
            int centerX, int bottomCenterY, Color accent) {
        UiTheme.drawCenteredText(g, label, centerX, bottomCenterY - 2, UiTheme.LABEL_FONT, accent);
        double progress = duration <= 0L ? 0.0 : 1.0 - elapsed / (double) duration;
        UiTheme.drawProgressBar(g, centerX - 34, bottomCenterY + 2, 68, 6, progress, accent);
    }

    private static Color[] createWaveColors() {
        Color[] colors = new Color[256];
        for (int alpha = 0; alpha < colors.length; alpha++) {
            colors[alpha] = new Color(UiTheme.CYAN.getRed(), UiTheme.CYAN.getGreen(), UiTheme.CYAN.getBlue(), alpha);
        }
        return colors;
    }
}
