package com.mrtgames.core.rendering;

import com.mrtgames.core.ui.Lang;
import static com.mrtgames.core.ui.Lang.tr;
import com.mrtgames.core.rendering.sprites.ShipAtlas;
import com.mrtgames.core.entities.player.PlayerArt;
import com.mrtgames.core.entities.player.progression.Perk;
import com.mrtgames.core.entities.player.progression.ShipFault;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GamePanel;
import com.mrtgames.core.simulation.GameSimulation;
import com.mrtgames.core.simulation.combat.EnemyFire;
import com.mrtgames.core.spawning.CreateNewEnemies;
import com.mrtgames.core.spawning.WaveEvent;
import com.mrtgames.core.ui.UiTheme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import com.mrtgames.core.ui.UiCanvas;
import java.awt.Stroke;

/** Собирает очередь боя и выводит интерфейс отдельным слоем SpriteBatch. */
public final class GameRenderer {
    private static final Color SLOW_OVERLAY_COLOR = new Color(255, 255, 255, 30);
    private static final Color LIFE_COLOR = new Color(255, 127, 181);
    private static final Color HUD_BAND_OVERLAY = new Color(1, 3, 10, 145);
    private static final Color HUD_PANEL_BACKGROUND = new Color(3, 6, 12, 150);
    private static final Color HUD_PANEL_BORDER = new Color(102, 188, 220, 100);
    private static final Color HUD_PANEL_HIGHLIGHT = new Color(160, 220, 245, 42);
    private static final Color HUD_BAND_SEPARATOR = new Color(92, 175, 215, 72);
    private static final BasicStroke HUD_PANEL_STROKE = new BasicStroke(1.0f);
    private static final Color[] WAVE_COLORS = createWaveColors();
    private static final int PAUSE_BUTTON_WIDTH = 32;
    private static final int PAUSE_BUTTON_HEIGHT = 32;
    private boolean pauseButtonHovered;
    private final HudReadouts readouts = new HudReadouts();
    private ShipAtlas ships;
    private long plannedAt;
    private int nextSkin;
    private java.util.List<com.mrtgames.core.spawning.ShipSpec> upcoming=java.util.List.of();

    /** За время отсчёта готовим по одному варианту за кадр. Генератор волны имеет собственный seed. */
    private void preloadWave(Graphics2D g,GameSimulation simulation) {
        long timer=simulation.getWaveStartTimer();
        if (timer==0 || ships==null) return;
        if (timer!=plannedAt) {
            plannedAt=timer;
            nextSkin=0;
            upcoming=CreateNewEnemies.planFleet(simulation.getWaveNumber(),simulation.fleet(),simulation.runSeed());
        }
        if (nextSkin>=2*upcoming.size()) return;
        var spec=upcoming.get(nextSkin/2);
        boolean hit=(nextSkin++%2)==1;
        ships.preload(com.mrtgames.core.entities.enemy.EnemySprites.prepare(spec,hit,g.getTransform().getScaleX()));
    }

    public void setShipAtlas(ShipAtlas ships) { this.ships = ships; }

    /** Затемняем только полосы приборов и обозначаем границы поля на общем фоне. */
    public void renderHudBackdrop(UiCanvas g) {
        int bottom = GamePanel.hudTop() + GamePanel.HEIGHT;
        Color oldColor = g.getColor();
        g.setColor(HUD_BAND_OVERLAY);
        g.fillRect(0, 0, GamePanel.fieldWidth(), GamePanel.hudTop());
        g.fillRect(0, bottom, GamePanel.fieldWidth(), GamePanel.hudBottom());
        g.setColor(HUD_BAND_SEPARATOR);
        g.drawRect(0, GamePanel.hudTop(), GamePanel.fieldWidth() - 1, GamePanel.HEIGHT);
        g.setColor(oldColor);
    }

