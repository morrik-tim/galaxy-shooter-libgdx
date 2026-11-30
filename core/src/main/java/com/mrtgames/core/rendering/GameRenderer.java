package com.mrtgames.core.rendering;

import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.simulation.GameSimulation;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.io.IOException;
import java.net.URL;

/** Рисует игровое поле, эффекты и интерфейс в буфер Java2D для последующей передачи в LibGDX. */
public final class GameRenderer {
    private static final Color BACKGROUND_COLOR = new Color(0, 0, 25);
    private static final Color SPACE_DARK_OVERLAY = new Color(0, 0, 25, 60);
    private static final Color SLOW_OVERLAY_COLOR = new Color(255, 255, 255, 30);
    private static final Color PINK_DARK_COLOR = Color.PINK.darker();
    private static final Color CYAN_DARK_COLOR = Color.CYAN.darker();
    private static final Color PAUSE_BUTTON_COLOR = Color.WHITE.darker();
    private static final Color[] WHITE_ALPHA_COLORS = createWhiteAlphaColors();
    private static final Font WAVE_FONT = new Font("SF UI Text", Font.PLAIN, 24);
    private static final Font SCORE_FONT = new Font("SF UI Text", Font.PLAIN, 14);
    private static final BasicStroke OUTLINE_STROKE = new BasicStroke(3.0f);
    private static final BasicStroke DETAIL_STROKE = new BasicStroke(2.0f);
    private static final BasicStroke NORMAL_STROKE = new BasicStroke(1.0f);
    private static final int PAUSE_BUTTON_WIDTH = 24;
    private static final int PAUSE_BUTTON_HEIGHT = 24;
    private static final int STARFIELD_IMAGE_WIDTH = 400;
    private static final int STARFIELD_IMAGE_HEIGHT = 600;

    private final AnimatedGifBackground starfieldImage;
    private final long starfieldStartNanos = System.nanoTime();
    private int pauseButtonAlpha;

    public GameRenderer() {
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
        double scale = Math.max(
                (double) GamePanel.WIDTH / STARFIELD_IMAGE_WIDTH,
                (double) GamePanel.HEIGHT / STARFIELD_IMAGE_HEIGHT);
        int drawWidth = (int) Math.ceil(STARFIELD_IMAGE_WIDTH * scale);
        int drawHeight = (int) Math.ceil(STARFIELD_IMAGE_HEIGHT * scale);
        int drawX = (GamePanel.WIDTH - drawWidth) / 2;
        int drawY = (GamePanel.HEIGHT - drawHeight) / 2;
        starfieldImage.draw(g, drawX, drawY, drawWidth, drawHeight, System.nanoTime() - starfieldStartNanos);
        g.setColor(SPACE_DARK_OVERLAY);
        g.fillRect(0, 0, GamePanel.WIDTH, GamePanel.HEIGHT);
    }

    /** Подсвечивает кнопку паузы и переводит игру в меню при нажатии на неё. */
    public void updatePauseButton(int mouseX, int mouseY, boolean leftMouse) {
        boolean hovering = mouseX > GamePanel.WIDTH - 15 - PAUSE_BUTTON_WIDTH / 2
                && mouseX < GamePanel.WIDTH - 15 + PAUSE_BUTTON_WIDTH / 2
                && mouseY > GamePanel.HEIGHT - 15 - PAUSE_BUTTON_HEIGHT / 2
                && mouseY < GamePanel.HEIGHT - 15 + PAUSE_BUTTON_HEIGHT / 2;
        pauseButtonAlpha = hovering ? 60 : 0;
        if (hovering && leftMouse) GamePanel.states = GamePanel.STATES.MENU;
    }

    /** Рисует кадр в порядке слоёв: объекты, эффекты и затем верхнюю панель интерфейса. */
    public void render(Graphics2D g, GameSimulation simulation) {
        renderWorld(g);
        renderEffectsAndPower(g, simulation);
        renderHud(g, simulation);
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
        for (i = 0; i < GamePanel.player.getLives(); ++i) {
            g.setColor(Color.PINK);
            g.fillRect(20 + 20 * i, 20, 8, 8);
            g.setStroke(OUTLINE_STROKE);
            g.setColor(PINK_DARK_COLOR);
            g.drawRect(20 + 20 * i, 20, 8, 8);
            g.setStroke(NORMAL_STROKE);
        }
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
        for (i = 0; i < GamePanel.texts.size(); ++i) {
            GamePanel.texts.get(i).draw(g);
        }
        if (simulation.getWaveStartTimer() != 0L) {
            g.setFont(WAVE_FONT);
            String s = "-  W A V E   " + simulation.getWaveNumber() + "  -";
            int length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
            int alpha = (int)(225.0 * Math.sin(3.14 * (double)simulation.getWaveStartTimerDiff() / (double)simulation.getWaveDelay()));
            alpha = Math.max(0, Math.min(255, alpha));
            g.setColor(WHITE_ALPHA_COLORS[alpha]);
            g.drawString(s, GamePanel.WIDTH / 2 - length / 2, GamePanel.HEIGHT / 2);
        }
        g.setColor(Color.CYAN);
        g.fillRect(20, 40, GamePanel.player.getPower() * 8, 8);
        g.setColor(CYAN_DARK_COLOR);
        g.setStroke(DETAIL_STROKE);
        for (int i2 = 0; i2 < GamePanel.player.getRequiredPower(); ++i2) {
            g.drawRect(20 + 8 * i2, 40, 8, 8);
        }
        g.setStroke(NORMAL_STROKE);
    }

    /** Отображает счётчики таймеров и кнопку паузы поверх игрового поля. */
    private void renderHud(Graphics2D g, GameSimulation simulation) {
        g.setColor(Color.WHITE);
        g.setFont(SCORE_FONT);
        String s = "-  S C O R E  -";
        g.drawString(s, GamePanel.WIDTH - 110, 30);
        s = "- " + GamePanel.player.getScore() + " -";
        g.drawString(s, GamePanel.WIDTH - 78, 60);
        if (simulation.isSlowDownActive()) {
            g.setColor(Color.WHITE);
            g.drawRect(20, 60, 100, 8);
            g.fillRect(20, 60, (int)(100.0 - 100.0 * (double)simulation.getSlowDownTimerDiff() / (double)simulation.getSlowDownLength()), 8);
        }
        if (simulation.isShiftActive()) {
            g.setColor(Color.WHITE);
            g.drawRect(20, 90, 100, 8);
            g.fillRect(20, 90, (int)(100.0 - 100.0 * (double)simulation.getShiftDiffTimer() / (double)simulation.getShiftLength()), 8);
        }
        g.setColor(PAUSE_BUTTON_COLOR);
        g.setStroke(OUTLINE_STROKE);
        g.drawRect(GamePanel.WIDTH - 30, GamePanel.HEIGHT - 30, PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT);
        g.setColor(WHITE_ALPHA_COLORS[pauseButtonAlpha]);
        g.fillRect(GamePanel.WIDTH - 30, GamePanel.HEIGHT - 30, PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT);
        g.setStroke(NORMAL_STROKE);
        s = " || ";
        g.setColor(PAUSE_BUTTON_COLOR);
        g.drawString(s, GamePanel.WIDTH - 26, GamePanel.HEIGHT - 14);
    }

    /** Заранее создаёт все уровни прозрачности белого, чтобы не создавать цвет каждый кадр. */
    private static Color[] createWhiteAlphaColors() {
        Color[] colors = new Color[256];
        for (int alpha = 0; alpha < colors.length; alpha++) {
            colors[alpha] = new Color(255, 255, 255, alpha);
        }
        return colors;
    }
}
