package com.mrtgames.core.launcher;

import javax.swing.*;
import java.awt.*;
import java.lang.reflect.InvocationTargetException;

/** Стилизованное уведомление до запуска LibGDX, когда профиль уже занят. */
final class LaunchDialog {
    private LaunchDialog() {}

    static void show(String heading, String message) {
        if (GraphicsEnvironment.isHeadless()) return;
        try {
            if (SwingUtilities.isEventDispatchThread()) open(heading, message);
            else SwingUtilities.invokeAndWait(() -> open(heading, message));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException | RuntimeException | LinkageError unavailable) {
            unavailable.printStackTrace();
        }
    }

    private static void open(String heading, String message) {
        var dialog = new JDialog((Frame)null, "Galaxy Shooter", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var icon = LaunchDialog.class.getResource("/com/mrtGames/res/img/logo-32.png");
        if (icon != null) dialog.setIconImage(new ImageIcon(icon).getImage());

        var panel = new JPanel(new GridBagLayout());
        var cyan = new Color(0x50DFF8);
        var navy = new Color(0x071429);
        panel.setBackground(navy);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x235378)),
                BorderFactory.createEmptyBorder(22, 32, 24, 32)));
        var row = new GridBagConstraints();
        row.gridx = 0;
        row.insets = new Insets(6, 0, 6, 0);
        panel.add(label("GALAXY SHOOTER", cyan, Font.BOLD, 14), row);
        panel.add(label(heading, Color.WHITE, Font.BOLD, 21), row);
        panel.add(label(message, new Color(0xBCCFE6), Font.PLAIN, 15), row);
        var close = new JButton("Закрыть");
        close.setBackground(cyan);
        close.setForeground(navy);
        close.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        close.setBorder(BorderFactory.createEmptyBorder(10, 48, 10, 48));
        close.addActionListener(event -> dialog.dispose());
        row.insets = new Insets(20, 0, 0, 0);
        panel.add(close, row);
        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(close);
        dialog.setResizable(false);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
    }

    private static JLabel label(String text, Color color, int style, int size) {
        var label = new JLabel(text);
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, style, size));
        return label;
    }
}
