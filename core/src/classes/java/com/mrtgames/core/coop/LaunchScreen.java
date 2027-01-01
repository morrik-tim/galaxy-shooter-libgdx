package com.mrtgames.core.coop;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.ui.UiTheme;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;

/** Задания OpenGL выполняются в потоке окна. Шкала движется плавно даже при мгновенной загрузке. */
final class LaunchScreen {
    private record Task(String label, Runnable action) {}
    private final ArrayList<Task> tasks=new ArrayList<>();
    private static final float DURATION=3.2f;
    private static final Color TRACK=new Color(34,63,92);
    private static final Color TEAL=new Color(66,219,249);
    private static final Color BLUE=new Color(56,130,253);
    private static final Color AMBER=new Color(255,176,58);
    private static final Font TITLE=UiTheme.TITLE_FONT.deriveFont(44f);
    private int completed;
    private boolean runningTask;
    private float elapsed, progress, hold;

    void add(String label,Runnable action) { tasks.add(new Task(label,action)); }
    float progress() { return progress; }
    boolean finished() { return hold>=.40f; }

    float transition() {
        float t=Math.max(0,Math.min(1,(hold-.10f)/.30f));
        return t*t*(3-2*t);
    }

    void advance(float delta) {
        // При смене полноэкранного режима GLFW может синхронно вызвать render() из resize.
        // Вложенный кадр только показывает текущую заставку, не меняя очередь и время.
        if (runningTask) return;
        float dt=Math.min(.04f,Math.max(0,delta));
        // Первым кадром выводим заставку. Тяжёлые задачи разносим во времени.
        if (elapsed>0 && completed<tasks.size() && elapsed>=completed*(DURATION*.74f/tasks.size())) {
            runningTask=true;
            try {
                tasks.get(completed).action.run();
                completed++;
            } finally {
                runningTask=false;
            }
        }
        elapsed+=dt;
        float t=Math.min(1,elapsed/DURATION);
        float target=Math.min(t*t*(3-2*t),completed/(float)tasks.size());
        progress=Math.min(target,progress+dt*.52f);
        if (progress>=1) hold+=dt;
    }

    void draw(UiCanvas g) {
        g.preview(this,200,212,258,LaunchScreen::dial);
        // Две бегущие метки на орбите.
        for (int i=0;i<2;i++) {
            double a=elapsed*1.35+i*Math.PI;
            for (int k=0;k<8;k++) {
                double b=a-k*.042;
                g.setColor(k==0 ? Color.WHITE : i==0 ? TEAL : AMBER);
                int x=(int)Math.round(200+109*Math.cos(b)),y=(int)Math.round(212+109*Math.sin(b));
                int r=k==0 ? 2 : 1;
                g.fillOval(x-r,y-r,2*r,2*r);
            }
        }
        g.preview(LaunchScreen.class,200,210+2*Math.sin(elapsed*3),153,LaunchScreen::logo);
        g.setColor(TRACK);
        g.drawLine(51,67,133,67);
        g.drawLine(267,67,349,67);
        UiTheme.drawCenteredText(g,tr("launchscreen.flight_systems"),200,72,UiTheme.LABEL_FONT,TEAL);
        UiTheme.drawCenteredText(g,tr("launchscreen.galaxy_shooter"),200,382,TITLE,UiTheme.TEXT);
        g.setFont(UiTheme.face(UiTheme.LABEL_FONT,tr("launchscreen.systems_ready")));
        g.setColor(UiTheme.MUTED);
        g.drawString(progress==1 ? tr("launchscreen.systems_ready") : completed==tasks.size() ? tr("launchscreen.finalizing") : tasks.get(completed).label,46,440);
        String percent=(int)(progress*100)+"%";
        g.setColor(TEAL);
        g.drawString(percent,354-g.getFontMetrics().stringWidth(percent),440);
        g.setColor(TRACK);
        g.fillRoundRect(46,451,308,6,6,6);
        int width=Math.round(308*progress);
        if (width>0) {
            g.setColor(BLUE);
            g.fillRoundRect(46,451,width,6,6,6);
            g.setColor(TEAL);
            g.fillRoundRect(46,451,width,3,3,3);
            g.setColor(Color.WHITE);
            g.fillRoundRect(44+width,450,3,8,2,2);
        }
        for (int i=0;i<=28;i++) {
            g.setColor(i<=28*progress ? TEAL : TRACK);
            g.fillRect(46+11*i,464,1,i%7==0 ? 6 : 3);
        }
        UiTheme.drawCenteredText(g,tr("launchscreen.build") + "   "+GameVersion.displayVersion(),200,549,UiTheme.SMALL_FONT,UiTheme.MUTED);
    }

    private static void dial(Graphics2D g) {
        g.translate(129,129);
        g.setPaint(new RadialGradientPaint(0,0,128,new float[]{0,.6f,1},
                new Color[]{new Color(6,122,189,164),new Color(12,65,136,82),new Color(8,44,86,0)}));
        g.fillOval(-128,-128,256,256);
        g.setColor(TRACK);
        g.drawOval(-109,-109,218,218);
        g.drawOval(-91,-91,182,182);
        for (int i=0;i<120;i++) {
            g.setColor(i%10==0 ? TEAL : TRACK);
            g.drawLine(116,0,i%10==0 ? 125 : 119,0);
            g.rotate(Math.PI/60);
        }
        g.setStroke(new BasicStroke(2));
        for (int i=0;i<4;i++) {
            g.setColor(i%2==0 ? AMBER : TEAL);
            g.drawArc(-101,-101,202,202,i*90+27,36);
        }
    }

    private static void logo(Graphics2D g) {
        try (var in=LaunchScreen.class.getResourceAsStream("/com/mrtGames/res/img/logo.png")) {
            if (in==null) return;
            BufferedImage image=ImageIO.read(in);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image,0,0,153,153,null);
        } catch (IOException e) {
            com.badlogic.gdx.Gdx.app.error("LaunchScreen","Не удалось загрузить логотип",e);
        }
    }
}