    /** Подсвечивает кнопку паузы и переводит игру в меню при нажатии на неё. */
    public void updatePauseButton(int mouseX, int mouseY, boolean leftMouse) {
        int centerX = GamePanel.fieldWidth() - 24;
        int centerY = GamePanel.HEIGHT + GamePanel.hudBottom() / 2;
        pauseButtonHovered = UiTheme.contains(mouseX, mouseY, centerX, centerY,
                PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT);
        if (pauseButtonHovered && leftMouse) GamePanel.states = GamePanel.STATES.MENU;
    }

    /** Рисует только игровое поле: интерфейс выводится отдельно за его границами. */
    public void render(Graphics2D g, GameSimulation simulation) {
        preloadWave(g,simulation);
        renderWorld(g);
        renderEffectsAndPower(g, simulation);
    }

    private void renderWorld(Graphics2D g) {
        for (int i = 0; i < GamePanel.enemies.size(); ++i) {
            GamePanel.enemies.get(i).draw(g, ships);
        }
        PlayerArt.draw(g, GamePanel.player, ships);
    }

    /** Рисует бонусы, взрывы, всплывающий текст, индикатор волны и уровень оружия. */
    private void renderEffectsAndPower(Graphics2D g, GameSimulation simulation) {
        int i;
        if (simulation.isSlowDownActive() && ships != null) {
            ships.effects().at(GamePanel.fieldWidth()/2.0, GamePanel.HEIGHT/2.0,1,0,1)
                    .line(0,0,GamePanel.fieldWidth()+8,GamePanel.HEIGHT+8,0,Color.WHITE,30/255.0);
        } else if (simulation.isSlowDownActive()) {
            g.setColor(SLOW_OVERLAY_COLOR);
            g.fillRect(0, 0, GamePanel.fieldWidth(), GamePanel.HEIGHT);
        }
        for (i = 0; i < GamePanel.powerUps.size(); ++i) {
            var item = GamePanel.powerUps.get(i);
            if (ships == null || !item.submit(ships, g)) item.draw(g);
        }
        for (i = 0; i < GamePanel.explosions.size(); ++i) {
            var item = GamePanel.explosions.get(i);
            if (ships == null || !item.submit(ships, g)) item.draw(g);
        }
        for (i = 0; i < GamePanel.pickupEffects.size(); ++i) {
            var item = GamePanel.pickupEffects.get(i);
            if (ships == null || !item.submit(ships, g)) item.draw(g);
        }
        for (i = 0; i < GamePanel.texts.size(); ++i) {
            var item = GamePanel.texts.get(i);
            if (ships == null || !item.submit(ships, g)) item.draw(g);
        }
    }

    private static final Color AIM = new Color(255, 88, 82, 145);
    private static final Color HOT = new Color(255, 54, 72);
    private static final Color TRAIL = new Color(255, 80, 46, 105);

    private static void drawEnemyFire(UiCanvas g, EnemyFire fire) {
        var enemy = fire.shooter();
        if (enemy != null) {
            int x = (int)Math.round(enemy.getX()), y = (int)Math.round(enemy.getY());
            int length = GamePanel.fieldWidth() + GamePanel.HEIGHT;
            boolean followUp = enemy.boss() != null && enemy.boss().comboStep() == 2;
            g.setColor(fire.progress() > .8 ? HOT : followUp ? UiTheme.GOLD : AIM);
            for (int i = 0; i < fire.rays(); i++) {
                double a = fire.direction(i);
                g.drawLine(x, y, x + (int)(length * Math.cos(a)), y + (int)(length * Math.sin(a)));
            }
            int r = 3 + (int)(fire.progress() * 5);
            g.setColor(HOT);
            g.fillOval(x-r, y-r, 2*r, 2*r);
            g.setColor(Color.WHITE);
            g.fillOval(x-2, y-2, 4, 4);
        }
        for (int i = 0; i < fire.size(); i++) {
            var shot = fire.shot(i);
            int x = (int)Math.round(shot.x()), y = (int)Math.round(shot.y());
            int r = EnemyFire.RADIUS;
            g.setColor(TRAIL);
            g.drawLine(x, y, x-(int)(shot.dx()*4), y-(int)(shot.dy()*4));
            g.fillOval(x-r-3,y-r-3,2*r+6,2*r+6);
            g.setColor(HOT);
            g.fillOval(x-r,y-r,2*r,2*r);
            g.setColor(Color.WHITE);
            g.fillOval(x-2,y-2,4,4);
        }
    }

