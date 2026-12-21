package com.mrtgames.core.main;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.mrtgames.core.entities.Bullet;
import com.mrtgames.core.screens.settings.GameSettings;
import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.effects.PickupEffect;
import com.mrtgames.core.effects.Text;
import com.mrtgames.core.simulation.EffectClockStep;
import com.mrtgames.core.entities.enemy.Enemy;
import com.mrtgames.core.spawning.ShipSpec;
import com.sun.management.OperatingSystemMXBean;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.*;
import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL33.*;
import static com.mrtgames.core.main.GamePanel.*;

/** Замеры в отдельной JVM. Во время выборки не пишем на диск и не ждём результатов GPU. */
public final class GraphicsProfile extends ApplicationAdapter {
    private static final int[][] LOAD = {{0,0},{10,50},{50,300},{150,1000},{500,3000},{1000,10000},{150,1000}};
    private static final int N = 400, WARM = 90;
    private final GalaxyShooterGame game = new GalaxyShooterGame();
    private final GalaxyShooterGame.FrameStats stats = new GalaxyShooterGame.FrameStats();
    private final OperatingSystemMXBean os = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private final long[] times = new long[N];
    private final int[] queries = new int[N];
    private final List<String> rows = new ArrayList<>();
    private boolean timer;
    private static final boolean SWEEP = Boolean.getBoolean("galaxy.qualitySweep");
    private static final String[] QUALITY = {"HIGH","MEDIUM","LOW"};
    private int preset, commands;
    private int scene, frame = -WARM, calls, resets, misses, fallbacks;
    private long previous, cpu, gcCount, gcMs, simulation, overlay, uiTime, upload, bytes, heap;

    public static void main(String[] args) {
        Path dir = Path.of("").toAbsolutePath().normalize();
        if (!dir.endsWith("graphics-profile") || !GameDataDirectory.resolve("progress.sav").getParent().equals(dir))
            throw new IllegalStateException("Нужен изолированный профиль");
        var c = new Lwjgl3ApplicationConfiguration();
        c.setInitialVisible(false);
        c.setDecorated(false);
        c.setWindowedMode(1920,1080);
        c.useVsync(false);
        c.setForegroundFPS(0);
        c.setIdleFPS(0);
        c.setPreferencesConfig("prefs", Files.FileType.Local);
        new Lwjgl3Application(new GraphicsProfile(), c);
    }

    @Override public void create() {
        Gdx.app.getPreferences("GalaxyShooterSettings").putString("graphicsQuality","HIGH").putBoolean("fullscreen",false)
                .putBoolean("vsync",false).putInteger("music",0).putInteger("effects",0);
        game.create();
        Gdx.graphics.setVSync(false);
        Gdx.graphics.setForegroundFPS(0);
        timer = GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_timer_query;
        if (timer) glGenQueries(queries);
        System.out.println("GPU: " + glGetString(GL_RENDERER) + " / " + glGetString(GL_VERSION)
                + " / PID " + ProcessHandle.current().pid() + " / " + Gdx.graphics.getBackBufferWidth()
                + "x" + Gdx.graphics.getBackBufferHeight());
        rows.add("scene,fps,low1_fps,mean_ms,p99_ms,max_ms,over16_67,over33_33,cpu_cores,gl_interval_ms,sim_ms,overlay_ms,upload_ms,frame_mib,textures_mib,draw_calls,heap_peak_mib,gc_count,gc_ms,atlas_resets,atlas_inserts,fallbacks,ui_ms,quality,sprite_commands");
        System.out.println(rows.get(0));
    }

    private boolean started;
    private static final int CYCLES = Integer.getInteger("galaxy.memoryCycles", 0);
    private static final boolean COMBAT = Boolean.getBoolean("galaxy.memoryCombat");
    private static final String PREFIX = COMBAT ? "combat-" : "report-";
    private int cycles;
    private long midpointHeap, midpointDirect, midpointTextures;

    private void checkMemoryFrame() {
        if (glGetError() != 0 || stats.fallbacks != 0) throw new AssertionError("OpenGL / fallback");
    }

