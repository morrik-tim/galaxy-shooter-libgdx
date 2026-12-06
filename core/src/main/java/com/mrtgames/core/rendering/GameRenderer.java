package com.mrtgames.core.rendering;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.main.GameMode;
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
    private static final Color LIFE_GLOW_COLOR = new Color(255, 117, 168, 70);
    private static final Color LIFE_COLOR = new Color(255, 127, 181);
    private static final Color EMPTY_ARMOR_COLOR = new Color(62, 82, 107);
    private static final Color HUD_BAND_OVERLAY = new Color(1, 3, 10, 145);
    private static final Color HUD_PANEL_BACKGROUND = new Color(3, 6, 12, 150);
    private static final Color HUD_PANEL_BORDER = new Color(102, 188, 220, 100);
    private static final Color HUD_PANEL_HIGHLIGHT = new Color(160, 220, 245, 42);
    private static final Color HUD_BAND_SEPARATOR = new Color(92, 175, 215, 72);
    private static final BasicStroke HUD_PANEL_STROKE = new BasicStroke(1.0f);
    private static final Color[] WAVE_COLORS = createWaveColors();
    private static final java.awt.Font AMMO_FONT = UiTheme.VALUE_FONT.deriveFont(16f);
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
            UiTheme.drawPanel(g, center, GamePanel.HEIGHT / 2, 280, rival == null ? 74 : 96);
            UiTheme.drawCenteredText(g, "WAVE  " + wave, center, GamePanel.HEIGHT / 2 - 3,
                    UiTheme.VALUE_FONT, WAVE_COLORS[alpha]);
            UiTheme.drawCenteredText(g, group, center, GamePanel.HEIGHT / 2 + 16, UiTheme.LABEL_FONT, UiTheme.MUTED);
            if (rival != null) {
                UiTheme.drawCenteredText(g, rival.name() + " RETURNS  /  LV " + rival.level(), center,
                        GamePanel.HEIGHT / 2 + 34, UiTheme.LABEL_FONT, UiTheme.GOLD);
            }
        }
    }

    /** Отображает счётчики в полосах над и под игровым полем. */
    public void renderHud(Graphics2D g, GameSimulation simulation) {
        int leftPanelX = 84;
        int rightPanelX = GamePanel.WIDTH - leftPanelX;
        boolean hardcore = GamePanel.isHardcoreRun();
        int center = GamePanel.WIDTH / 2;
        UiTheme.drawCenteredText(g, "WAVE", center, 18, UiTheme.LABEL_FONT, UiTheme.MUTED);
        int wave = simulation.getWaveNumber();
        UiTheme.drawCenteredText(g, Integer.toString(wave), center, 42,
                wave < 100000 ? UiTheme.VALUE_FONT : UiTheme.SMALL_FONT, UiTheme.CYAN);
        var rival = simulation.rival();
        if (rival != null) {
            UiTheme.drawCenteredText(g, rival.name() + " L" + rival.level(), center, 61, UiTheme.SMALL_FONT, UiTheme.GOLD);
        }
        drawHudPanel(g, leftPanelX, GamePanel.HUD_TOP_HEIGHT / 2, 146, 68);
        drawHudPanel(g, rightPanelX, GamePanel.HUD_TOP_HEIGHT / 2, 146, 68);

        UiTheme.drawCenteredText(g, "LIFE", leftPanelX, 18, UiTheme.LABEL_FONT, UiTheme.MUTED);
        int visibleLives = Math.min(GamePanel.player.getLives(), 6);
        int lifeGroupWidth = visibleLives == 0 ? 0 : (visibleLives - 1) * 16 + 11;
        int lifeStartX = leftPanelX - lifeGroupWidth / 2;
        for (int life = 0; life < visibleLives; life++) {
            int lifeX = lifeStartX + life * 16;
            g.setColor(LIFE_GLOW_COLOR);
            g.fillRoundRect(lifeX - 2, 22, 15, 15, 7, 7);
            g.setColor(LIFE_COLOR);
            g.fillRoundRect(lifeX, 24, 11, 11, 6, 6);
        }
        if (GamePanel.player.getLives() > visibleLives) {
            int extraLivesX = lifeStartX + lifeGroupWidth + 13;
            UiTheme.drawCenteredText(g, "+" + (GamePanel.player.getLives() - visibleLives), extraLivesX, 34,
                    UiTheme.SMALL_FONT, UiTheme.TEXT);
        }

        UiTheme.drawCenteredText(g, "POWERUPS", leftPanelX, 51, UiTheme.LABEL_FONT, UiTheme.MUTED);
        double powerupProgress = GamePanel.player.isPowerMaxed() ? 1.0
                : GamePanel.player.getRequiredPower() <= 0 ? 0.0
                        : GamePanel.player.getPower() / (double) GamePanel.player.getRequiredPower();
        UiTheme.drawProgressBar(g, 20, 57, 128, 9, powerupProgress, UiTheme.CYAN);

        UiTheme.drawCenteredText(g, "SCORE", rightPanelX, 25, UiTheme.LABEL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, Integer.toString(GamePanel.player.getScore()), rightPanelX, 56,
                UiTheme.VALUE_FONT, UiTheme.TEXT);
        int bottomCenterY = GamePanel.HUD_TOP_HEIGHT + GamePanel.HEIGHT + GamePanel.HUD_BOTTOM_HEIGHT / 2;
        drawHudPanel(g, GamePanel.WIDTH / 2, bottomCenterY, GamePanel.WIDTH - 16, 40);
        if (hardcore) drawBottomResources(g, bottomCenterY);

        boolean slowActive = simulation.isSlowDownActive();
        boolean dashActive = simulation.isShiftActive();
        if (slowActive && dashActive) {
            drawStatusBar(g, "SLOW", simulation.getSlowDownTimerDiff(),
                    simulation.getSlowDownLength(), 150, bottomCenterY, UiTheme.BLUE);
            drawStatusBar(g, "DASH", simulation.getShiftDiffTimer(),
                    simulation.getShiftLength(), 250, bottomCenterY, UiTheme.GOLD);
        } else if (slowActive) {
            drawStatusBar(g, "SLOW", simulation.getSlowDownTimerDiff(),
                    simulation.getSlowDownLength(), 200, bottomCenterY, UiTheme.BLUE);
        } else if (dashActive) {
            drawStatusBar(g, "DASH", simulation.getShiftDiffTimer(),
                    simulation.getShiftLength(), 200, bottomCenterY, UiTheme.GOLD);
        }

        int pauseX = GamePanel.WIDTH - 24;
        UiTheme.drawButton(g, "", pauseX, bottomCenterY, PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT,
                pauseButtonHovered, false);
        g.setColor(UiTheme.CYAN);
        g.fillRoundRect(pauseX - 6, bottomCenterY - 7, 4, 14, 3, 3);
        g.fillRoundRect(pauseX + 2, bottomCenterY - 7, 4, 14, 3, 3);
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

    /** Симметрично размещает запас патронов слева и броню справа в нижней панели. */
    private static void drawBottomResources(Graphics2D g, int centerY) {
        int leftCenterX = 80;
        int rightCenterX = GamePanel.WIDTH - leftCenterX;
        UiTheme.drawCenteredText(g, "AMMO", leftCenterX, centerY - 6,
                UiTheme.LABEL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, Integer.toString(GamePanel.player.getAmmo()), leftCenterX,
                centerY + 13, AMMO_FONT, UiTheme.CYAN);
        UiTheme.drawCenteredText(g, "ARMOR", rightCenterX, centerY - 6,
                UiTheme.LABEL_FONT, UiTheme.MUTED);
        int segmentWidth = 8;
        int segmentGap = 4;
        int totalWidth = GameMode.HARDCORE.getMaxArmor() * segmentWidth
                + (GameMode.HARDCORE.getMaxArmor() - 1) * segmentGap;
        int startX = rightCenterX - totalWidth / 2;
        for (int armor = 0; armor < GameMode.HARDCORE.getMaxArmor(); armor++) {
            g.setColor(armor < GamePanel.player.getArmor() ? UiTheme.GOLD : EMPTY_ARMOR_COLOR);
            g.fillRoundRect(startX + armor * (segmentWidth + segmentGap), centerY + 7,
                    segmentWidth, 8, 3, 3);
        }
    }

    /** Рисует короткий индикатор активного эффекта с компактной подписью. */
    private static void drawStatusBar(Graphics2D g, String label, long elapsed, long duration,
            int centerX, int bottomCenterY, Color accent) {
        UiTheme.drawCenteredText(g, label, centerX, bottomCenterY - 2, UiTheme.LABEL_FONT, accent);
        double progress = duration <= 0L ? 0.0 : 1.0 - elapsed / (double) duration;
        UiTheme.drawProgressBar(g, centerX - 34, bottomCenterY + 5, 68, 8, progress, accent);
    }

    private static Color[] createWaveColors() {
        Color[] colors = new Color[256];
        for (int alpha = 0; alpha < colors.length; alpha++) {
            colors[alpha] = new Color(UiTheme.CYAN.getRed(), UiTheme.CYAN.getGreen(), UiTheme.CYAN.getBlue(), alpha);
        }
        return colors;
    }
}