    public void renderLabels(UiCanvas g, GameSimulation simulation) {
        boolean clipped = false;
        try {
            for (int i=0; i<GamePanel.enemies.size(); i++) {
                var enemy = GamePanel.enemies.get(i);
                if (!enemy.hasLabels()) continue;
                if (!clipped) {
                    g.beginLabels(GamePanel.hudTop(),GamePanel.hudBottom());
                    clipped = true;
                }
                enemy.drawLabels(g);
                if (enemy.boss() != null && enemy.boss().exposed()) {
                    int r = enemy.getR()/3;
                    g.setColor(UiTheme.GOLD);
                    g.drawOval((int)enemy.getX()-r, (int)enemy.getY()-r, 2*r, 2*r);
                }
            }
            var fire = simulation.fire();
            if (fire.shooter() != null || fire.size() > 0) {
                if (!clipped) {
                    g.beginLabels(GamePanel.hudTop(), GamePanel.hudBottom());
                    clipped = true;
                }
                drawEnemyFire(g, fire);
            }
        } finally {
            if (clipped) g.endLabels();
        }
        if (simulation.getWaveStartTimer() != 0L) {
            long progressMillis = Math.max(0L, Math.min(simulation.getWaveDelay(), simulation.getWaveStartTimerDiff()));
            int alpha = (int) Math.round(220.0 * Math.sin(Math.PI * progressMillis / simulation.getWaveDelay()));
            alpha = Math.max(0, Math.min(255, alpha));
            int wave = simulation.getWaveNumber();
            var rival = simulation.rival();
            String group = Lang.name(CreateNewEnemies.group(wave));
            var event = simulation.event();
            boolean special = event != WaveEvent.NONE;
            if (special) group += " / " + tr(event.label);
            int center = GamePanel.fieldWidth() / 2;
            int mid = GamePanel.HEIGHT / 2;
            int officers = 0;
            for (var entry : simulation.fleet().entries()) if (!entry.dead()) officers++;
            int height = (rival == null ? 74 : 108 + 23 * officers) + (special ? 44 : 0);
            int waveY = mid - height / 2 + 31;
            UiTheme.drawPanel(g, center, mid, rival == null && !special ? 280 : 370, height);
            UiTheme.drawCenteredText(g, tr("wave") + "  " + wave, center, waveY, UiTheme.VALUE_FONT, WAVE_COLORS[alpha]);
            UiTheme.drawCenteredText(g, group, center, waveY + 19, UiTheme.LABEL_FONT, UiTheme.MUTED);
            if (special) {
                UiTheme.drawCenteredText(g, tr(event.hint), center, waveY + 40, UiTheme.LABEL_FONT, UiTheme.GOLD);
                String reward = tr("clear") + event.score + " " + tr("score")
                        + (GamePanel.isHardcoreRun() ? "   +" + WaveEvent.AMMO_REWARD + " " + tr("ammo") : "");
                UiTheme.drawCenteredText(g, reward, center, waveY + 60, UiTheme.LABEL_FONT, UiTheme.CYAN);
                waveY += 44;
            }
            if (rival != null) {
                var leader = simulation.fleet().find(rival.shipSeed());
                String warning = leader.grade() + "   /   " + leader.weapon() + (rival.level() >= 3 ? "   " + tr("4s_backup") : "");
                UiTheme.drawCenteredText(g, warning, center, waveY + 44, UiTheme.LABEL_FONT, UiTheme.GOLD);
                int y = waveY + 68;
                for (var entry : simulation.fleet().entries()) {
                    if (entry.dead()) continue;
                    UiTheme.drawCenteredText(g, entry.rival().name() + " " + tr("shortLevel") + entry.rival().level() + "   /   "
                            + entry.counter(), center, y, UiTheme.LABEL_FONT, UiTheme.CYAN);
                    y += 23;
                }
            }
        }
    }