    private void reportCycle() {
        preset = cycles % 3;
        applyPreset();
        scene = 5;
        setup();
        game.renderFrame(stats, -1);
        checkMemoryFrame();
        scene = 6;
        setup();
        game.renderFrame(stats, -1);
        checkMemoryFrame();
        scene = 0;
        setup();
        if ((cycles & 1) == 0) player.takeDamage();
        var input = Gdx.input.getInputProcessor();
        input.keyDown(com.badlogic.gdx.Input.Keys.F12);
        game.render();
        game.render();
        if (states != STATES.MENU) throw new AssertionError("F12");
        input.keyUp(com.badlogic.gdx.Input.Keys.ESCAPE);
        states = STATES.PLAY;
        game.renderFrame(stats, -1);
    }

    /** Сравниваем живые объекты только в одной и той же точке каждого цикла. */
    private void memoryCycle() {
        try {
            if (cycles == 0) {
                java.nio.file.Files.writeString(Path.of(PREFIX + "memory.csv"),
                        "cycles,heap_used,direct_bytes,texture_bytes,resets,inserts\n");
            }
            if (COMBAT) {
                scene = 0;
                setup();
                for (int i = 0; i < 50; i++) {
                    player.setFiring(true);
                    game.renderFrame(stats, .2f);
                    checkMemoryFrame();
                }
                // Исключаем случайный состав волны из сравнения живых объектов.
                setup();
                game.renderFrame(stats, -1);
            } else {
                reportCycle();
            }
            checkMemoryFrame();
            cycles++;
            if (cycles % 30 != 0 && cycles != CYCLES) return;
            glFinish();
            System.gc();
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
            long direct = ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class)
                    .stream().filter(b -> b.getName().equals("direct")).mapToLong(java.lang.management.BufferPoolMXBean::getMemoryUsed).sum();
            String row = cycles + "," + heap + "," + direct + "," + stats.textureBytes + "," + stats.resets
                    + "," + stats.misses;
            System.out.println(row);
            java.nio.file.Files.writeString(Path.of(PREFIX + "memory.csv"), row + "\n", java.nio.file.StandardOpenOption.APPEND);
            if (cycles == 60 || cycles == CYCLES / 2 || cycles == CYCLES) {
                var jcmd = Path.of(System.getProperty("java.home"), "bin", "jcmd").toString();
                for (String command : List.of("GC.class_histogram", "VM.native_memory")) {
                    var process = new ProcessBuilder(jcmd, Long.toString(ProcessHandle.current().pid()), command)
                            .redirectOutput(new File(PREFIX + command + "-" + cycles + ".txt")).start();
                    if (process.waitFor() != 0) throw new IllegalStateException(command);
                }
            }
            // Одинаковая фаза качества и чётность повреждений при сравнении двух половин.
            if (CYCLES >= 600 && CYCLES % 60 == 0) {
                if (cycles == CYCLES / 2) {
                    midpointHeap = heap;
                    midpointDirect = direct;
                    midpointTextures = stats.textureBytes;
                } else if (cycles == CYCLES && (heap > midpointHeap + 4L * 1024 * 1024
                        || direct > midpointDirect + 1024 * 1024 || stats.textureBytes > midpointTextures)) {
                    throw new AssertionError("Рост памяти после прогрева. Сравните гистограммы и CSV");
                }
            }
            if (cycles == CYCLES) Gdx.app.exit();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static final int SOAK=Integer.getInteger("galaxy.soakSeconds",0);
    private long startTime, nextSample;
    private int sample, frames;

    /** Длинная проверка циклов выделения текстур, смены качества и перезапуска боя. */
    private void soak() {
        long now=System.nanoTime();
        if (startTime==0) {
            startTime=now;
            nextSample=now+10_000_000_000L;
            rows.clear();
            rows.add("seconds,scene,detail,frames,heap_after_gc,direct_bytes,texture_bytes,resets,inserts,fallbacks");
            Gdx.graphics.setForegroundFPS(60);
            scene=3;
            setup();
        }
        game.renderFrame(stats,scene==0 ? 1f/60 : -1f);
        frames++;
        if (glGetError()!=0 || stats.fallbacks!=0) throw new AssertionError("Ошибка рендеринга");
        if (now<nextSample) return;
        System.gc();
        long direct=ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class)
                .stream().filter(b->b.getName().equals("direct")).mapToLong(java.lang.management.BufferPoolMXBean::getMemoryUsed).sum();
        long seconds=(now-startTime)/1_000_000_000L;
        var rt=Runtime.getRuntime();
        String row=seconds+","+scene+","+GameSettings.detail()+","+frames+","+(rt.totalMemory()-rt.freeMemory())
                +","+direct+","+stats.textureBytes+","+stats.resets+","+stats.misses+","+stats.fallbacks;
        rows.add(row);
        System.out.println(row);
        try {
            // Сам стенд не должен накапливать строки во время долгого прогона.
            if (sample == 0) java.nio.file.Files.write(Path.of("soak.csv"), rows);
            else java.nio.file.Files.write(Path.of("soak.csv"), rows, java.nio.file.StandardOpenOption.APPEND);
            rows.clear();
        }
        catch (IOException ex) { throw new UncheckedIOException(ex); }
        if (seconds>=SOAK) { Gdx.app.exit(); return; }
        nextSample+=10_000_000_000L;
        sample++;
        scene=switch(sample%6) {case 1,4->5; case 2,5->6; case 3->0; default->3;};
        preset=sample%3;
        applyPreset();
        setup();
    }

