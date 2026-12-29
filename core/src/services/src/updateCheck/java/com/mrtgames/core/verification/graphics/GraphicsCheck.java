package com.mrtgames.core.verification.graphics;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.mrtgames.core.coop.GalaxyShooterGame;
import com.mrtgames.core.coop.GameDataDirectory;
import java.nio.file.Path;
import static com.mrtgames.core.coop.GamePanel.*;

/** Скрытое окно с настоящим OpenGL. Тест запускается отдельно от проверок без экрана. */
public final class GraphicsCheck extends ApplicationAdapter {
    private final GalaxyShooterGame game = new GalaxyShooterGame();
    private int frame;
    private int waiting;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        Path directory = Path.of("").toAbsolutePath().normalize();
        check(directory.endsWith("graphics-check") && GameDataDirectory.resolve("progress.sav").getParent()
                .equals(directory), "Для теста нужна отдельная папка профиля");
        var config = new Lwjgl3ApplicationConfiguration();
        config.setInitialVisible(false);
        config.setDecorated(false);
        config.setWindowedMode(1920, 1080);
        config.setPreferencesConfig("prefs", Files.FileType.Local);
        new Lwjgl3Application(new GraphicsCheck(), config);
    }

    @Override public void create() {
        Gdx.app.getPreferences("GalaxyShooterSettings").putBoolean("fullscreen", false)
                .putBoolean("vsync", false).putInteger("music", 0).putInteger("effects", 0);
        com.mrtgames.core.coop.InterfaceCheck.checkLaunchReentry();
        ProjectileCheck.run();
        game.create();

    }

    @Override public void resize(int width, int height) { game.resize(width, height); }

    private boolean captured;
    @Override public void render() {
        if (game.loading()) {
            float before=game.loadProgress();
            game.render();
            float after=game.loadProgress();
            check(after>=before && after-before<=.021f,"Скачок индикатора");
            if (!captured && after>=.48f) {
                captured=true;
                var screen=com.badlogic.gdx.graphics.Pixmap.createFromFrameBuffer(0,0,
                        Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
                com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.local("launch.png"),screen,6,true);
                screen.dispose();
            }
            return;
        }
        if (frame == 0) {
            check(captured && game.loadProgress()==1,"Загрузка не завершена");
            restartRun();
            com.mrtgames.core.coop.ReplayCheck.run(game);
            ArsenalCheck.run();
            restartRun();
            player.addScore(1);
            com.mrtgames.core.coop.InterfaceCheck.checkReport(game);
            CombatEffectsCheck.run();
            new com.mrtgames.core.coop.InterfaceCheck(game).run();
            check(fieldWidth() == 1273, "Full HD");
            game.resize(480, 900);
            check(fieldWidth() == 410, "Портретная арена");
            game.resize(1920, 1080);
            check(Math.abs(player.getX() - fieldWidth() / 2) <= 1, "Центр корабля после изменения размера");
        }
        if (frame == 4 && getSavedProgress() == null) {
            check(++waiting < 300, "Первая волна не началась");
            game.render();
            return;
        }
        if (frame == 4) {
            stepToPause();
            requestRestart();
            check(states == STATES.CONFIRM_RESTART, "Подтверждение перезапуска");
        }
        if (frame == 7) {
            var input = Gdx.input.getInputProcessor();
            input.keyDown(Input.Keys.ESCAPE);
            input.keyUp(Input.Keys.ESCAPE);
            check(states == STATES.MENU, "Отмена перезапуска");
        }
        if (frame == 10) {
            var input = Gdx.input.getInputProcessor();
            input.keyDown(Input.Keys.ESCAPE);
            input.keyUp(Input.Keys.ESCAPE);
            check(states == STATES.PLAY, "Возврат в бой");
        }
        game.render();
        check(Gdx.gl.glGetError() == 0, "Ошибка OpenGL");
        if (++frame == 15) {
            System.out.println("Graphics checks passed");
            Gdx.app.exit();
        }
    }

    private static void stepToPause() {
        var input = Gdx.input.getInputProcessor();
        var checkpoint = getSavedProgress();
        check(checkpoint != null, "Контрольная точка до паузы");
        for (var screen : STATES.values()) {
            states = screen;
            input.keyDown(Input.Keys.R);
            input.keyUp(Input.Keys.R);
            check(states == screen && checkpoint == getSavedProgress(), "Клавиша R на экране " + screen);
        }
        states = STATES.PLAY;
        input.keyDown(Input.Keys.ESCAPE);
        input.keyUp(Input.Keys.ESCAPE);
        check(states == STATES.MENU, "Открытие паузы");
    }

    @Override public void dispose() { game.dispose(); }
}
