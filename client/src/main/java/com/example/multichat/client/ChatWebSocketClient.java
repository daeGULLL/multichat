package com.example.multichat.client;

import com.example.multichat.common.ChatMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

public class ChatWebSocketClient implements WebSocket.Listener {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Consumer<ChatMessage> onMessage;
    private final Consumer<String> onStatus;
    private final StringBuilder textBuffer = new StringBuilder();
    private volatile WebSocket webSocket;
    private String room;
    private String sender;
    private String token;
    private String clientId;

    public ChatWebSocketClient(Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
        this.onMessage = onMessage;
        this.onStatus = onStatus;
    }

    public boolean isConnected() {
        return webSocket != null;
    }

    public CompletableFuture<Void> connect(String url, String room, String sender, String token, String clientId) {
        this.room = room;
        this.sender = sender;
        this.token = token;
        this.clientId = clientId;

        HttpClient client = HttpClient.newHttpClient();
        return client.newWebSocketBuilder()
                .buildAsync(URI.create(url), this)
                .thenAccept(ws -> {
                    this.webSocket = ws;
                    onStatus.accept("connected");
                    sendJoin();
                });
    }

    public void sendChat(String message) {
        send(withToken(new ChatMessage("message", room, sender, message, System.currentTimeMillis())));
    }

    public void sendVoteKick(String target) {
        ChatMessage vote = new ChatMessage("vote_kick", room, sender, "", System.currentTimeMillis());
        vote.setTarget(target);
        send(withToken(vote));
    }

    public void sendEmoji(String emoji) {
        ChatMessage payload = new ChatMessage("emoji", room, sender, "", System.currentTimeMillis());
        payload.setEmoji(emoji);
        send(withToken(payload));
    }

    public void disconnect() {
        WebSocket current = webSocket;
        if (current == null) {
            return;
        }
        send(withToken(new ChatMessage("leave", room, sender, "", System.currentTimeMillis())));
        current.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
        webSocket = null;
        onStatus.accept("disconnected");
    }

    private void sendJoin() {
        send(withToken(new ChatMessage("join", room, sender, "", System.currentTimeMillis())));
    }

    private ChatMessage withToken(ChatMessage message) {
        if (token != null && !token.isBlank()) {
            message.setToken(token);
        }
        message.setClientId(clientId);
        return message;
    }

    private void send(ChatMessage message) {
        WebSocket current = webSocket;
        if (current == null) {
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(message);
            current.sendText(payload, true);
        } catch (Exception ex) {
            onStatus.accept("send_error");
        }
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        textBuffer.append(data);
        if (last) {
            String payload = textBuffer.toString();
            textBuffer.setLength(0);
            try {
                ChatMessage message = objectMapper.readValue(payload, ChatMessage.class);
                onMessage.accept(message);
            } catch (Exception ex) {
                onStatus.accept("parse_error");
            }
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        onStatus.accept("error: " + error.getMessage());
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        this.webSocket = null;
        onStatus.accept("closed");
        return null;
    }
}
