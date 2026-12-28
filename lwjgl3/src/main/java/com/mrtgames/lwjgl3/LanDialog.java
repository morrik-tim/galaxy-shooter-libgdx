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
                        (ru ? "Проверьте соединение и код комнаты.\n"
                                : "Check your connection and room code.\n") + error.getMessage(),
                        "Galaxy Shooter Lab", JOptionPane.ERROR_MESSAGE);
                if (!(error instanceof java.io.IOException)) return;
            }
        }
    }

    private static String[] choose(boolean ru) throws SocketException {
        Object[] modes = {ru ? "Интернет" : "Internet", "LAN", ru ? "Назад" : "Back"};
        int mode = JOptionPane.showOptionDialog(null, ru ? "Выберите подключение" : "Choose connection",
                "Galaxy Shooter Lab", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, modes, modes[0]);
        if (mode < 0 || mode == 2) return null;
        if (mode == 0) {
            var code = new JTextField(12);
            Object[] items = {ru ? "Создайте комнату или введите код друга." : "Create a room or enter a friend's code.",
                    code, ru ? "Код появится в окне игры. Хост начинает бой клавишей Enter." :
                    "Share the code shown in the game. The host presses Enter to start."};
            Object[] choices = ru ? new String[]{"Создать", "Войти", "Назад"} : new String[]{"Host", "Join", "Back"};
            while (true) {
                int role = JOptionPane.showOptionDialog(null, items, "Galaxy Shooter Online",
                        JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
                if (role < 0 || role == 2) return null;
                if (role == 0) return new String[]{"", "host", "online"};
                String key = code.getText().strip().toUpperCase(java.util.Locale.ROOT);
                if (key.matches("[A-HJ-NP-Z2-9]{8}")) return new String[]{key, "join", "online"};
                items[0] = ru ? "Введите 8 символов кода комнаты" : "Enter the 8-character room code";
            }
        }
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