    /** Отображает счётчики в полосах над и под игровым полем. */
    public void renderHud(UiCanvas g, GameSimulation simulation) {
        var player = GamePanel.player;
        var ship = player.progress();
        int wave = simulation.getWaveNumber();
        int percent = (int) Math.ceil(100.0 * ship.hp() / ship.maxHp());
        int width = GamePanel.fieldWidth();
        int bottomCenterY = GamePanel.hudTop() + GamePanel.HEIGHT + GamePanel.hudBottom() / 2;
        boolean wide = GamePanel.wideHud();
        int inset = wide ? 0 : (width - GamePanel.WIDTH) / 2;
        readouts.update(wide,wave,percent);
        if (wide) {
            drawFlightBar(g, width);
        } else {
            g.translate(inset, 0);
            drawCompactBar(g, wave, bottomCenterY);
        }

        int systemWidth = wide ? (width - 54) / 2 : 342;
        int labelY = bottomCenterY - (wide ? 6 : 27);
        var notice = ship.notice();
        var fault = player.fault();
        for (var system : ShipProgress.SYSTEMS) {
            int x = 7 + (2 * system.ordinal() + 1) * systemWidth / 12;
            if (fault != null && fault.system == system) {
                int seconds = (int) Math.ceil(player.faultTicks() / GamePanel.UPDATE_RATE);
                UiTheme.drawFitted(g, tr(system.label), x, labelY, UiTheme.LABEL_FONT, UiTheme.DANGER, systemWidth / 6 - 4);
                UiTheme.drawCenteredText(g, seconds + tr("sec"), x, labelY + 15, UiTheme.LABEL_FONT, UiTheme.DANGER);
                UiTheme.drawProgressBar(g, x - 20, labelY + 18, 40, 4,
                        player.faultTicks() / (double) player.faultDuration(), UiTheme.DANGER);
                continue;
            }
            boolean highlight = notice != null && notice.system() == system;
            Color accent = highlight ? UiTheme.GOLD : UiTheme.CYAN;
            UiTheme.drawFitted(g, tr(system.label), x, labelY, UiTheme.LABEL_FONT,
                    highlight ? accent : UiTheme.MUTED, systemWidth / 6 - 4);
            drawSystemIcon(g, system, x - 9, labelY + 13, accent);
            UiTheme.drawCenteredText(g, Integer.toString(ship.rank(system)), x + 8, labelY + 19,
                    UiTheme.BODY_FONT, accent);
        }
        int active = 0;
        for (var perk : Perk.ALL) if (ship.effectivePerk(perk) > 0) active++;
        int statusX = wide ? (width - 54) * 3 / 4 : 178;
        int perkX = statusX - (active - 1) * 43;
        for (var perk : Perk.ALL) {
            if (ship.effectivePerk(perk) == 0) continue;
            UiTheme.drawFitted(g, Lang.name(perk) + " " + ship.perk(perk) + (ship.effectivePerk(perk) > ship.perk(perk) ? "+" + (ship.effectivePerk(perk)-ship.perk(perk)) : ""), perkX, wide ? labelY : bottomCenterY + 12,
                    UiTheme.LABEL_FONT, perk.color, 80);
            perkX += 86;
        }
        int statusY = bottomCenterY + (wide ? (active > 0 ? 11 : 0) : (active > 0 ? 30 : 20));
        if (simulation.stormWarning() || simulation.stormActive()) {
            boolean warning = simulation.stormWarning();
            String pulse = warning ? tr("solar_pulse_in_1s") : player.suppressed() ? tr("fire_rate_20") : tr("pulse_blocked");
            UiTheme.drawFitted(g, pulse, statusX, statusY + 4, UiTheme.LABEL_FONT, warning ? UiTheme.GOLD : UiTheme.DANGER, 176);
        } else if (player.recentModuleHit() != null) {
            var slot = player.recentModuleHit();
            var module = ship.loadout().at(slot);
            UiTheme.drawFitted(g, tr("slot." + slot.name()) + " / " + (module.broken() ? tr("offline") : "1/2"),
                    statusX, statusY + 4, UiTheme.LABEL_FONT, module.broken() ? UiTheme.DANGER : UiTheme.GOLD, 176);
        } else if (fault != null && player.faultDuration() - player.faultTicks() < 90) {
            UiTheme.drawFitted(g, tr("damage_alt") + "   " + tr(fault.label), statusX, statusY + 4,
                    UiTheme.LABEL_FONT, UiTheme.DANGER, 176);
        } else if (notice != null) {
            UiTheme.drawFitted(g, tr("lv_up") + "   " + notice.message(), statusX, statusY + 4,
                    UiTheme.LABEL_FONT, UiTheme.GOLD, 176);
        } else {
            drawRunStatus(g, simulation, statusX, statusY);
        }

        boolean emp = fault == ShipFault.EMP;
        String power = emp ? tr("emp") : player.sealing() ? tr("seal") : player.getShifting() ? tr("boost") :
                player.energyPercent() < 10 ? tr("charge") : player.reservePower() ? tr("reserve") : tr("energy");
        drawStatusBar(g, power, 100 - player.energyPercent(), 100, statusX + 128, statusY,
                emp || player.reservePower() ? UiTheme.DANGER : player.getShifting() ? UiTheme.GOLD : UiTheme.CYAN);
        g.translate(-inset, 0);
        drawPause(g,width-24,bottomCenterY,pauseButtonHovered);
    }

