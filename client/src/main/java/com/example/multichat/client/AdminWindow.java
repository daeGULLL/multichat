package com.example.multichat.client;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

public final class AdminWindow {
    private AdminWindow() {
    }

    public static void launch() {
        SwingUtilities.invokeLater(() -> {
            AdminClientPanel panel = new AdminClientPanel();
            JFrame frame = new JFrame("Multichat Admin");
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setMinimumSize(panel.getPreferredSize());
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
