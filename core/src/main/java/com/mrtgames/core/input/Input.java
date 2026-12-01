package com.mrtgames.core.input;

import com.badlogic.gdx.Gdx;
import com.mrtgames.core.main.GamePanel;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;

/** Совместимый обработчик событий AWT; переводит старые события клавиатуры и мыши в состояние игры. */
public class Input
implements KeyListener,
MouseListener,
MouseMotionListener {
    @Override
    public void keyTyped(KeyEvent key) {
    }

    @Override
    /** Запоминает нажатые направления, огонь, рывок и команды меню. */
    public void keyPressed(KeyEvent key) {
        int KeyCode = key.getKeyCode();
        if (KeyCode == 65) {
            GamePanel.player.setLeft(true);
        }
        if (KeyCode == 68) {
            GamePanel.player.setRight(true);
        }
        if (KeyCode == 32 && GamePanel.states != GamePanel.STATES.MENUDEF && GamePanel.states != GamePanel.STATES.MENU && GamePanel.states != GamePanel.STATES.GAMEEND && GamePanel.states != GamePanel.STATES.GAMEOVER) {
            GamePanel.player.setFiring(true);
        }
        if (KeyCode == 16) {
            GamePanel.setShiftTimer(System.nanoTime());
            GamePanel.player.setShifting(true);
        }
        if (KeyCode == 27 && GamePanel.states != GamePanel.STATES.MENUDEF && GamePanel.states != GamePanel.STATES.GAMEOVER && GamePanel.states != GamePanel.STATES.GAMEEND) {
            if (GamePanel.states == GamePanel.STATES.PLAY) {
                GamePanel.states = GamePanel.STATES.MENU;
            } else if (GamePanel.states == GamePanel.STATES.MENU) {
                GamePanel.states = GamePanel.STATES.PLAY;
            }
        }
        if (KeyCode == 10 && GamePanel.states != GamePanel.STATES.GAMEOVER && GamePanel.states != GamePanel.STATES.GAMEEND && !GamePanel.player.isDead()) {
            GamePanel.enter = true;
        }
        if (KeyCode == 82 && GamePanel.states != GamePanel.STATES.MENUDEF && GamePanel.states != GamePanel.STATES.PLAY) {
            GamePanel.res = true;
        }
        if (KeyCode == 8) {
            GamePanel.bksp = true;
        }
    }

    @Override
    /** Сбрасывает состояние отпущенных клавиш и выполняет команды, срабатывающие при отпускании. */
    public void keyReleased(KeyEvent key) {
        int j;
        int KeyCode = key.getKeyCode();
        if (KeyCode == 96) {
            GamePanel.enemies.clear();
        }
        if (KeyCode == 65) {
            GamePanel.player.setLeft(false);
        }
        if (KeyCode == 68) {
            GamePanel.player.setRight(false);
        }
        if (KeyCode == 32) {
            if (GamePanel.states != GamePanel.STATES.MENUDEF && GamePanel.states != GamePanel.STATES.MENU && GamePanel.states != GamePanel.STATES.GAMEEND && GamePanel.states != GamePanel.STATES.GAMEOVER) {
                GamePanel.player.setFiring(false);
            }
            GamePanel.setShiftTimer(0L);
        }
        if (KeyCode == 16) {
            GamePanel.player.setShifting(false);
        }
        if (KeyCode == 10 && GamePanel.states != GamePanel.STATES.GAMEOVER && GamePanel.states != GamePanel.STATES.GAMEEND) {
            if (GamePanel.player.isDead()) {
                // Этот блок намеренно ничего не делает; состояние экрана задаётся ниже.
            }
            GamePanel.enter = false;
            GamePanel.states = GamePanel.STATES.PLAY;
        }
        if (KeyCode == 82 && GamePanel.states != GamePanel.STATES.MENUDEF) {
            GamePanel.res = false;
            GamePanel.bullets.clear();
            GamePanel.explosions.clear();
            GamePanel.pickupEffects.clear();
            GamePanel.texts.clear();
            GamePanel.powerUps.clear();
            GamePanel.enemies.clear();
            GamePanel.player.setPowerLevel();
            GamePanel.player.setPower();
            GamePanel.player.setRequiredPower();
            GamePanel.player.setSpeed();
            for (j = 0; j < GamePanel.enemies.size(); ++j) {
                GamePanel.enemies.get(j).setDoubFDamage();
            }
            for (j = 0; j < GamePanel.enemies.size(); ++j) {
                GamePanel.enemies.get(j).setTripleFDamage();
            }
            GamePanel.setWaveStartTimer();
            GamePanel.setWaveStartTimerDiff();
            GamePanel.setWaveStart();
            GamePanel.setWaveNumber();
            GamePanel.player.setScore();
            GamePanel.player.setX();
            GamePanel.player.setY();
            GamePanel.player.setLives();
            GamePanel.enter = false;
            GamePanel.res = false;
            GamePanel.bksp = false;
            GamePanel.states = GamePanel.STATES.PLAY;
        }
        if (KeyCode == 97) {
            GamePanel.player.increasePower(1);
        }
        if (KeyCode == 98) {
            GamePanel.player.gainLife();
        }
        if (KeyCode == 99) {
            GamePanel.player.gainScore();
        }
        if (KeyCode == 100) {
            for (j = 0; j < GamePanel.enemies.size(); ++j) {
                GamePanel.enemies.get(j).setDoubDamage();
            }
        }
        if (KeyCode == 102) {
            for (j = 0; j < GamePanel.enemies.size(); ++j) {
                GamePanel.enemies.get(j).setTripleDamage();
            }
        }
        if (KeyCode == 101) {
            GamePanel.player.gainSpeed();
        }
        if (KeyCode == 8 && (GamePanel.states == GamePanel.STATES.MENUDEF || GamePanel.states == GamePanel.STATES.MENU || GamePanel.states == GamePanel.STATES.GAMEEND || GamePanel.states == GamePanel.STATES.GAMEOVER || GamePanel.states == GamePanel.STATES.PLAY)) {
            GamePanel.bksp = false;
            Gdx.app.exit();
        }
        if (KeyCode == 73) {
            GamePanel.i = true;
        }
        if (KeyCode == 76) {
            GamePanel.l = true;
        }
        if (KeyCode == 89) {
            GamePanel.y = true;
        }
    }

    @Override
    public void mouseClicked(MouseEvent e) {
    }

    @Override
    public void mousePressed(MouseEvent e) {
        if (e.getButton() == 1) {
            GamePanel.leftMouse = true;
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (e.getButton() == 1) {
            GamePanel.leftMouse = false;
        }
    }

    @Override
    public void mouseEntered(MouseEvent e) {
    }

    @Override
    public void mouseExited(MouseEvent e) {
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        GamePanel.mouseX = e.getX();
        GamePanel.mouseY = e.getY();
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        GamePanel.mouseX = e.getX();
        GamePanel.mouseY = e.getY();
    }
}