    private void applyPreset() {
        Gdx.app.getPreferences("GalaxyShooterSettings").putString("graphicsQuality", QUALITY[preset]);
        GameSettings.load();
    }

    private void setup() {
        restartRun();
        if (states != STATES.PLAY) throw new IllegalStateException("Не удалось начать бой");
        if (scene == 0) return;
        var random = new Random(42);
        var roles = ShipSpec.Role.values();
        for (int i = 0; i < LOAD[scene][0]; i++) {
            var enemy = new Enemy(new ShipSpec(roles[i % roles.length], 1 + i / roles.length % 3,
                    ShipSpec.Rarity.COMMON, Set.of(), ShipSpec.Boss.NONE, 0, random.nextLong()), 50);
            // Выводим корабли из-за верхней границы до начала измерений.
            for (int k = 70 + random.nextInt(115); k > 0; k--) enemy.update();
            enemies.add(enemy);
        }
        for (int i = 0; i < LOAD[scene][1]; i++)
            bullets.add(new Bullet(random.nextInt(360), random.nextInt(fieldWidth()), random.nextInt(HEIGHT), player.progress()));
        if (scene == LOAD.length-1) {
            for (int i=0; i<32; i++) {
                var enemy=enemies.get(i);
                var wreck=enemy.breakup();
                for (int tick=0; tick<i%16; tick++) wreck.update();
                explosions.add(wreck);
                var token=new PowerUp(i%16+1,random.nextInt(fieldWidth()),random.nextInt(HEIGHT));
                powerUps.add(token);
                pickupEffects.add(new PickupEffect(enemy.getX(),enemy.getY(),token.getColor()));
                if (i<8) texts.add(new Text(token.getX(),token.getY(),1700,"+50 AMMO",token.getColor()));
                EffectClockStep.tick();
            }
            player.setUp(true);
            player.setRight(true);
        }
        if (enemies.size() != LOAD[scene][0]) throw new AssertionError("Состав сцены изменился");
    }

    private static long gc(boolean time) {
        long sum = 0;
        for (var b : ManagementFactory.getGarbageCollectorMXBeans())
            sum += Math.max(0, time ? b.getCollectionTime() : b.getCollectionCount());
        return sum;
    }

