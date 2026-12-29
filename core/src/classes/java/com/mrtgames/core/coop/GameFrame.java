package com.mrtgames.core.coop;

import com.mrtgames.core.rendering.GameRenderer;
import com.mrtgames.core.screens.menu.RestartPrompt;
import com.mrtgames.core.simulation.GameSimulation;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.image.BufferedImage;

import static com.mrtgames.core.coop.GamePanel.*;

/** Композиция слоёв боя и интерфейса. Все изменения игрового состояния выполняются до отрисовки. */
final class GameFrame {
    // Только метрики и масштаб для выбора детализации спрайтов, без пиксельного буфера окна.
    private final Graphics2D metrics = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
    private UiCanvas ui;
    /** Экранная вспышка и сдвиг короче красного состояния корабля. */
    private static final long DAMAGE_SCREEN_EFFECT_DURATION_NANOS = 1_000_000_000L;
    private static final double DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED = 2.0 * Math.PI / 45_000_000.0;
    private static final double DAMAGE_SCREEN_SHAKE_AMPLITUDE = 2.0;
    static final class Impact {
        int x,y;
        float flash;

        void update(long elapsed) {
            x=y=0;
            flash=0;
            if (elapsed<0 || elapsed>=DAMAGE_SCREEN_EFFECT_DURATION_NANOS) return;
            double fade=1.0-elapsed/(double)DAMAGE_SCREEN_EFFECT_DURATION_NANOS;
            double phase=elapsed*DAMAGE_SCREEN_SHAKE_ANGULAR_SPEED;
            x=(int)Math.round(Math.sin(phase)*DAMAGE_SCREEN_SHAKE_AMPLITUDE*fade);
            y=(int)Math.round(Math.cos(phase*1.25)*DAMAGE_SCREEN_SHAKE_AMPLITUDE*fade);
            flash=(float)(75.0/255*fade);
        }
    }

    private final Impact impact=new Impact();
    int shakeX() { return impact.x; }
    int shakeY() { return impact.y; }

    void resize(int width, int height) {
        configureMetrics(metrics,width/(double)fieldWidth(),height/(double)frameHeight());
    }

    static void configureMetrics(Graphics2D metrics,double sx,double sy) {
        metrics.setTransform(java.awt.geom.AffineTransform.getScaleInstance(sx,sy));
        metrics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        metrics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        metrics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    }

    void prepare(GameRenderer renderer, GameSimulation simulation) {
        impact.update(states==STATES.PLAY && player!=null ? player.hitElapsedNanos() : -1L);
        if (states!=STATES.PLAY) return;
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
                beginArena(g,renderer,impact,hudTop(),hudBottom());
                renderer.renderLabels(g,simulation);
                endArena(g,impact,hudTop());
                renderer.renderHud(g,simulation);
            }
        }
    }

    static void beginArena(UiCanvas g,GameRenderer renderer,Impact impact,int top,int bottom) {
        renderer.renderHudBackdrop(g,top,bottom);
        g.translate(impact.x,top+impact.y);
    }

    static void endArena(UiCanvas g,Impact impact,int top) {
        g.translate(-impact.x,-top-impact.y);
    }

    void drawHeadless(GameRenderer renderer, GameSimulation simulation) {
        if (ui==null) ui=new UiCanvas(null);
        ui.begin(1);
        prepare(renderer,simulation);
        draw(renderer,simulation,ui);
    }

    float damageFlash() { return impact.flash; }

    void dispose() {
        metrics.dispose();
        if (ui!=null) ui.dispose();
    }
}
