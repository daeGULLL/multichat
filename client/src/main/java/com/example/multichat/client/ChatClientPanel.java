package com.example.multichat.client;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.common.EmojiCatalog;
import com.example.multichat.common.RoomMemberInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;
import javax.swing.JSeparator;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Image;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.prefs.Preferences;
import java.util.StringJoiner;
import java.util.function.Supplier;

public class ChatClientPanel extends JPanel {
    private final JTextField urlField = new JTextField("ws://localhost:8080/ws", 26);
    private final JTextField nameField = new JTextField("guest", 10);
    private final JTextField roomField = new JTextField("lobby", 10);
    private final JTextField tokenField = new JTextField("", 14);
    private final JButton addRoomButton = new JButton("Add Room");
    private final JTabbedPane tabs = new JTabbedPane();
    private final Map<String, RoomTabPanel> roomTabs = new LinkedHashMap<>();
    private final DefaultListModel<RoomEntry> roomHistoryModel = new DefaultListModel<>();
    private final JList<RoomEntry> roomHistoryList = new JList<>(roomHistoryModel);
    private final JButton deleteRoomButton = new JButton("Delete");
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, ImageIcon> emojiCache = new HashMap<>();
    private final Preferences preferences = Preferences.userNodeForPackage(ChatClientPanel.class);
    private final String clientId = loadOrCreateClientId();

    public ChatClientPanel() {
        buildUi();
        wireActions();
        openRoom("lobby");
    }

    public void shutdown() {
        for (RoomTabPanel panel : roomTabs.values()) {
            panel.shutdown();
        }
    }

