package com.mrtgames.core.coop;

import com.mrtgames.core.entities.PowerUp;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.Loadout.Part;
import com.mrtgames.core.entities.player.progression.Loadout.Slot;
import com.mrtgames.core.save.ProgressSave;

import java.util.function.Supplier;

import static com.mrtgames.core.coop.GamePanel.*;

/** Нагрузка на реальном пути подбора, стрельбы и повторной загрузки временного профиля. */
public final class PayloadCheck {
    private PayloadCheck() {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(getGameMode() + " / " + message);
    }

    private record Flight(double kg, double thrust, double forward, double lateral, double speed) {
        static Flight read() {
            return new Flight(player.payloadKg(), player.thrustFactor(), player.forwardAcceleration(),
                    player.lateralAcceleration(), player.cruiseSpeed());
        }

        void heavierThan(Flight previous, double delta) {
            check(Math.abs(kg - previous.kg - delta) < 1e-8, "Изменение массы " + previous.kg + " → " + kg);
            check(thrust < previous.thrust && forward < previous.forward
                    && lateral < previous.lateral && speed < previous.speed, "Реакция на груз " + delta);
        }
    }

    public static void run(Supplier<ProgressSave> reopen) {
        for (var mode : GameMode.values()) {
            var panel = new GamePanel();
            panel.initializeRun(reopen.get());
            try {
                for (int i=0; i<GameMode.values().length && getSelectedMode()!=mode; i++) toggleSelectedMode();
                restartRun();
                float step = 1f / UPDATE_RATE;
                panel.advanceFrame(step);
                check(getGameMode()==mode, "Выбор сложности");
                var start = Flight.read();
                var cannon = Loadout.STOCK.with(Slot.NOSE, Part.CANNON);
                player.progress().equip(cannon);
                var equipped = Flight.read();
                equipped.heavierThan(start, 20);
                player.progress().equip(Loadout.STOCK);
                check(start.equals(Flight.read()), "Снятие орудия возвращает исходные параметры");
                player.progress().equip(cannon);

                powerUps.add(new PowerUp(PowerUp.TYPE_MISSILE, player.getX(), player.getY()));
                if (mode==GameMode.HARDCORE)
                    powerUps.add(new PowerUp(PowerUp.TYPE_AMMO, player.getX(), player.getY()));
                panel.advanceFrame(step);
                boolean finite = mode==GameMode.HARDCORE;
                var loaded = Flight.read();
                loaded.heavierThan(equipped, finite ? 14 : 10);
                check(player.missiles==2 && player.getAmmo()==(finite ? 540 : -1), "Подбор груза");

                player.setFiring(true);
                for (int i=0; i<60 && bullets.isEmpty(); i++) panel.advanceFrame(step);
                player.setFiring(false);
                check(bullets.size()==1 && player.getAmmo()==(finite ? 539 : -1), "Расход одного патрона");
                var fired = Flight.read();
                if (finite) loaded.heavierThan(fired, .1);
                else check(loaded.equals(fired), "Бесконечные патроны не меняют массу");

                saveProgress();
                panel.initializeRun(reopen.get());
                check(continueSavedRun() && getGameMode()==mode && player.missiles==2
                        && player.getAmmo()==(finite ? 539 : -1) && player.progress().loadout().equals(cannon)
                        && fired.equals(Flight.read()), "Полная нагрузка после чтения с диска");
                player.launchMissile();
                fired.heavierThan(Flight.read(), 10);
            } finally {
                panel.dispose();
            }
        }
    }
}
