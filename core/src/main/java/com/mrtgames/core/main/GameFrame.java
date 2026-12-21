package com.mrtgames.core.main;

import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.screens.menu.RestartPrompt;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.simulation.GameSimulation;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.image.BufferedImage;

import static com.mrtgames.core.main.GamePanel.*;

/** Композиция слоёв боя и интерфейса. Все изменения игрового состояния выполняются до отрисовки. */
final class GameFrame {
    // Только метрики и масштаб для выбора детализации спрайтов, без пиксельного буфера окна.
    private final Graphics2D metrics = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
    private UiCanvas ui;
    /** Экранная вспышка и сдвиг короче красного состояния корабля. */
    private static final long DAMAGE_SCREEN_EFFECT_DURATION_NANOS = 1_000_000_000L;
    private static final double DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 45_000_000.0;
    private static final double DAMAGE_SCREEN_SHAKE_AMPLITUDE = 2.0;
    private float damageFlash;
    private int shakeX, shakeY;

    int shakeX() { return shakeX; }
    int shakeY() { return shakeY; }

    void resize(int width, int height) {
        metrics.setTransform(java.awt.geom.AffineTransform.getScaleInstance(width/(double)fieldWidth(),height/(double)frameHeight()));
        metrics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        metrics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        metrics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    }

    void prepare(GameRenderer renderer, GameSimulation simulation) {
        long elapsed = getDamageEffectElapsedNanos();
        shakeX = shakeY = 0;
        damageFlash = 0;
        if (states != STATES.PLAY) return;
        if (elapsed >= 0 && elapsed < DAMAGE_SCREEN_EFFECT_DURATION_NANOS) {
            beginDamageScreenEffect(elapsed);
            damageFlash = (75f / 255f) * (1f - (float) elapsed / DAMAGE_SCREEN_EFFECT_DURATION_NANOS);
        }
        renderer.render(metrics,simulation);
    }

    void draw(GameRenderer renderer, GameSimulation simulation, UiCanvas g) {
        switch (states) {
            case MENUDEF -> mainMenu.draw(g);
            case CONFIRM_RESTART -> RestartPrompt.draw(g);
            case MENU -> menu.draw(g);
            case REPORT -> shipReport.draw(g);
            case PARTS -> partsMenu.draw(g);
            case EVOLUTION -> evolutionMenu.draw(g);
            case GAMEOVER -> gameOver.draw(g);
            case PLAY -> {
                renderer.renderHudBackdrop(g);
                g.translate(shakeX,hudTop()+shakeY);
                renderer.renderLabels(g,simulation);
                g.translate(-shakeX,-hudTop()-shakeY);
                renderer.renderHud(g,simulation);
            }
        }
    }

    void drawHeadless(GameRenderer renderer, GameSimulation simulation) {
        if (ui==null) ui=new UiCanvas(null);
        ui.begin(1);
        prepare(renderer,simulation);
        draw(renderer,simulation,ui);
    }

    /** Возвращает время с момента получения урона, пока корабль ещё находится в защите. */
    private long getDamageEffectElapsedNanos() {
        if (player == null || player.isVulnerable()) return -1L;
        return Math.max(0L, CombatClock.nanos() - player.getRecoveryStartedAtNanos());
    }

    /** Трясёт только игровое поле, оставляя внешний космический фон и HUD неподвижными. */
    private void beginDamageScreenEffect(long elapsedNanos) {

        double progress = elapsedNanos / (double) DAMAGE_SCREEN_EFFECT_DURATION_NANOS;
        double fade = Math.max(0.0, 1.0 - progress);
        double phase = elapsedNanos * DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED;
        shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SCREEN_SHAKE_AMPLITUDE * fade);
        shakeY = (int) Math.round(Math.cos(phase * 1.25) * DAMAGE_SCREEN_SHAKE_AMPLITUDE * fade);
    }

    float damageFlash() { return damageFlash; }

    void dispose() {
        metrics.dispose();
        if (ui!=null) ui.dispose();
    }
}