    static void drawPause(UiCanvas g,int pauseX,int bottomCenterY,boolean pauseButtonHovered) {
        UiTheme.drawButton(g, "", pauseX, bottomCenterY, PAUSE_BUTTON_WIDTH, PAUSE_BUTTON_HEIGHT,
                pauseButtonHovered, false);
        g.setColor(UiTheme.CYAN);
        g.fillRoundRect(pauseX - 6, bottomCenterY - 7, 4, 14, 3, 3);
        g.fillRoundRect(pauseX + 2, bottomCenterY - 7, 4, 14, 3, 3);
    }

    /** На широком экране все основные показатели занимают одну строку над ареной. */
    private void drawFlightBar(UiCanvas g, int width) {
        var player = GamePanel.player;
        var ship = player.progress();
        drawFlightBar(g,width,readouts,GamePanel.isHardcoreRun(),ship.breachThroughWave()>0,
                ship.hp()/(double)ship.maxHp(),ship.ready()?1:ship.xp()/(double)ship.required(),
                player.getAmmo()==0,heatColor(),player.heatPercent(),player.thrustFactor()<1);
    }

    static void drawFlightBar(UiCanvas g, int width, HudReadouts readouts, boolean limited, boolean leak,
                              double health, double experience, boolean empty, Color heatColor, int heat, boolean heavy) {
        int columns = limited ? 9 : 8;
        int column = 0;
        drawMetric(g, width, columns, column++, leak ? tr("leak") : tr("hull"), readouts.hull,
                leak ? UiTheme.DANGER : LIFE_COLOR, health);
        drawMetric(g, width, columns, column++, tr("armor"), readouts.armor, UiTheme.GOLD, -1);
        drawMetric(g, width, columns, column++, tr("wave"), readouts.wave, UiTheme.CYAN, -1);
        drawMetric(g, width, columns, column++, tr("score"), readouts.score, UiTheme.TEXT, -1);
        drawMetric(g, width, columns, column++, readouts.mark, readouts.level, UiTheme.CYAN,
                experience);
        if (limited) {
            drawMetric(g, width, columns, column++, tr("ammo"), readouts.ammo,
                    empty ? UiTheme.DANGER : UiTheme.TEXT, -1);
        }
        drawMetric(g, width, columns, column++, tr("missiles"), readouts.missiles, UiTheme.TEXT, -1);
        drawMetric(g, width, columns, column++, readouts.thermal, readouts.heat, heatColor, heat/100.0);
        drawMetric(g, width, columns, column, tr("load"), readouts.weight,
                heavy ? UiTheme.GOLD : UiTheme.CYAN, -1);
    }

