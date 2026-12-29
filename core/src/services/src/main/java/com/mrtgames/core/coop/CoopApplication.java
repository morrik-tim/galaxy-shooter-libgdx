package com.mrtgames.core.coop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.mrtgames.core.screens.menu.MainMenu;
import java.io.UncheckedIOException;

/** Окно остаётся открытым, а одиночная игра и сетевой бой по очереди владеют GamePanel. */
public final class CoopApplication extends ApplicationAdapter {
    private GalaxyShooterGame game;
    private CoopLobby lobby;
    private CoopLab match;
    private InputProcessor menuInput;

    @Override public void create() {
        game = new GalaxyShooterGame();
        game.create();
    }

    @Override public void render() {
        if (Gdx.graphics.getWidth() <= 0 || Gdx.graphics.getHeight() <= 0) return;
        if (match != null) {
            if (match.finished()) returnToMenu();
            else match.render();
        } else if (lobby != null) {
            game.drawLobby(lobby::draw);
            if (lobby.exit) {
                lobby.close();
                lobby = null;
                Gdx.input.setInputProcessor(menuInput);
                game.resumeMenu();
            } else if (lobby.start) {
                Gdx.input.setInputProcessor(null);
                lobby.room.inMatch = true;
                match = new CoopLab(lobby.room, lobby.host, game);
                try {
                    match.create();
                    match.startMatch();
                    resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
                } catch (UncheckedIOException failure) {
                    Gdx.app.error("Coop", "Cannot start match", failure);
                    returnToMenu();
                }
            }
        } else {
            game.render();
            if (Boolean.getBoolean("galaxy.smoke") && !game.loading()) {
                System.out.println("Galaxy Shooter ready " + GameVersion.VERSION);
                Gdx.app.exit();
            }
            if (MainMenu.coopRequested) {
                MainMenu.coopRequested = false;
                game.pause();
                menuInput = Gdx.input.getInputProcessor();
                lobby = new CoopLobby();
                Gdx.input.setInputProcessor(lobby);
            }
        }
    }

    private void returnToMenu() {
        dispose();
        match = null;
        lobby = null;
        menuInput = null;
        GamePanel.states = GamePanel.STATES.MENUDEF;
        create();
        game.resumeMenu();
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
    }

    @Override public void resize(int width, int height) {
        if (match != null) match.resize(width, height);
        else game.resize(width, height);
    }

    @Override public void pause() { if (match == null && game != null) game.pause(); }
    @Override public void resume() { if (game != null) game.resume(); }
    @Override public void dispose() {
        if (lobby != null) lobby.close();
        if (match != null) match.dispose();
        if (game != null) game.dispose();
    }
}
