package com.mrtgames.core.screens.settings;

import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.audio.Sfx;
import com.mrtgames.core.ui.UiCanvas;
import com.mrtgames.core.ui.MenuButton;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.mrtgames.core.coop.GamePanel;
import com.mrtgames.core.ui.UiTheme;
import com.mrtgames.core.ui.UiLayout;


/** Два независимых назначения на действие. Отрицательные номера обозначают кнопки мыши. */
public enum Controls {
    UP(Keys.W, Keys.UP), DOWN(Keys.S, Keys.DOWN), LEFT(Keys.A, Keys.LEFT), RIGHT(Keys.D, Keys.RIGHT),
    BOOST(Keys.SHIFT_LEFT, Keys.SHIFT_RIGHT), FIRE(-1, Keys.SPACE), MISSILE(-2, Keys.C), RESCUE(Keys.E, 0);
    private final int[] slots;
    private static Controls waiting;
    private static int column;
    public static boolean open;
    private static boolean loaded, skipClick;
    private static final MenuButton MOVEMENT = new MenuButton(200, 115, 286, 32);
    private static final int[] ROWS = UiLayout.stack(133, 454, values().length, 34, 7);
    private static boolean worldRelative;

    public static boolean worldRelative() {
        load();
        return worldRelative;
    }

    private int rowY() { return ROWS[ordinal()]; }
    Controls(int first, int second) { slots = new int[]{first, second}; }
    private static void load() {
        if (loaded) return;
        var prefs = Gdx.app.getPreferences("GalaxyShooterControls");
        worldRelative = prefs.getBoolean("worldRelative", prefs.getBoolean("cursorRelative", false));
        for (var action : values()) for (int i=0;i<2;i++)
            action.slots[i] = prefs.getInteger(action.name()+i, action.slots[i]);
        loaded = true;
    }
    public static boolean assigned(int key) {
        load();
        for (var action : values()) for (int code : action.slots) if (code == key) return true;
        return false;
    }

    public boolean held(boolean allowMouse) {
        load();
        for (int code : slots) {
            if (code > 0 && Gdx.input.isKeyPressed(code)) return true;
            if (code < 0 && allowMouse && Gdx.input.isButtonPressed(-code-1)) return true;
        }
        return false;
    }
    static void close() {
        waiting = null;
        open = skipClick = false;
    }

    public static void capture(int code) {
        if (code == Keys.ESCAPE) { if (waiting == null) { open = false; GameSettings.ignoreEscapeRelease = true; } waiting = null; return; }
        if (waiting == null) return;
        if (code == Keys.ENTER || code == Keys.BACKSPACE || code == Keys.F ||
                code == Keys.F8 || (code >= Keys.NUM_0 && code <= Keys.NUM_7) ||
                (code >= Keys.NUMPAD_0 && code <= Keys.NUMPAD_9) ||
                code == Keys.NUMPAD_ADD || code == Keys.NUMPAD_SUBTRACT) return;
        var prefs = Gdx.app.getPreferences("GalaxyShooterControls");
        for (var action : values()) for (int i=0;i<2;i++) if (action.slots[i]==code) {
            action.slots[i]=0; prefs.putInteger(action.name()+i,0);
        }
        waiting.slots[column]=code;
        prefs.putInteger(waiting.name()+column,code).flush();
        waiting=null;
        skipClick=code==-1;
    }
    public static void update() {
        load();
        boolean click = GamePanel.leftMouse && !skipClick;
        skipClick = false;
        if (!click) return;
        Sfx.CLICK.play();
        if (MOVEMENT.clicked()) {
            worldRelative = !worldRelative;
            Gdx.app.getPreferences("GalaxyShooterControls").putBoolean("worldRelative", worldRelative).flush();
            return;
        }
        if (UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, 200, 524, 180, 36)) {
            waiting = null;
            open = false;
            return;
        }
        for (var action : values()) {
            for (int i = 0; i < action.slots.length; i++) {
                if (action.hovered(i)) {
                    waiting = action;
                    column = i;
                    return;
                }
            }
        }
    }

    private boolean hovered(int i) {
        return UiTheme.contains(GamePanel.mouseX, GamePanel.mouseY, 175 + i * 114, rowY(), 108, 34);
    }

    public static void draw(UiCanvas g) {
        UiTheme.drawPanel(g,200,300,370,540);
        load();
        UiTheme.drawTitle(g,tr("controls"),200,79,UiTheme.CYAN);
        MOVEMENT.draw(g, worldRelative ? tr("movement_world") : tr("movement_ship"));
        for(var action:values()) {
            int y=action.rowY();
            UiTheme.drawCenteredText(g,tr(action.name().toLowerCase(java.util.Locale.ROOT)),72,y+5,UiTheme.BODY_FONT,UiTheme.TEXT);
            for(int i=0;i<2;i++) {
                int x=175+i*114, code=action.slots[i];
                boolean hover=action.hovered(i);
                String label=code==0?"—":code==-1?tr("lmb"):code==-2?tr("rmb"):code<0?tr("mouse") + " "+(-code):switch(code) {
                    case Keys.UP -> tr("keyUp");
                    case Keys.DOWN -> tr("keyDown");
                    case Keys.LEFT -> tr("keyLeft");
                    case Keys.RIGHT -> tr("keyRight");
                    case Keys.SPACE -> tr("keySpace");
                    case Keys.SHIFT_LEFT -> tr("keyLShift");
                    case Keys.SHIFT_RIGHT -> tr("keyRShift");
                    default -> Keys.toString(code);
                };
                UiTheme.drawButton(g,waiting==action && column==i?tr("press"):label,x,y,108,34,hover,false);
            }
        }
        UiTheme.drawCenteredText(g, worldRelative ? tr("move_along_screen_axes_mouse_aims_the_ship")
                : tr("thrust_follows_the_nose_aim_turns_instantl"),200,465,UiTheme.SMALL_FONT,UiTheme.CYAN);
        UiTheme.drawCenteredText(g,tr("select_a_slot_then_press_a_key_or_mouse_bu"),200,485,UiTheme.SMALL_FONT,UiTheme.MUTED);
        boolean back=UiTheme.contains(GamePanel.mouseX,GamePanel.mouseY,200,524,180,36);
        UiTheme.drawButton(g,tr("back"),200,524,180,36,back,false);
    }
}
