package com.mrtgames.core.screens;

import com.mrtgames.core.score.Records;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

/** Стартовый экран: показывает рекорд и обрабатывает кнопки начала игры и выхода. */
public class MenuDef {
    private int buttonWidth = 170;
    private int buttonHeight = 48;
    private Color color = Color.WHITE.darker();
    private int transparency = 0;
    private int transparency2 = 0;
    private String a = "-  P L A Y  -";
    private String q = "-  E X I T  -";

    /** Обновляет подсветку кнопок и выполняет действие при нажатии мышью или клавишей. */
    public void update() {
        if (GamePanel.enter) {
            this.transparency = 60;
        } else if (GamePanel.bksp) {
            this.transparency2 = 60;
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2) {
            this.transparency = 60;
            if (GamePanel.leftMouse) {
                GamePanel.states = GamePanel.STATES.PLAY;
            }
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2 + 90) {
            this.transparency2 = 60;
            if (GamePanel.leftMouse) {
                Gdx.app.exit();
            }
        } else {
            this.transparency = 0;
            this.transparency2 = 0;
        }
    }

    /** Рисует заголовок, рекорд и кнопки стартового экрана. */
    public void draw(Graphics2D g) {
        g.setColor(Color.WHITE);
        g.setFont(new Font("SF UI Text", 0, 22));
        String s = "Galaxy Shooter 1.0.0";
        int length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 - 280);
        s = "-  R E C O R D  " + Records.getBestScore() + " -";
        length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 - 250);
        s = "Dev by Marat Timerzyanov";
        length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 + 250);
        s = "Music written by Zarina Nugmanova";
        length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 + 280);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        g.setColor(this.color);
        g.setFont(new Font("SF UI Text", 1, 24));
        long length = (int)g.getFontMetrics().getStringBounds(this.a, g).getWidth();
        g.drawString(this.a, (int)((long)(GamePanel.WIDTH / 2) - length / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency2));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        g.setColor(this.color);
        g.setFont(new Font("SF UI Text", 1, 24));
        long length3 = (int)g.getFontMetrics().getStringBounds(this.q, g).getWidth();
        g.drawString(this.q, (int)((long)(GamePanel.WIDTH / 2) - length3 / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4 + 90);
    }
}
