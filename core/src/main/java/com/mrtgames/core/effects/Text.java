package com.mrtgames.core.effects;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

/** Всплывающая надпись у объекта; живёт заданное число миллисекунд. */
public class Text {
    private double x;
    private double y;
    private long time;
    private String s;
    private long start;

    public Text(double x, double y, long time, String s) {
        this.x = x;
        this.y = y;
        this.time = time;
        this.s = s;
        this.start = System.nanoTime();
    }

    /** Проверяет, истекло ли время показа надписи. */
    public boolean update() {
        long elapsed = (System.nanoTime() - this.start) / 1000000L;
        return elapsed > this.time;
    }

    public void draw(Graphics2D g) {
        g.setFont(new Font("SF UI com.mrtGames.classes.Text", 0, 10));
        long elapsed = (System.nanoTime() - this.start) / 1000000L;
        int alpha = 255;
        g.setColor(new Color(255, 255, 255, alpha));
        int length = (int)g.getFontMetrics().getStringBounds(this.s, g).getWidth();
        g.drawString(this.s, (int)(this.x - (double)(length / 2)), (int)this.y - 12);
    }
}
