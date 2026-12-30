package com.mrtgames.core.launcher;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Preferences;
import com.badlogic.gdx.files.FileHandle;
import java.awt.*;
import java.nio.file.Path;
import java.util.Locale;
import javax.swing.*;

/** Первый запуск: короткое уведомление о правилах и диагностике. */
final class ConsentDialog {
    private static final String KEY = "legalConsentV1";

    private ConsentDialog() {}

    static boolean ensureAccepted() {
        if (GraphicsEnvironment.isHeadless() || Integer.getInteger("galaxy.testPilot", 0) > 0) return true;
        Path file = Path.of(System.getProperty("user.home"), ".prefs", "GalaxyShooterSettings");
        var prefs = new Lwjgl3Preferences(new FileHandle(file.toFile()));
        if (prefs.getBoolean(KEY, false)) return true;
        boolean accepted = show();
        if (accepted) prefs.putBoolean(KEY, true).flush();
        return accepted;
    }

    private static boolean show() {
        final boolean russian = Locale.getDefault().getLanguage().equalsIgnoreCase("ru");
        final boolean[] accepted = {false};
        Runnable task = () -> {
            var dialog = new JDialog((Frame) null, russian ? "Galaxy Shooter · условия" : "Galaxy Shooter · terms", true);
            dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            var panel = new JPanel(new GridBagLayout());
            panel.setBackground(new Color(0x071429));
            panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x235378)),
                    BorderFactory.createEmptyBorder(20, 26, 20, 26)));
            var row = new GridBagConstraints();
            row.gridx = 0;
            row.fill = GridBagConstraints.HORIZONTAL;
            row.weightx = 1;
            row.insets = new Insets(5, 0, 5, 0);
            panel.add(label("GALAXY SHOOTER", new Color(0x50DFF8), Font.BOLD, 15), row);
            panel.add(label(russian ? "Перед началом игры ознакомьтесь с условиями" : "Please review these terms before playing",
                    Color.WHITE, Font.BOLD, 19), row);
            String text = russian
                    ? "Игра сохраняет настройки и прогресс локально. Автоматические отчёты об ошибках выключены по умолчанию. Если включить их в настройках, на сервер отправляются только версия, тип сбоя, ОС, Java и место ошибки — без сохранений, паролей, токенов и содержимого пользовательских файлов."
                    : "The game stores settings and progress locally. Automatic crash reports are off by default. If enabled in Settings, only the version, error type, OS, Java version and code location are sent — never saves, passwords, tokens or user files.";
            var area = new JTextArea(text, 5, 48);
            area.setWrapStyleWord(true);
            area.setLineWrap(true);
            area.setEditable(false);
            area.setForeground(new Color(0xBCCFE6));
            area.setBackground(new Color(0x071429));
            area.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            panel.add(area, row);
            var check = new JCheckBox(russian ? "Я принимаю условия использования игры" : "I accept the game terms");
            check.setForeground(Color.WHITE);
            check.setBackground(new Color(0x071429));
            panel.add(check, row);
            var buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.setOpaque(false);
            var exit = new JButton(russian ? "Выйти" : "Exit");
            var accept = new JButton(russian ? "Принять и продолжить" : "Accept and continue");
            accept.setEnabled(false);
            check.addActionListener(event -> accept.setEnabled(check.isSelected()));
            exit.addActionListener(event -> dialog.dispose());
            accept.addActionListener(event -> { accepted[0] = true; dialog.dispose(); });
            buttons.add(exit);
            buttons.add(accept);
            panel.add(buttons, row);
            dialog.setContentPane(panel);
            dialog.getRootPane().setDefaultButton(accept);
            dialog.setResizable(false);
            dialog.pack();
            dialog.setLocationRelativeTo(null);
            dialog.setVisible(true);
        };
        try {
            if (SwingUtilities.isEventDispatchThread()) task.run();
            else SwingUtilities.invokeAndWait(task);
        } catch (Exception unavailable) {
            return false;
        }
        return accepted[0];
    }

    private static JLabel label(String text, Color color, int style, int size) {
        var label = new JLabel(text);
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, style, size));
        return label;
    }
}
