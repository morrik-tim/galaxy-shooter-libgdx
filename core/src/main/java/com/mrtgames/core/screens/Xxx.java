package com.mrtgames.core.screens;


import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.main.GamePanel;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

/** Скрытый поздравительный экран, который открывается секретной комбинацией клавиш. */
public class Xxx {
    private final int buttonWidth = 270;
    private final int buttonHeight = 50;
    private boolean hovered;
    private static final String[] GREETING = {
        "Всеми многоуважаемый, Суслик",
        "Ото всей душы подравляю тэбя с днюхой!",
        "Жылаю тебе всего наилучшего!",
        "Щастья,",
        "Успшпэха и всего прочего-остального!",
        "Пусть в статусе грусть,",
        "но пусть все мечты сбудуться!",
        "Ти ахуенний БратЪ!",
        "БудЪ всегда таким.",
        "Gfhjq ns gbljh? yj vs dct nt,z k.,bv)))",
        "С наилучшими пожеланиями,",
        "твой братишка-БОТ @morrik_tim)))",
        "-  C O N T I N U E  -"
    };
    public BufferedImage img;

    /** Закрывает экран по Enter или нажатию кнопки продолжения и сбрасывает секретный ввод. */
    public void update() {
        hovered = UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, GamePanel.WIDTH / 2,
                GamePanel.HEIGHT / 2 + 260, buttonWidth, buttonHeight);
        if (GamePanel.enter || (hovered && GamePanel.leftMouse)) {
            GamePanel.i = GamePanel.l = GamePanel.y = false;
            GamePanel.states = GamePanel.STATES.PLAY;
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
        int center = GamePanel.WIDTH / 2;
        UiTheme.drawPanel(g, center, 190, GamePanel.WIDTH - 16, 368);
        // Системный шрифт гарантирует кириллицу для оригинального поздравления.
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 16);
        for (int i = 0; i < GREETING.length; i++) {
            UiTheme.drawCenteredText(g, GREETING[i], center, 30 + 28 * i, font, UiTheme.TEXT);
        }
        UiTheme.drawButton(g, "CONTINUE", center, GamePanel.HEIGHT / 2 + 260,
                buttonWidth, buttonHeight, hovered, true);
    }
}