    @Override public void render() {
        if (game.loading()) { game.render(); return; }
        if (CYCLES>0) { memoryCycle(); return; }
        if (SOAK>0) { soak(); return; }
        if (!started) { setup(); started=true; }
        if (frame == N) {
            times[N-1] = System.nanoTime() - previous;
            report();
            // Повторяем ту же неподвижную сцену, не перезапуская забег.
            if (SWEEP && scene > 0 && preset < QUALITY.length-1) {
                preset++;
                applyPreset();
                frame = -WARM;
            } else if (++scene == LOAD.length) {
                try { java.nio.file.Files.write(Path.of(SWEEP ? "quality.csv" : "baseline.csv"), rows); }
                catch (IOException e) { throw new UncheckedIOException(e); }
                Gdx.app.exit();
                return;
            } else {
                if (preset != 0) {
                    preset = 0;
                    applyPreset();
                }
                setup();
                frame = -WARM;
            }
        }
        if (frame == 0) {
            commands = 0;
            gcCount = gc(false);
            gcMs = gc(true);
            cpu = os.getProcessCpuTime();
            resets = stats.resets;
            misses = stats.misses;
            fallbacks = stats.fallbacks;
            simulation = overlay = uiTime = upload = bytes = heap = calls = 0;
        }
        long now = System.nanoTime();
        if (frame > 0) times[frame-1] = now - previous;
        previous = now;
        if (timer && frame >= 0) glBeginQuery(GL_TIME_ELAPSED, queries[frame]);
        // Один такт на кадр позволяет сравнивать одинаковую длительность боя на разных ПК.
        if (scene == 0) {
            mouseX = fieldWidth()/2;
            mouseY = 0;
            player.setFiring(true);
        }
        game.renderFrame(stats, scene == 0 ? 1f/60 : -1f);
        if (frame >= 0) {
            if (timer) glEndQuery(GL_TIME_ELAPSED);
            calls += stats.calls;
            commands += stats.commands;
            simulation += stats.simulation;
            overlay += stats.overlay;
            uiTime += stats.uiTime;
            upload += stats.upload;
            bytes += stats.bytes;
            Runtime rt = Runtime.getRuntime();
            heap = Math.max(heap, rt.totalMemory() - rt.freeMemory());
        }
        if (states != STATES.PLAY) throw new AssertionError("Выход из боя во время замера");
        frame++;
    }

    private void report() {
        long used = os.getProcessCpuTime() - cpu;
        long collections = gc(false) - gcCount, pause = gc(true) - gcMs;
        long gpu = 0;
        if (timer) for (int id : queries) gpu += glGetQueryObjectui64(id, GL_QUERY_RESULT);
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("Ошибка OpenGL");
        Arrays.sort(times);
        double total = Arrays.stream(times).sum();
        double slow = Arrays.stream(times, N-N/100, N).average().orElseThrow();
        String label = scene == 0 ? "live" : scene == LOAD.length-1 ? "effects" : LOAD[scene][0] + "x" + LOAD[scene][1];
        String row = String.format(Locale.ROOT,
                "%s,%.1f,%.1f,%.3f,%.3f,%.3f,%d,%d,%.2f,%.3f,%.3f,%.3f,%.3f,%.2f,%.2f,%.2f,%.1f,%d,%d,%d,%d,%d,%.4f",
                label, N*1e9/total, 1e9/slow, total/N/1e6, times[N*99/100-1]/1e6, times[N-1]/1e6,
                Arrays.stream(times).filter(t -> t > 1e9/60).count(), Arrays.stream(times).filter(t -> t > 1e9/30).count(),
                used/total, timer ? gpu/1e6/N : Double.NaN, simulation/1e6/N, overlay/1e6/N, upload/1e6/N,
                bytes/1048576.0/N, stats.textureBytes/1048576.0, (double)calls/N, heap/1048576.0, collections, pause,
                stats.resets-resets, stats.misses-misses, stats.fallbacks-fallbacks,uiTime/1e6/N);
        row += "," + GameSettings.detail() + "," + commands/N;
        rows.add(row);
        System.out.println(row);
    }

    @Override public void resize(int w, int h) { game.resize(w,h); }
    @Override public void dispose() {
        if (timer) glDeleteQueries(queries);
        game.dispose();
    }
}
