package com.mrtgames.core.effects;

import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.simulation.CombatClock;

import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.util.ColorPalette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Stroke;

/** Цветная всплывающая карточка с сообщением о подобранном бонусе. */
public final class Text {
    private static final int EDGE_PADDING = 8;
    private static final int POP_FONT_STEPS = 16;
    private static final Font[] POP_FONTS = createPopFonts();
    private static final BasicStroke OUTLINE_STROKE = new BasicStroke(1.3f);
    private static final Color SHADOW_COLOR = Color.BLACK;
    private static final Color CARD_COLOR = new Color(5, 15, 33);

    private double x;
    private final double y;
    private final long durationMillis;
    private final String message;
    private final Color color;
    private final Color brightColor;
    private final long startedAtNanos;

    public Text(double x, double y, long durationMillis, String message, Color color) {
        this.x = x;
        this.y = y;
        this.durationMillis = Math.max(1L, durationMillis);
        this.message = message;
        this.color = color;
        this.brightColor = color.brighter();
        this.startedAtNanos = CombatClock.nanos();
    }

    /** Проверяет, истекло ли время показа сообщения. */
    public boolean update() {
        return elapsedMillis() >= durationMillis;
    }

    /** Плавно поднимает и затухает подпись в цвете подобранного бонуса. */
    public void draw(Graphics2D g) {
        long elapsed = elapsedMillis();
        if (elapsed >= durationMillis) return;

        float progress = Math.min(1.0f, elapsed / (float) durationMillis);
        float fadeIn = Math.min(1.0f, elapsed / 110.0f);
        float fadeOut = Math.min(1.0f, (durationMillis - elapsed) / 360.0f);
        float alpha = fadeIn * fadeOut;
        float popProgress = 1.0f - Math.min(1.0f, elapsed / 130.0f);
        int fontIndex = Math.round(popProgress * POP_FONT_STEPS);
        Font font = UiTheme.face(POP_FONTS[fontIndex],message);

        Font oldFont = g.getFont();
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        int textWidth = metrics.stringWidth(message);
        int boxWidth = textWidth + 26;
        int boxHeight = metrics.getHeight() + 12;
        int desiredCenterX = (int) Math.round(x);
        double remaining = 1.0 - progress;
        double rise = 34.0 * (1.0 - remaining * remaining);
        int desiredCenterY = (int) Math.round(y - 28.0 - rise);
        int boxX = clamp(desiredCenterX - boxWidth / 2,
		        GamePanel.fieldWidth() - EDGE_PADDING - boxWidth);
        int boxY = clamp(desiredCenterY - boxHeight / 2,
		        GamePanel.HEIGHT - EDGE_PADDING - boxHeight);
        int textX = boxX + (boxWidth - textWidth) / 2;
        int baselineY = boxY + (boxHeight - metrics.getHeight()) / 2 + metrics.getAscent();

        paint(g, boxX, boxY, boxWidth, boxHeight, textX, baselineY, alpha);

        g.setFont(oldFont);
        g.setColor(oldColor);
        g.setStroke(oldStroke);
    }

    // Повторные подборы используют тот же участок атласа. Уникальные позывные не растят кэш бесконечно.
    private record Label(String text, int color) {}
    private record Card(java.awt.image.BufferedImage image, double width, double height) {}
    private static final java.util.LinkedHashMap<Label,Card> CARDS = new java.util.LinkedHashMap<>(32,.75f,true);
    private Card card;


    /** Растеризуем надпись один раз, в кадре меняются только её положение, масштаб и прозрачность. */
    public boolean submit(ShipAtlas atlas, Graphics2D context) {
        return submitAt(atlas,context,elapsedMillis());
    }

    public double centerX() { return x; }
    public double centerY() { return y; }
    public String message() { return message; }
    public int rgb() { return color.getRGB(); }
    public long duration() { return durationMillis; }
    public long age() { return elapsedMillis(); }

