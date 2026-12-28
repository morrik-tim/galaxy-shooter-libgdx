package com.mrtgames.lwjgl3;

import com.mrtgames.core.main.CoopLab;
import com.mrtgames.core.ui.Lang;
import javax.swing.*;
import java.net.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.FutureTask;

final class LanDialog {
    private LanDialog() {}

    static void open() {
        boolean ru = Lang.code().equals("ru");
        while (true) {
            try {
                var choice = new FutureTask<String[]>(() -> choose(ru));
                SwingUtilities.invokeAndWait(choice);
                String[] args = choice.get();
                if (args == null) return;
                CoopLab.main(args);
                return;
            } catch (Exception error) {
                JOptionPane.showMessageDialog(null,
                        (ru ? "Не удалось открыть LAN. Проверьте адрес хоста и порт 35461.\n"
                                : "Could not open LAN. Check host address and port 35461.\n") + error.getMessage(),
                        "Galaxy Shooter Lab", JOptionPane.ERROR_MESSAGE);
                if (!(error instanceof java.io.IOException)) return;
            }
        }
    }

    private static String[] choose(boolean ru) throws SocketException {
        var addresses = new ArrayList<String>();
        for (var adapter : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!adapter.isUp()) continue;
            for (var ip : Collections.list(adapter.getInetAddresses()))
                if (ip instanceof Inet4Address && ip.isSiteLocalAddress()) addresses.add(ip.getHostAddress());
        }
        addresses.add("127.0.0.1");
        var field = new JComboBox<>(addresses.toArray(String[]::new));
        field.setEditable(true);
        var options = ru ? new String[]{"Создать", "Войти", "Назад"} : new String[]{"Host", "Join", "Back"};
        Object[] message = {
                ru ? "Защитите командира P1 · 2–4 игрока" : "Protect commander P1 · 2–4 players",
                ru ? "Для создания выберите свой IP. Для входа введите IP хоста." :
                        "Select your IP to host or enter the host IP to join.",
                field,
                ru ? "Только для доверенной локальной сети. Вход без пароля." :
                        "Trusted LAN only. Anyone on the network can join.",
                ru ? "Enter — начать бой, Esc — вернуться в игру." :
                        "Enter starts the battle. Esc returns to the game."
        };
        int role = JOptionPane.showOptionDialog(null, message, "Galaxy Shooter Lab / LAN",
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (role < 0 || role == 2) return null;
        return new String[]{field.getEditor().getItem().toString().trim(), role == 0 ? "host" : "join"};
    }
}
