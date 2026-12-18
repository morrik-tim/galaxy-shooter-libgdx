package com.mrtgames.core.main;

import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.screens.menu.RestartPrompt;
import com.mrtgames.core.simulation.CombatClock;
import com.mrtgames.core.simulation.GameSimulation;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

import static com.mrtgames.core.main.GamePanel.*;

/** Буфер Java2D и композиция кадра. Все изменения игрового состояния выполняются до отрисовки. */
final class GameFrame {
    private BufferedImage image;
    private Graphics2D g;
    private AffineTransform baseTransform;
    private AffineTransform fieldTransform;
    /** Экранная вспышка и сдвиг короче красного состояния корабля. */
    private static final long DAMAGE_SCREEN_EFFECT_DURATION_NANOS = 1_000_000_000L;
    private static final double DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 45_000_000.0;
    private static final double DAMAGE_SCREEN_SHAKE_AMPLITUDE = 2.0;
    private float damageFlash;
    private int shakeX, shakeY;

    int shakeX() { return shakeX; }
    int shakeY() { return shakeY; }

    BufferedImage image() { return image; }

    /** Пересоздаёт только графику при смене размера окна, сохраняя состояние забега. */
    void resize(int width, int height) {
        if (g != null) g.dispose();
        this.image = new BufferedImage(width, height,
                BufferedImage.TYPE_INT_ARGB_PRE);
        this.g = this.image.createGraphics();
        boolean playing = states == STATES.PLAY;
        this.g.scale(width / (double) (playing ? fieldWidth() : WIDTH),
                height / (double) (playing ? frameHeight() : HEIGHT));
        this.baseTransform = this.g.getTransform();
        this.fieldTransform = new AffineTransform(this.baseTransform);
        if (playing) this.fieldTransform.translate(0, hudTop());
        this.g.setTransform(this.fieldTransform);
        this.g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        this.g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        this.g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        // Плавно уменьшает изображения высокого разрешения до игрового размера спрайта.
        this.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    void draw(GameRenderer renderer, GameSimulation simulation) {
        boolean playing = states == STATES.PLAY;
        long damageEffectElapsed = this.getDamageEffectElapsedNanos();
        boolean damageEffectActive = states == STATES.PLAY && damageEffectElapsed >= 0L
                && damageEffectElapsed < DAMAGE_SCREEN_EFFECT_DURATION_NANOS;
        this.g.setTransform(this.baseTransform);
        this.g.setComposite(java.awt.AlphaComposite.Clear);
        this.g.fillRect(0, 0, playing ? fieldWidth() : WIDTH, playing ? frameHeight() : HEIGHT);
        this.g.setComposite(java.awt.AlphaComposite.SrcOver);
        if (playing) {
            renderer.renderHudBackdrop(this.g);
            this.g.clipRect(0, hudTop(), fieldWidth(), HEIGHT);
        }
        shakeX = shakeY = 0;
        if (damageEffectActive) {
            this.beginDamageScreenEffect(damageEffectElapsed);
        } else {
            this.g.setTransform(this.fieldTransform);
        }

        switch (states) {
            case MENUDEF -> mainMenu.draw(g);
            case CONFIRM_RESTART -> RestartPrompt.draw(g);
            case MENU -> menu.draw(g);
            case REPORT -> shipReport.draw(g);
            case EVOLUTION -> evolutionMenu.draw(g);
            case GAMEOVER -> gameOver.draw(g);
            case PLAY -> renderer.render(g, simulation);
        }

        damageFlash = damageEffectActive
                ? (75f / 255f) * (1f - (float) damageEffectElapsed / DAMAGE_SCREEN_EFFECT_DURATION_NANOS)
                : 0f;
        this.g.setTransform(this.baseTransform);
        this.g.setClip(null);
        if (playing) renderer.renderHud(this.g, simulation);
    }

    /** Возвращает время с момента получения урона, пока корабль ещё находится в защите. */
    private long getDamageEffectElapsedNanos() {
        if (player == null || player.isVulnerable()) return -1L;
        return Math.max(0L, CombatClock.nanos() - player.getRecoveryStartedAtNanos());
    }

    /** Трясёт только игровое поле, оставляя внешний космический фон и HUD неподвижными. */
    private void beginDamageScreenEffect(long elapsedNanos) {
        this.g.setTransform(this.fieldTransform);

        double progress = elapsedNanos / (double) DAMAGE_SCREEN_EFFECT_DURATION_NANOS;
        double fade = Math.max(0.0, 1.0 - progress);
        double phase = elapsedNanos * DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED;
        shakeX = (int) Math.round(Math.sin(phase) * DAMAGE_SCREEN_SHAKE_AMPLITUDE * fade);
        shakeY = (int) Math.round(Math.cos(phase * 1.25) * DAMAGE_SCREEN_SHAKE_AMPLITUDE * fade);
        this.g.translate(shakeX, shakeY);
    }

    float damageFlash() { return damageFlash; }

    void dispose() {
        if (this.g != null) {
            this.g.dispose();
            this.g = null;
        }
    }
}