    private void buildUi() {
        setLayout(new BorderLayout(10, 10));
        setPreferredSize(new Dimension(1080, 700));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        JPanel topRow1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topRow1.add(new JLabel("Server"));
        topRow1.add(urlField);
        topRow1.add(new JLabel("Name"));
        topRow1.add(nameField);
        topRow1.add(new JLabel("Token"));
        topRow1.add(tokenField);

        JPanel topRow2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topRow2.add(new JLabel("Room"));
        topRow2.add(roomField);
        topRow2.add(addRoomButton);

        top.add(topRow1);
        top.add(Box.createVerticalStrut(4));
        top.add(new JSeparator());
        top.add(Box.createVerticalStrut(4));
        top.add(topRow2);

        add(top, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        add(buildRoomHistoryPanel(), BorderLayout.EAST);
    }

    private void wireActions() {
        addRoomButton.addActionListener(event -> openRoom(roomField.getText().trim()));
        roomField.addActionListener(event -> openRoom(roomField.getText().trim()));
        deleteRoomButton.addActionListener(event -> deleteSelectedRoomHistory());
        roomHistoryList.addListSelectionListener(event -> updateDeleteButtonState());
        roomHistoryList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1 && event.getClickCount() == 1) {
                    openRoomFromHistory(roomHistoryList.getSelectedValue());
                }
            }
        });
    }

    private JPanel buildRoomHistoryPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setPreferredSize(new Dimension(260, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JLabel title = new JLabel("Rooms");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));

        roomHistoryList.setCellRenderer(new RoomHistoryRenderer());
        roomHistoryList.setVisibleRowCount(16);

        JPanel header = new JPanel(new BorderLayout(6, 6));
        header.add(title, BorderLayout.NORTH);
        header.add(new JLabel("Visited rooms stay listed until deleted."), BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT));
        footer.add(deleteRoomButton);

        panel.add(header, BorderLayout.NORTH);
        panel.add(new JScrollPane(roomHistoryList), BorderLayout.CENTER);
        panel.add(footer, BorderLayout.SOUTH);
        updateDeleteButtonState();
        return panel;
    }

    private void closeRoomTab(String room) {
        RoomTabPanel panel = roomTabs.remove(room);
        if (panel == null) {
            return;
        }
        tabs.remove(panel);
        panel.shutdown();
        upsertRoomHistory(room, false);
    }

    private void openRoom(String room) {
        if (room.isEmpty()) {
            return;
        }
        upsertRoomHistory(room, false);
        RoomTabPanel existing = roomTabs.get(room);
        if (existing != null) {
            tabs.setSelectedComponent(existing);
            return;
        }

        Supplier<String> urlSupplier = () -> urlField.getText().trim();
        Supplier<String> nameSupplier = () -> {
            String value = nameField.getText().trim();
            return value.isEmpty() ? "guest" : value;
        };
        Supplier<String> tokenSupplier = () -> tokenField.getText().trim();

        RoomTabPanel panel = new RoomTabPanel(room, urlSupplier, nameSupplier, tokenSupplier, ()->closeRoomTab(room));
        roomTabs.put(room, panel);
        tabs.addTab(room, panel);
        tabs.setSelectedComponent(panel);
        panel.refreshMembers();
    }

    private void openRoomFromHistory(RoomEntry entry) {
        if (entry == null) {
            return;
        }

        String room = entry.getName();
        RoomTabPanel existing = roomTabs.get(room);
        if (existing != null) {
            tabs.setSelectedComponent(existing);
            return;
        }

        entry.setActive(false);
        roomHistoryList.repaint();

        Supplier<String> urlSupplier = () -> urlField.getText().trim();
        Supplier<String> nameSupplier = () -> {
            String value = nameField.getText().trim();
            return value.isEmpty() ? "guest" : value;
        };
        Supplier<String> tokenSupplier = () -> tokenField.getText().trim();

        RoomTabPanel panel = new RoomTabPanel(room, urlSupplier, nameSupplier, tokenSupplier, ()->closeRoomTab(room));
        roomTabs.put(room, panel);
        tabs.addTab(room, panel);
        tabs.setSelectedComponent(panel);
        panel.refreshMembers();
    }

    private void deleteSelectedRoomHistory() {
        RoomEntry selected = roomHistoryList.getSelectedValue();
        if (selected == null) {
            return;
        }
        String room = selected.getName();
        RoomTabPanel panel = roomTabs.remove(room);
        if (panel != null) {
            tabs.remove(panel);
            panel.shutdown();
        }
        roomHistoryModel.removeElement(selected);
        updateDeleteButtonState();
    }

    private void upsertRoomHistory(String room, boolean active) {
        RoomEntry existing = findRoomHistory(room);
        if (existing == null) {
            roomHistoryModel.addElement(new RoomEntry(room, active));
        } else {
            existing.setActive(active);
            roomHistoryList.repaint();
        }
    }

    private RoomEntry findRoomHistory(String room) {
        for (int i = 0; i < roomHistoryModel.size(); i++) {
            RoomEntry entry = roomHistoryModel.get(i);
            if (entry.getName().equalsIgnoreCase(room)) {
                return entry;
            }
        }
        return null;
    }

    private void setRoomActive(String room, boolean active) {
        RoomEntry entry = findRoomHistory(room);
        if (entry == null) {
            return;
        }
        entry.setActive(active);
        roomHistoryList.repaint();
    }

    private void updateDeleteButtonState() {
        deleteRoomButton.setEnabled(roomHistoryList.getSelectedValue() != null);
    }

    private static String toColorTag(boolean active) {
        return active ? "ACTIVE" : "inactive";
    }

    private class RoomHistoryRenderer extends DefaultListCellRenderer implements ListCellRenderer<Object> {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof RoomEntry entry) {
                label.setText(entry.getName());
                if (!isSelected) {
                    label.setForeground(entry.isActive() ? new Color(0, 128, 0) : Color.DARK_GRAY);
                }
                label.setToolTipText(entry.isActive() ? "connected" : "visited");
            }
            return label;
        }
    }

    private void refreshRooms() {
        // kept only for compatibility with existing action wiring; room history is local now
    }

    private String toMembersUrl(String wsUrl, String room) {
        String base = toHttpBase(wsUrl);
        return base.isEmpty() ? "" : base + "/admin/rooms/" + room + "/members";
    }

    private String toHttpBase(String wsUrl) {
        if (wsUrl == null || wsUrl.isBlank()) {
            return "";
        }
        try {
            URI uri = URI.create(wsUrl);
            String scheme = uri.getScheme();
            if (scheme == null) {
                return "";
            }
            String httpScheme = scheme.equals("wss") ? "https" : scheme.equals("ws") ? "http" : scheme;
            int port = uri.getPort();
            String host = uri.getHost();
            if (host == null) {
                return "";
            }
            StringJoiner base = new StringJoiner(":");
            base.add(httpScheme + "://" + host);
            if (port != -1) {
                base.add(String.valueOf(port));
            }
            return base.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    private String loadOrCreateClientId() {
        String existing = preferences.get("clientId", "");
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String created = UUID.randomUUID().toString();
        preferences.put("clientId", created);
        return created;
    }

    private class RoomTabPanel extends JPanel {
        private final String room;
        private final Supplier<String> urlSupplier;
        private final Supplier<String> nameSupplier;
        private final Supplier<String> tokenSupplier;
        private final Runnable onClose;
        private final ChatWebSocketClient client;
        private final JButton connectButton = new JButton("Connect");
        private final JButton closeButton = new JButton("Close Room");
        private final JLabel statusLabel = new JLabel("disconnected");
        private final JTextPane chatArea = new JTextPane();
        private final JTextField messageField = new JTextField(28);
        private final JButton sendButton = new JButton("Send");
        private final JButton voteKickButton = new JButton("Vote Kick");
        private final JComboBox<MemberEntry> memberCombo = new JComboBox<>();
        private final JButton refreshMembersButton = new JButton("Refresh Members");
        private final JPanel emojiPanel = new JPanel();

        private RoomTabPanel(String room,
                             Supplier<String> urlSupplier,
                             Supplier<String> nameSupplier,
                             Supplier<String> tokenSupplier,
                             Runnable onClose) {
            this.room = room;
            this.urlSupplier = urlSupplier;
            this.nameSupplier = nameSupplier;
            this.tokenSupplier = tokenSupplier;
            this.onClose = onClose;
            this.client = new ChatWebSocketClient(this::appendMessage, this::handleStatus);
            buildUi();
            wireActions();
            setConnectedState(false);
        }

        private void buildUi() {
            setLayout(new BorderLayout(10, 10));
            setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
            top.add(new JLabel("Room: " + room));
            top.add(connectButton);
            top.add(statusLabel);
            top.add(closeButton);

            chatArea.setEditable(false);
            JScrollPane scrollPane = new JScrollPane(chatArea);
            scrollPane.setPreferredSize(new Dimension(0, 280));

            JPanel messageRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            messageRow.add(new JLabel("Message"));
            messageRow.add(messageField);
            messageRow.add(sendButton);

            JPanel kickRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
            kickRow.add(new JLabel("Kick"));
            memberCombo.setPreferredSize(new Dimension(160, 26));
            kickRow.add(memberCombo);
            kickRow.add(voteKickButton);
            kickRow.add(refreshMembersButton);

            JPanel emojiContainer = new JPanel(new BorderLayout());
            emojiContainer.setBorder(BorderFactory.createTitledBorder("Emojis"));
            emojiPanel.setLayout(new BoxLayout(emojiPanel, BoxLayout.X_AXIS));
            emojiContainer.add(emojiPanel, BorderLayout.CENTER);
            buildEmojiButtons();

            JPanel south = new JPanel();
            south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
            messageRow.setAlignmentX(LEFT_ALIGNMENT);
            kickRow.setAlignmentX(LEFT_ALIGNMENT);
            emojiContainer.setAlignmentX(LEFT_ALIGNMENT);
            south.add(messageRow);
            south.add(kickRow);
            south.add(emojiContainer);

            add(top, BorderLayout.NORTH);
            add(scrollPane, BorderLayout.CENTER);
            add(south, BorderLayout.SOUTH);
        }

        private void wireActions() {
            connectButton.addActionListener(event -> toggleConnection());
            sendButton.addActionListener(event -> sendMessage());
            messageField.addActionListener(event -> sendMessage());
            closeButton.addActionListener(event -> onClose.run());
            voteKickButton.addActionListener(event -> voteKick());
            refreshMembersButton.addActionListener(event -> refreshMembers());
            memberCombo.addActionListener(event -> voteKickButton.setEnabled(client.isConnected() && memberCombo.getItemCount() > 0));
        }

        private void toggleConnection() {
            if (client.isConnected()) {
                client.disconnect();
                return;
            }

            String url = urlSupplier.get();
            if (url.isEmpty()) {
                statusLabel.setText("server required");
                return;
            }

            String sender = nameSupplier.get();
            String token = tokenSupplier.get();
            statusLabel.setText("connecting...");
            connectButton.setEnabled(false);
            client.connect(url, room, sender, token, clientId).whenComplete((ignored, ex) -> {
                SwingUtilities.invokeLater(() -> {
                    connectButton.setEnabled(true);
                    if (ex != null) {
                        statusLabel.setText("connect failed");
                        setConnectedState(false);
                        setRoomActive(room, false);
                    } else {
                        setRoomActive(room, true);
                        refreshMembers();
                    }
                });
            });
        }

        private void sendMessage() {
            String message = messageField.getText().trim();
            if (message.isEmpty()) {
                return;
            }
            client.sendChat(message);
            messageField.setText("");
            messageField.requestFocusInWindow();
        }

        private void voteKick() {
            MemberEntry selected = (MemberEntry) memberCombo.getSelectedItem();
            if (selected == null) {
                return;
            }
            client.sendVoteKick(selected.getClientId());
            refreshMembers();
        }

        private void refreshMembers() {
            String url = toMembersUrl(urlSupplier.get(), room);
            if (url.isEmpty()) {
                return;
            }

            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
            client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(HttpResponse::body)
                    .thenAccept(this::updateMembers)
                    .exceptionally(ex -> {
                        SwingUtilities.invokeLater(() -> memberCombo.setModel(new javax.swing.DefaultComboBoxModel<>(new MemberEntry[]{new MemberEntry("", "failed")})));
                        return null;
                    });
        }

        private void updateMembers(String body) {
            try {
                RoomMemberInfo[] members = objectMapper.readValue(body, RoomMemberInfo[].class);
                List<MemberEntry> filtered = new ArrayList<>();
                for (RoomMemberInfo member : members) {
                    if (member != null && !clientId.equals(member.getClientId())) {
                        filtered.add(new MemberEntry(member.getClientId(), member.getName()));
                    }
                }
                SwingUtilities.invokeLater(() -> {
                    memberCombo.setModel(new javax.swing.DefaultComboBoxModel<>(filtered.toArray(new MemberEntry[0])));
                    voteKickButton.setEnabled(client.isConnected() && memberCombo.getItemCount() > 0);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> memberCombo.setModel(new javax.swing.DefaultComboBoxModel<>(new MemberEntry[]{new MemberEntry("", "invalid")})));
            }
        }

        private void handleStatus(String status) {
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText(status);
                setConnectedState(client.isConnected());
                setRoomActive(room, client.isConnected());
                if (client.isConnected()) {
                    refreshMembers();
                }
            });
        }

        private void setConnectedState(boolean connected) {
            connectButton.setText(connected ? "Disconnect" : "Connect");
            messageField.setEnabled(connected);
            sendButton.setEnabled(connected);
            voteKickButton.setEnabled(connected && memberCombo.getItemCount() > 0);
            refreshMembersButton.setEnabled(connected);
        }

        private void appendMessage(ChatMessage message) {
            SwingUtilities.invokeLater(() -> {
                if ("emoji".equals(message.getType())) {
                    appendEmojiLine(message);
                } else {
                    String line;
                    if ("message".equals(message.getType())) {
                        line = "[" + message.getRoom() + "] " + message.getSender() + ": " + message.getMessage();
                    } else if ("system".equals(message.getType())) {
                        line = "[system] " + message.getMessage();
                    } else if ("error".equals(message.getType())) {
                        line = "[error] " + message.getMessage();
                    } else {
                        line = "[" + message.getType() + "] " + message.getMessage();
                    }
                    appendText(line + "\n");
                }
            });
        }

        private void buildEmojiButtons() {
            emojiPanel.removeAll();
            for (String emoji : EmojiCatalog.list()) {
                ImageIcon icon = loadEmojiIcon(emoji, 24);
                JButton button = icon == null ? new JButton(emoji) : new JButton(icon);
                button.setToolTipText(emoji);
                button.addActionListener(event -> client.sendEmoji(emoji));
                emojiPanel.add(button);
            }
        }

        private void appendEmojiLine(ChatMessage message) {
            String sender = message.getSender() == null ? "anonymous" : message.getSender();
            appendText("[" + message.getRoom() + "] " + sender + ": ");
            ImageIcon icon = loadEmojiIcon(message.getEmoji(), 20);
            if (icon != null) {
                StyledDocument doc = chatArea.getStyledDocument();
                SimpleAttributeSet attrs = new SimpleAttributeSet();
                StyleConstants.setIcon(attrs, icon);
                try {
                    doc.insertString(doc.getLength(), " ", attrs);
                } catch (BadLocationException ex) {
                    appendText("[" + message.getEmoji() + "]");
                }
            } else {
                appendText("[" + message.getEmoji() + "]");
            }
            appendText("\n");
        }

        private void appendText(String text) {
            StyledDocument doc = chatArea.getStyledDocument();
            try {
                doc.insertString(doc.getLength(), text, null);
                chatArea.setCaretPosition(doc.getLength());
            } catch (BadLocationException ex) {
                // Ignore append failures.
            }
        }

        private ImageIcon loadEmojiIcon(String emoji, int size) {
            if (emoji == null || emoji.isBlank()) {
                return null;
            }
            String key = emoji + "@" + size;
            ImageIcon cached = emojiCache.get(key);
            if (cached != null) {
                return cached;
            }

            String baseUrl = toHttpBase(urlSupplier.get());
            if (baseUrl.isEmpty()) {
                return null;
            }
            String url = baseUrl + "/emojis/" + EmojiCatalog.fileName(emoji);
            try {
                ImageIcon raw = new ImageIcon(new URL(url));
                if (raw.getIconWidth() <= 0) {
                    return null;
                }
                Image scaled = raw.getImage().getScaledInstance(size, size, Image.SCALE_SMOOTH);
                ImageIcon icon = new ImageIcon(scaled);
                emojiCache.put(key, icon);
                return icon;
            } catch (Exception ex) {
                return null;
            }
        }

        private void shutdown() {
            client.disconnect();
            setRoomActive(room, false);
        }

        private class MemberEntry {
            private final String clientId;
            private final String name;

            private MemberEntry(String clientId, String name) {
                this.clientId = clientId;
                this.name = name;
            }

            private String getClientId() {
                return clientId;
            }

            @Override
            public String toString() {
                return name;
            }
        }
    }

    private static class RoomEntry {
        private final String name;
        private boolean active;

        private RoomEntry(String name, boolean active) {
            this.name = name;
            this.active = active;
        }

        public String getName() {
            return name;
        }

        public boolean isActive() {
            return active;
        }

        public void setActive(boolean active) {
            this.active = active;
        }

        @Override
        public String toString() {
            return name;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof RoomEntry other)) {
                return false;
            }
            return name.equalsIgnoreCase(other.name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name.toLowerCase());
        }
    }
}
