package com.mrtgames.core.rendering;

import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.ui.UiTheme;
import java.awt.Color;
import java.awt.Graphics2D;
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
    private static final Color[] WAVE_COLORS = createWaveColors();
    private static final java.awt.Font AMMO_FONT = UiTheme.VALUE_FONT.deriveFont(18f);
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
    private boolean pauseButtonHovered;

    public GameRenderer() {
        double scale = Math.max(
                (double) GamePanel.WIDTH / STARFIELD_IMAGE_WIDTH,
                (double) GamePanel.HEIGHT / STARFIELD_IMAGE_HEIGHT);
        this.starfieldDrawWidth = (int) Math.ceil(STARFIELD_IMAGE_WIDTH * scale);
        this.starfieldDrawHeight = (int) Math.ceil(STARFIELD_IMAGE_HEIGHT * scale);
        this.starfieldDrawX = (GamePanel.WIDTH - this.starfieldDrawWidth) / 2;
        this.starfieldDrawY = (GamePanel.HEIGHT - this.starfieldDrawHeight) / 2;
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
            UiTheme.drawPanel(g, GamePanel.WIDTH / 2, GamePanel.HEIGHT / 2, 230, 64);
            Color waveColor = WAVE_COLORS[alpha];
            UiTheme.drawCenteredText(g, "WAVE  " + simulation.getWaveNumber(), GamePanel.WIDTH / 2,
                    GamePanel.HEIGHT / 2 + 8, UiTheme.VALUE_FONT, waveColor);
        }
    }

    /** Отображает счётчики в полосах над и под игровым полем. */
    public void renderHud(Graphics2D g, GameSimulation simulation) {
        int leftPanelX = 84;
        int rightPanelX = GamePanel.WIDTH - 78;
        boolean hardcore = GamePanel.isHardcoreRun();
        UiTheme.drawPanel(g, leftPanelX, GamePanel.HUD_TOP_HEIGHT / 2, 146, 68);
        UiTheme.drawPanel(g, rightPanelX, GamePanel.HUD_TOP_HEIGHT / 2, 146, 68);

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

        if (hardcore) {
            UiTheme.drawCenteredText(g, "SCORE", rightPanelX, 16, UiTheme.LABEL_FONT, UiTheme.MUTED);
            UiTheme.drawCenteredText(g, Integer.toString(GamePanel.player.getScore()), rightPanelX, 39,
                    UiTheme.VALUE_FONT, UiTheme.TEXT);
            UiTheme.drawCenteredText(g, "AMMO", rightPanelX - 28, 57, UiTheme.LABEL_FONT, UiTheme.MUTED);
            UiTheme.drawCenteredText(g, Integer.toString(GamePanel.player.getAmmo()), rightPanelX + 28, 66,
                    AMMO_FONT, UiTheme.CYAN);
        } else {
            UiTheme.drawCenteredText(g, "SCORE", rightPanelX, 25, UiTheme.LABEL_FONT, UiTheme.MUTED);
            UiTheme.drawCenteredText(g, Integer.toString(GamePanel.player.getScore()), rightPanelX, 56,
                    UiTheme.VALUE_FONT, UiTheme.TEXT);
        }
        int bottomCenterY = GamePanel.HUD_TOP_HEIGHT + GamePanel.HEIGHT + GamePanel.HUD_BOTTOM_HEIGHT / 2;
        UiTheme.drawPanel(g, GamePanel.WIDTH / 2, bottomCenterY, GamePanel.WIDTH - 16, 40);
        if (hardcore) drawArmor(g, bottomCenterY);

        boolean slowActive = simulation.isSlowDownActive();
        boolean dashActive = simulation.isShiftActive();
        if (slowActive && dashActive) {
            drawStatusBar(g, "SLOW", simulation.getSlowDownTimerDiff(),
                    simulation.getSlowDownLength(), 112, bottomCenterY, UiTheme.BLUE);
            drawStatusBar(g, "DASH", simulation.getShiftDiffTimer(),
                    simulation.getShiftLength(), 224, bottomCenterY, UiTheme.GOLD);
        } else if (slowActive) {
            drawStatusBar(g, "SLOW", simulation.getSlowDownTimerDiff(),
                    simulation.getSlowDownLength(), 148, bottomCenterY, UiTheme.BLUE);
        } else if (dashActive) {
            drawStatusBar(g, "DASH", simulation.getShiftDiffTimer(),
                    simulation.getShiftLength(), 148, bottomCenterY, UiTheme.GOLD);
        }

        int pauseX = GamePanel.WIDTH - 24;
        int pauseY = bottomCenterY;
        UiTheme.drawButton(g, "", pauseX, pauseY, PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT,
                pauseButtonHovered, false);
        g.setColor(UiTheme.CYAN);
        g.fillRoundRect(pauseX - 6, pauseY - 7, 4, 14, 3, 3);
        g.fillRoundRect(pauseX + 2, pauseY - 7, 4, 14, 3, 3);
    }

    /** Показывает запас брони слева в нижней панели только в хардкорном режиме. */
    private static void drawArmor(Graphics2D g, int bottomCenterY) {
        UiTheme.drawCenteredText(g, "ARMOR", 31, bottomCenterY + 5, UiTheme.LABEL_FONT, UiTheme.MUTED);
        for (int armor = 0; armor < GameMode.HARDCORE.getMaxArmor(); armor++) {
            g.setColor(armor < GamePanel.player.getArmor() ? UiTheme.GOLD : EMPTY_ARMOR_COLOR);
            g.fillRoundRect(57 + armor * 13, bottomCenterY - 6, 9, 12, 3, 3);
        }
    }

    /** Рисует короткий индикатор активного эффекта с компактной подписью. */
    private static void drawStatusBar(Graphics2D g, String label, long elapsed, long duration,
            int x, int bottomCenterY, Color accent) {
        UiTheme.drawCenteredText(g, label, x + 16, bottomCenterY + 5, UiTheme.LABEL_FONT, accent);
        double progress = duration <= 0L ? 0.0 : 1.0 - elapsed / (double) duration;
        UiTheme.drawProgressBar(g, x + 34, bottomCenterY - 5, 68, 10, progress, accent);
    }

    private static Color[] createWaveColors() {
        Color[] colors = new Color[256];
        for (int alpha = 0; alpha < colors.length; alpha++) {
            colors[alpha] = new Color(UiTheme.CYAN.getRed(), UiTheme.CYAN.getGreen(), UiTheme.CYAN.getBlue(), alpha);
        }
        return colors;
    }
}