    private static void drawMetric(UiCanvas g, int width, int columns, int index, String label,
                                   String value, Color accent, double progress) {
        int x = (2 * index + 1) * width / (2 * columns);
        if (index > 0) {
            g.setColor(HUD_PANEL_BORDER);
            int separator = index * width / columns;
            g.drawLine(separator, 12, separator, 44);
        }
        UiTheme.drawCenteredText(g, label, x, 18, UiTheme.LABEL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, value, x, 40,
                value.length() > 7 ? UiTheme.SMALL_FONT : UiTheme.VALUE_FONT, accent);
        if (progress >= 0) UiTheme.drawProgressBar(g, x - 42, 46, 84, 4, progress, accent);
    }

    private static Color heatColor() {
        var player = GamePanel.player;
        return player.overheated() ? UiTheme.DANGER : player.heatPercent() >= 75 ? UiTheme.GOLD : UiTheme.CYAN;
    }

    private void drawCompactBar(UiCanvas g, int wave, int bottomCenterY) {
        var player = GamePanel.player;
        var ship = player.progress();
        drawHudPanel(g, 74, 36, 138, 66);
        drawHudPanel(g, 326, 36, 138, 66);
        boolean leaking = ship.breachThroughWave() > 0;
        String hullLabel = readouts.hull;
        UiTheme.drawCenteredText(g, hullLabel, 74, 21, UiTheme.LABEL_FONT, leaking ? UiTheme.DANGER : LIFE_COLOR);
        UiTheme.drawProgressBar(g, 17, 28, 114, 7, ship.hp() / (double) ship.maxHp(), LIFE_COLOR);
        UiTheme.drawCenteredText(g, readouts.armor,
                74, 48, UiTheme.LABEL_FONT, UiTheme.GOLD);
        UiTheme.drawCenteredText(g, readouts.thermal, 39, 62, UiTheme.SMALL_FONT, heatColor());
        UiTheme.drawProgressBar(g, 67, 55, 64, 5, player.heatPercent()/100.0, heatColor());
        UiTheme.drawCenteredText(g, tr("wave"), 200, 18, UiTheme.LABEL_FONT, UiTheme.MUTED);
        UiTheme.drawCenteredText(g, readouts.wave, 200, 42,
                wave < 100000 ? UiTheme.VALUE_FONT : UiTheme.SMALL_FONT, UiTheme.CYAN);
        UiTheme.drawCenteredText(g, readouts.score, 200, 61, UiTheme.LABEL_FONT, UiTheme.TEXT);
        boolean max = ship.ready();
        UiTheme.drawCenteredText(g, readouts.level, 326, 21, UiTheme.LABEL_FONT, UiTheme.CYAN);
        UiTheme.drawProgressBar(g, 269, 28, 114, 7, max ? 1 : ship.xp() / (double) ship.required(), UiTheme.CYAN);
        UiTheme.drawCenteredText(g, readouts.missiles, 326, 48, UiTheme.SMALL_FONT, UiTheme.TEXT);
        UiTheme.drawCenteredText(g, readouts.weight, 326, 63,
                UiTheme.SMALL_FONT, player.thrustFactor() < 1 ? UiTheme.GOLD : UiTheme.CYAN);

        drawHudPanel(g, 200, bottomCenterY, 390, 90);
    }

    private void drawRunStatus(UiCanvas g, GameSimulation simulation, int statusX, int statusY) {
        var player = GamePanel.player;
        var ship = player.progress();
        if (simulation.isSlowDownActive()) drawStatusBar(g, tr("slow"), simulation.getSlowDownTimerDiff(),
                simulation.getSlowDownLength(), statusX - 128, statusY, UiTheme.BLUE);
        // Чередуем усиления с обычной строкой, чтобы режим залпа оставался доступен.
        if (!readouts.buffs.isEmpty() && com.mrtgames.core.simulation.CombatClock.nanos() % 3_000_000_000L < 2_000_000_000L) {
            UiTheme.drawFitted(g, readouts.buffs, statusX, statusY + 4, UiTheme.LABEL_FONT, UiTheme.CYAN, 176);
            return;
        }
        var rival = simulation.rival();
        String status = player.canSwitchFire() ? "[F] " + (ship.single() ? tr("single") : tr("volley_alt")) + " ×" + player.volleySize()
                : tr("dmg") + "  " + player.damagePercent() + "%   /   x" + player.volleySize();
        if (rival != null && !GamePanel.isHardcoreRun()) status = rival.name() + " " + tr("shortLevel") + rival.level();
        UiTheme.drawFitted(g, status, statusX, statusY + 4, UiTheme.LABEL_FONT, UiTheme.MUTED, 176);
    }

