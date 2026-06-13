package com.example.multichat.client;

import com.example.multichat.common.RoomInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

public class AdminClientPanel extends JPanel {
    private final JTextField serverField = new JTextField("http://localhost:8080", 26);
    private final JButton refreshButton = new JButton("Refresh");
    private final JList<String> roomList = new JList<>();
    private final JLabel statusLabel = new JLabel("idle");
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AdminClientPanel() {
        buildUi();
        wireActions();
    }

    private void buildUi() {
        setLayout(new BorderLayout(10, 10));
        setPreferredSize(new Dimension(520, 420));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Server"));
        top.add(serverField);
        top.add(refreshButton);
        top.add(statusLabel);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(roomList), BorderLayout.CENTER);
    }

    private void wireActions() {
        refreshButton.addActionListener(event -> refreshRooms());
    }

    private void refreshRooms() {
        String server = serverField.getText().trim();
        if (server.isEmpty()) {
            statusLabel.setText("server required");
            return;
        }

        String url = server + "/admin/rooms";
        statusLabel.setText("loading...");
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(HttpResponse::body)
                .thenAccept(this::updateRoomList)
                .exceptionally(ex -> {
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("failed");
                        roomList.setListData(new String[]{"failed to load"});
                    });
                    return null;
                });
    }

    private void updateRoomList(String body) {
        try {
            RoomInfo[] rooms = objectMapper.readValue(body, RoomInfo[].class);
            List<String> entries = new ArrayList<>();
            for (RoomInfo info : rooms) {
                entries.add(info.getRoom() + " (" + info.getCount() + ")");
            }
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText("ok");
                roomList.setListData(entries.toArray(new String[0]));
            });
        } catch (Exception ex) {
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText("invalid response");
                roomList.setListData(new String[]{"invalid response"});
            });
        }
    }
}
