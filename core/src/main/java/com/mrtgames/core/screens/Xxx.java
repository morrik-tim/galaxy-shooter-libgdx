package com.mrtgames.core.screens;


import com.mrtgames.core.main.GamePanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Скрытый поздравительный экран, который открывается секретной комбинацией клавиш. */
public class Xxx {
    private int buttonWidth = 270;
    private int buttonHeight = 50;
    private String image;
    private Color color = Color.WHITE.darker();
    private int transparency = 0;
    public BufferedImage img;

    /** Закрывает экран по Enter или нажатию кнопки продолжения и сбрасывает секретный ввод. */
    public void update() {
        if (GamePanel.enter) {
            this.transparency = 60;
            GamePanel.i = false;
            GamePanel.l = false;
            GamePanel.y = false;
            GamePanel.states = GamePanel.STATES.PLAY;
        } else if (GamePanel.mouseX > GamePanel.WIDTH / 2 - this.buttonWidth / 2 && GamePanel.mouseX < GamePanel.WIDTH / 2 + this.buttonWidth / 2 && GamePanel.mouseY > GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 260 && GamePanel.mouseY < GamePanel.HEIGHT / 2 + this.buttonHeight / 2 + 260) {
            this.transparency = 60;
            if (GamePanel.leftMouse) {
                GamePanel.i = false;
                GamePanel.l = false;
                GamePanel.y = false;
                GamePanel.states = GamePanel.STATES.PLAY;
            }
        } else {
            this.transparency = 0;
        }
    }

    public void draw(Graphics2D g) {
        if (this.img == null) {
            try (InputStream input = this.getClass().getResourceAsStream("/com/mrtGames/res/img/Ruslan.png")) {
                if (input != null) this.img = ImageIO.read(input);
            }
            catch (java.io.IOException ignored) {
                // Если фоновое изображение недоступно, остаётся однотонный фон.
            }
        }
        g.setColor(new Color(0, 0, 25));
        g.fillRect(0, 0, GamePanel.WIDTH, GamePanel.HEIGHT);
        g.drawImage((Image)this.img, 0, 0, null);
        g.setColor(Color.MAGENTA);
        g.setFont(new Font("SF UI com.mrtGames.classes.Text", 0, 18));
        String s = "\u0412\u0441\u0435\u043c\u0438 \u043c\u043d\u043e\u0433\u043e\u0443\u0432\u0430\u0436\u0430\u0435\u043c\u044b\u0439, \u0421\u0443\u0441\u043b\u0438\u043a";
        int length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 280);
        s = "\u041e\u0442\u043e \u0432\u0441\u0435\u0439 \u0434\u0443\u0448\u044b \u043f\u043e\u0434\u0440\u0430\u0432\u043b\u044f\u044e \u0442\u044d\u0431\u044f \u0441 \u0434\u043d\u044e\u0445\u043e\u0439!";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 250);
        s = "\u0416\u044b\u043b\u0430\u044e \u0442\u0435\u0431\u0435 \u0432\u0441\u0435\u0433\u043e \u043d\u0430\u0438\u043b\u0443\u0447\u0448\u0435\u0433\u043e!";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 220);
        s = "\u0429\u0430\u0441\u0442\u044c\u044f,";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 190);
        s = "\u0423\u0441\u043f\u0448\u043f\u044d\u0445\u0430 \u0438 \u0432\u0441\u0435\u0433\u043e \u043f\u0440\u043e\u0447\u0435\u0433\u043e-\u043e\u0441\u0442\u0430\u043b\u044c\u043d\u043e\u0433\u043e!";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 160);
        s = "\u041f\u0443\u0441\u0442\u044c \u0432 \u0441\u0442\u0430\u0442\u0443\u0441\u0435 \u0433\u0440\u0443\u0441\u0442\u044c,";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 130);
        s = "\u043d\u043e \u043f\u0443\u0441\u0442\u044c \u0432\u0441\u0435 \u043c\u0435\u0447\u0442\u044b \u0441\u0431\u0443\u0434\u0443\u0442\u044c\u0441\u044f!";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 100);
        s = "\u0422\u0438 \u0430\u0445\u0443\u0435\u043d\u043d\u0438\u0439 \u0411\u0440\u0430\u0442\u042a!";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 70);
        s = "\u0411\u0443\u0434\u042a \u0432\u0441\u0435\u0433\u0434\u0430 \u0442\u0430\u043a\u0438\u043c.";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 40);
        s = "Gfhjq ns gbljh? yj vs dct nt,z k.,bv)))";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 - 10);
        s = "\u0421 \u043d\u0430\u0438\u043b\u0443\u0447\u0448\u0438\u043c\u0438 \u043f\u043e\u0436\u0435\u043b\u0430\u043d\u0438\u044f\u043c\u0438,";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 20);
        s = "\u0442\u0432\u043e\u0439 \u0431\u0440\u0430\u0442\u0438\u0448\u043a\u0430-\u0411\u041e\u0422 @morrik_tim)))";
        length = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (GamePanel.WIDTH - length) / 2, GamePanel.HEIGHT / 2 + 50);
        g.setColor(this.color);
        g.setStroke(new BasicStroke(3.0f));
        g.drawRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 260, this.buttonWidth, this.buttonHeight);
        g.setColor(new Color(255, 255, 255, this.transparency));
        g.fillRect(GamePanel.WIDTH / 2 - this.buttonWidth / 2, GamePanel.HEIGHT / 2 - this.buttonHeight / 2 + 260, this.buttonWidth, this.buttonHeight);
        g.setStroke(new BasicStroke(1.0f));
        g.setColor(Color.WHITE);
        g.setFont(new Font("SF UI com.mrtGames.classes.Text", 0, 24));
        s = "-  C O N T I N U E  -";
        g.setColor(this.color);
        long length2 = (int)g.getFontMetrics().getStringBounds(s, g).getWidth();
        g.drawString(s, (int)((long)(GamePanel.WIDTH / 2) - length2 / 2L), GamePanel.HEIGHT / 2 + this.buttonHeight / 4 + 260);
    }
}
