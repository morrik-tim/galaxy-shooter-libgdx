package com.mrtgames.core.save;

import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.coop.GameDataDirectory;

/** Читает тестовый профиль классами именно той версии, которая лежит в classpath стенда. */
public final class UpgradeProbe {
    public static void main(String[] args) throws Exception {
        if (!"true".equals(System.getProperty("galaxy.upgradeTest"))
                || System.getProperty("galaxy.dataDirectory") == null)
            throw new IllegalStateException("Нет изолированной папки стенда");
        GameDataDirectory.loadChannel();
        String channel = System.getProperty("galaxy.releaseChannel");
        int expected = switch (channel) {
            case "stable" -> 500;
            case "experimental" -> 600;
            default -> throw new AssertionError("Неизвестный канал " + channel);
        };
        verify(new ProgressSave(), expected);
        System.out.println(channel + " -> " + GameDataDirectory.profileName());
        int base = 500;
        for (String file : new String[]{"progress.sav", "experimental.sav", "stable.sav"}) {
            verify(new ProgressSave(GameDataDirectory.resolve(file)), base);
            System.out.println(file + " checkpoint and 3 score tables decoded");
            base += 100;
        }
    }

    private static void verify(ProgressSave save, int score) throws Exception {
        var checkpoint = save.checkpoint();
        if (checkpoint == null || checkpoint.waveNumber()!=21 || checkpoint.score()!=score-420
                || checkpoint.gameMode()!=GameMode.HARDCORE || checkpoint.ammo()!=70 || checkpoint.armor()!=2)
            throw new AssertionError("Потеря контрольной точки");
        for (var mode : new GameMode[]{GameMode.EASY,GameMode.NORMAL,GameMode.HARDCORE}) {
            var rows = save.scores().top(mode);
            if (rows.size()!=1 || rows.get(0).score()!=score++ || rows.get(0).wave()!=21
                    || !rows.get(0).name().equals("TestPilot"))
                throw new AssertionError("Потеря таблицы " + mode);
        }
    }
}
