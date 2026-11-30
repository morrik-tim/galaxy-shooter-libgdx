package com.mrtgames.core.screens;

import com.mrtgames.core.score.Records;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

/** Финальный экран после прохождения всех волн, с итоговым счётом и рекордом. */
public class GameEnd {
    private int buttonWidth = 270;
    private int buttonHeight = 50;
    private Color color = Color.WHITE.darker();
    private int transparency = 0;
    private int transparency2 = 0;
    private int transparency3 = 0;

    /** Обрабатывает перезапуск и выход с финального экрана. */
    public void update() {
        if (GamePanel.enter) {
            this.transparency = 60;
        } else if (GamePanel.res) {
            this.transparency2 = 60;
        } else if (GamePanel.bksp) {
            this.transparency3 = 60;
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 90 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2 + 90) {
            this.transparency3 = 60;
            if (GamePanel.leftMouse) {
                Gdx.app.exit();
            }
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 - 5 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2 - 10) {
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
        } else {
            this.transparency = 0;
            this.transparency2 = 0;
            this.transparency3 = 0;
        }
    }

    /** Рисует поздравление, результаты и кнопки. */
    public void draw(Graphics2D g) {
        g.setColor(Color.WHITE);
        g.setFont(new Font("SF UI Text", 0, 24));
        String s = "-  T H E  E N D  -";
        int length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 - 90);
        s = "-  R E C O R D  " + Records.getBestScore() + " -";
        length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 - 230);
        s = "-  T O T A L  S C O R E  " + GamePanel.player.getScore() + " -";
        length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length2) / 2, GamePanel.HEIGHT / 2 - 250);
        g.setFont(new Font("SF UI Text", 0, 22));
        s = "Thanks for playing!";
        int length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 190);
        s = "Galaxy Shooter 1.0.0";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 220);
        s = "Dev by Marat Timerzyanov";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 250);
        s = "Music written by Zarina Nugmanova";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 280);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 - 10, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency2));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 - 10, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        s = "- R E S T A R T  -";
        g.setColor(this.color);
        long length3 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (int)((long)(GamePanel.WIDTH / 2) - length3 / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4 - 10);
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