    public boolean submitAt(ShipAtlas atlas,Graphics2D context,long elapsed) {
        if (elapsed >= durationMillis) return true;
        if (card == null) {
            var key = new Label(message,color.getRGB());
            card = CARDS.computeIfAbsent(key, ignored -> bakeCard(context));
            if (CARDS.size()>48) CARDS.remove(CARDS.keySet().iterator().next());
        }
        double width=card.width, height=card.height;
        double zoom = Math.min(1+.14*Math.max(0,1-elapsed/130.0),(GamePanel.fieldWidth()-2*EDGE_PADDING)/width);
        double w=width*zoom, h=height*zoom, t=elapsed/(double)durationMillis;
        double cx=Math.max(EDGE_PADDING+w/2, Math.min(GamePanel.fieldWidth()-EDGE_PADDING-w/2,x));
        double cy=Math.max(EDGE_PADDING+h/2, Math.min(GamePanel.HEIGHT-EDGE_PADDING-h/2,y-28-34*t*(2-t)));
        float fade = Math.min(1,elapsed/110f)*Math.min(1,(durationMillis-elapsed)/360f);
        return atlas.sprite(card.image,cx,cy,w,h,0,Color.WHITE,fade);
    }

    private Card bakeCard(Graphics2D context) {
        var font = UiTheme.face(POP_FONTS[0],message);
        var metrics = context.getFontMetrics(font);
        int w = metrics.stringWidth(message)+26, h = metrics.getHeight()+12;
        double density = Math.min(3, 512.0/(w+4));
        var image = new java.awt.image.BufferedImage(Math.min(512,(int)Math.ceil((w+4)*density)),
                (int)Math.ceil((h+5)*density), java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
        var brush = image.createGraphics();
        try {
            brush.setRenderingHints(context.getRenderingHints());
            brush.scale(density,density);
            brush.setFont(font);
            paint(brush,1,1,w,h,14,7+metrics.getAscent(),1);
        } finally { brush.dispose(); }
        return new Card(image,w+4,h+5);
    }

    private void paint(Graphics2D g,int boxX,int boxY,int boxWidth,int boxHeight,int textX,int baselineY,float alpha) {
        g.setColor(withAlpha(SHADOW_COLOR, Math.round(115.0f * alpha)));
        g.fillRoundRect(boxX + 2, boxY + 3, boxWidth, boxHeight, 16, 16);
        g.setColor(withAlpha(CARD_COLOR, Math.round(226.0f * alpha)));
        g.fillRoundRect(boxX, boxY, boxWidth, boxHeight, 16, 16);
        g.setStroke(OUTLINE_STROKE);
        g.setColor(withAlpha(color, Math.round(215.0f * alpha)));
        g.drawRoundRect(boxX, boxY, boxWidth - 1, boxHeight - 1, 16, 16);

        g.setColor(withAlpha(SHADOW_COLOR, Math.round(190.0f * alpha)));
        g.drawString(message, textX + 1, baselineY + 1);
        g.setColor(withAlpha(brightColor, Math.round(255.0f * alpha)));
        g.drawString(message, textX, baselineY);

    }

    private long elapsedMillis() {
        return Math.max(0L, (CombatClock.nanos() - startedAtNanos) / 1_000_000L);
    }

    /** Ограничивает карточку игровым полем с учётом её фактического размера. */
    private static int clamp(int value, int maximum) {
        if (maximum < Text.EDGE_PADDING) return Text.EDGE_PADDING;
        return Math.max(Text.EDGE_PADDING, Math.min(maximum, value));
    }

    private static Color withAlpha(Color source, int alpha) {
        return ColorPalette.withAlpha(source, alpha);
    }

    private static Font[] createPopFonts() {
        Font[] fonts = new Font[POP_FONT_STEPS + 1];
        for (int step = 0; step < fonts.length; step++) {
            float scale = 1.0f + 0.14f * step / POP_FONT_STEPS;
            fonts[step] = UiTheme.BUTTON_FONT.deriveFont(UiTheme.BUTTON_FONT.getSize2D() * scale);
        }
        return fonts;
    }

    /** Сохраняет положение относительно границ при изменении пропорций окна. */
    public void resizeField(double ratio) {
        x *= ratio;
    }
}
