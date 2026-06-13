package com.example.multichat.server.command;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.server.ChatWebSocketHandler;
import com.example.multichat.server.RoomRegistry;
import java.io.IOException;
import org.springframework.web.socket.WebSocketSession;

public class JoinCommand implements ChatCommand {
    @Override
    public void execute(WebSocketSession session, ChatMessage payload, RoomRegistry registry, ChatWebSocketHandler handler) throws IOException {
        String room = payload.getRoom();
        String sender = payload.getSender();
        String token = payload.getToken();
        String clientId = payload.getClientId();

        if (!registry.canJoin(room, sender, token, clientId)) {
            if (registry.getRoomToken(room) != null && !registry.getRoomToken(room).equals(token == null ? "" : token.trim())) {
                handler.sendError(session, "invalid_token");
                return;
            }
            handler.sendError(session, "name_taken");
            return;
        }

        registry.join(session, room, sender, token, clientId);
        handler.broadcastSystem(room, sender, "joined");
    }
}