    /** Рисует затемнённую стеклянную подложку, через которую видны звёзды на фоне. */
    private static void drawHudPanel(UiCanvas g, int centerX, int centerY, int width, int height) {
        int x = centerX - width / 2;
        int y = centerY - height / 2;
        Color oldColor = g.getColor();
        Stroke oldStroke = g.getStroke();
        g.setColor(HUD_PANEL_BACKGROUND);
        g.fillRoundRect(x, y, width, height, 20, 20);
        g.setStroke(HUD_PANEL_STROKE);
        g.setColor(HUD_PANEL_BORDER);
        g.drawRoundRect(x, y, width - 1, height - 1, 20, 20);
        g.setColor(HUD_PANEL_HIGHLIGHT);
        g.drawLine(x + 16, y + 2, x + width - 17, y + 2);
        g.setStroke(oldStroke);
        g.setColor(oldColor);
    }

    static void drawSystemIcon(UiCanvas g, ShipProgress.SystemType system, int x, int y, Color color) {
        g.setColor(color);
        switch (system) {
            case POWER -> {
                g.drawOval(x - 5, y - 5, 10, 10);
                g.fillOval(x - 2, y - 2, 4, 4);
            }
            case VOLLEY -> {
                for (int i = -1; i <= 1; i++) g.drawLine(x + i * 2, y + 5, x + i * 5, y - 5);
            }
            case THRUST -> {
                for (int d = -1; d <= 4; d += 5) {
                    g.drawLine(x - 5, y + d, x, y + d - 4);
                    g.drawLine(x, y + d - 4, x + 5, y + d);
                }
            }
            case HANDLING -> {
                g.drawLine(x - 5, y, x + 5, y);
                for (int i = -1; i <= 1; i += 2) {
                    g.drawLine(x + 5 * i, y, x + 2 * i, y - 4);
                    g.drawLine(x + 5 * i, y, x + 2 * i, y + 4);
                }
            }
            case HULL -> {
                g.fillRect(x - 5, y - 1, 11, 3);
                g.fillRect(x - 1, y - 5, 3, 11);
            }
            case ARMOR -> {
                g.drawLine(x - 5, y - 5, x + 5, y - 5);
                for (int i = -1; i <= 1; i += 2) {
                    g.drawLine(x + 5 * i, y - 5, x + 4 * i, y + 2);
                    g.drawLine(x + 4 * i, y + 2, x, y + 5);
                }
            }
        }
    }

    /** Рисует короткий индикатор активного эффекта с компактной подписью. */
    static void drawStatusBar(UiCanvas g, String label, long elapsed, long duration,
            int centerX, int bottomCenterY, Color accent) {
        UiTheme.drawFitted(g, label, centerX, bottomCenterY - 2, UiTheme.LABEL_FONT, accent, 68);
        double progress = duration <= 0L ? 0.0 : 1.0 - elapsed / (double) duration;
        UiTheme.drawProgressBar(g, centerX - 34, bottomCenterY + 2, 68, 6, progress, accent);
    }

    private static Color[] createWaveColors() {
        Color[] colors = new Color[256];
        for (int alpha = 0; alpha < colors.length; alpha++) {
            colors[alpha] = new Color(UiTheme.CYAN.getRed(), UiTheme.CYAN.getGreen(), UiTheme.CYAN.getBlue(), alpha);
        }
        return colors;
    }
}
