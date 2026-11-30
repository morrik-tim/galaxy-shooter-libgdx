package com.mrtgames.core.screens;

import com.mrtgames.core.score.Records;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

/** Экран паузы: позволяет продолжить игру, начать заново или выйти. */
public class Menu {
    private int buttonWidth = 270;
    private int buttonHeight = 50;
    private Color color = Color.WHITE.darker();
    private int transparency = 0;
    private int transparency2 = 0;
    private int transparency3 = 0;

    /** Обрабатывает кнопки паузы, включая очистку игрового состояния при перезапуске. */
    public void update() {
        if (GamePanel.enter) {
            this.transparency = 60;
        } else if (GamePanel.res) {
            this.transparency2 = 60;
        } else if (GamePanel.bksp) {
            this.transparency3 = 60;
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 - 80 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2 - 80) {
            this.transparency = 60;
            if (GamePanel.leftMouse) {
                GamePanel.states = GamePanel.STATES.PLAY;
            }
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2) {
            this.transparency2 = 60;
            if (GamePanel.leftMouse) {
                GamePanel.bullets.clear();
                GamePanel.explosions.clear();
                GamePanel.texts.clear();
                GamePanel.powerUps.clear();
                GamePanel.enemies.clear();
                GamePanel.player.setPowerLevel();
                GamePanel.player.setPower();
                GamePanel.player.setRequiredPower();
                GamePanel.setWaveStartTimer();
                GamePanel.setWaveStartTimerDiff();
                GamePanel.setWaveStart();
                GamePanel.setWaveNumber();
                GamePanel.player.setScore();
                GamePanel.player.setX();
                GamePanel.player.setY();
                GamePanel.player.setLives();
                GamePanel.states = GamePanel.STATES.PLAY;
            }
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2 + 90) {
            this.transparency3 = 60;
            if (GamePanel.leftMouse) {
                Gdx.app.exit();
            }
        } else {
            this.transparency = 0;
            this.transparency2 = 0;
            this.transparency3 = 0;
        }
    }

    /** Показывает счёт, номер волны и доступные действия. */
    public void draw(Graphics2D g) {
        g.setColor(Color.WHITE);
        g.setFont(new Font("SF UI Text", 0, 24));
        String s = "Galaxy Shooter 1.0.0";
        int length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 280);
        s = "-  R E C O R D  " + Records.getBestScore() + " -";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 200);
        s = "-  Y O U R E  S C O R E  -";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 250);
        s = "- " + GamePanel.player.getScore() + " -";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 220);
        s = "-  W A V E  N U M B E R  -";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 160);
        s = "- " + GamePanel.getWaveNumber() + " -";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 130);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 - 80, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 - 80, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        s = "-  C O N T I N U E  -";
        g.setColor(this.color);
        long length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (int)((long)(GamePanel.WIDTH / 2) - length2 / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4 - 80);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency2));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        s = "- R E S T A R T  -";
        g.setColor(this.color);
        long length3 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (int)((long)(GamePanel.WIDTH / 2) - length3 / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency3));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        s = "- E X I T  -";
        g.setColor(this.color);
        long length6 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (int)((long)(GamePanel.WIDTH / 2) - length6 / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4 + 90);
    }
}
