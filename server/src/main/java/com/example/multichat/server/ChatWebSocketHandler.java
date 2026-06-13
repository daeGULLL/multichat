package com.example.multichat.server;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.common.EmojiCatalog;
import com.example.multichat.common.RoomMemberInfo;
import com.example.multichat.server.command.ChatCommand;
import com.example.multichat.server.command.EmojiCommand;
import com.example.multichat.server.command.JoinCommand;
import com.example.multichat.server.command.LeaveCommand;
import com.example.multichat.server.command.MessageCommand;
import com.example.multichat.server.command.VoteKickCommand;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {
    private static final Logger logger = LoggerFactory.getLogger(ChatWebSocketHandler.class);
    final ObjectMapper objectMapper = new ObjectMapper();
    final RoomRegistry roomRegistry;
    public final Map<String, Map<String, Set<String>>> voteRegistry = new ConcurrentHashMap<>();
    private final Map<String, ChatCommand> commandMap;

    public ChatWebSocketHandler(RoomRegistry roomRegistry) {
        this.roomRegistry = roomRegistry;
        this.commandMap = Map.of(
                "join", new JoinCommand(),
                "leave", new LeaveCommand(),
                "message", new MessageCommand(),
                "emoji", new EmojiCommand(),
                "vote_kick", new VoteKickCommand()
        );
    }

    @Override
    public void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        ChatMessage payload;
        String rawPayload = message.getPayload();
        if (rawPayload == null || rawPayload.trim().isEmpty()) {
            sendError(session, "empty_payload");
            return;
        }
        try {
            payload = objectMapper.readValue(rawPayload, ChatMessage.class);
        } catch (Exception ex) {
            logger.warn("Invalid JSON payload from session {}: {}", session.getId(), rawPayload);
            sendError(session, "invalid_json");
            return;
        }

        if (payload.getRoom() == null || payload.getRoom().isBlank()) {
            sendError(session, "room_required");
            return;
        }

        String type = payload.getType() == null ? "message" : payload.getType();
        ChatCommand command = commandMap.get(type);
        if (command == null) {
            sendError(session, "unknown_type");
            return;
        }
        command.execute(session, payload, roomRegistry, this);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        roomRegistry.removeSession(session);
    }



    
    public void kickTarget(String room, String targetClientId) throws IOException {
        Set<WebSocketSession> sessions = roomRegistry.getSessionsByClientId(room, targetClientId);
        if (sessions.isEmpty()) {
            broadcastSystem(room, "system", "kick failed: user not found");
            return;
        }

        roomRegistry.banClientId(room, targetClientId);
        broadcastSystem(room, "system", "member was kicked");
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                session.close(CloseStatus.NORMAL);
            }
        }
    }

    public void broadcastToRoom(String room, String sender, String message) throws IOException {
        ChatMessage outgoing = new ChatMessage(
                "message",
                room,
                sender == null ? "anonymous" : sender,
                message == null ? "" : message,
                System.currentTimeMillis()
        );
        broadcast(room, outgoing);
    }
    public void broadcastEmoji(WebSocketSession session, ChatMessage payload) throws IOException {
        String emoji = payload.getEmoji();
        if (!EmojiCatalog.isAllowed(emoji)) {
            sendError(session, "emoji_not_allowed");
            return;
        }
        ChatMessage outgoing = new ChatMessage(
                "emoji",
                payload.getRoom(),
                payload.getSender() == null ? "anonymous" : payload.getSender(),
                "",
                System.currentTimeMillis()
        );
        outgoing.setEmoji(emoji);
        broadcast(payload.getRoom(), outgoing);
    }
    public void broadcastSystem(String room, String sender, String action) throws IOException {
        String name = sender == null || sender.isBlank() ? "anonymous" : sender;
        ChatMessage outgoing = new ChatMessage(
                "system",
                room,
                "system",
                name + " " + action,
                System.currentTimeMillis()
        );
        broadcast(room, outgoing);
    }

    void broadcast(String room, ChatMessage message) throws IOException {
        Set<WebSocketSession> sessions = roomRegistry.getSessions(room);
        if (sessions.isEmpty()) {
            return;
        }
        String payload = objectMapper.writeValueAsString(message);
        TextMessage textMessage = new TextMessage(payload);
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                session.sendMessage(textMessage);
            }
        }
    }
    public void sendError(WebSocketSession session, String code) throws IOException {
        ChatMessage outgoing = new ChatMessage(
                "error",
                "",
                "system",
                code,
                System.currentTimeMillis()
        );
        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(outgoing)));
    }
}
