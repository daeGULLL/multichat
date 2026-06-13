package com.example.multichat.client;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public final class ChatClientWindow {
    private ChatClientWindow() {
    }

    public static void launch() {
        SwingUtilities.invokeLater(() -> {
            ChatClientPanel panel = new ChatClientPanel();
            JFrame frame = new JFrame("Multichat Client");
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setMinimumSize(panel.getPreferredSize());
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    panel.shutdown();
                }
            });
            frame.setVisible(true);
        });
    }
}
