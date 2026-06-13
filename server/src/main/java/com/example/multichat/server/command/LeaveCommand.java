package com.example.multichat.server.command;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.server.ChatWebSocketHandler;
import com.example.multichat.server.RoomRegistry;
import java.io.IOException;
import org.springframework.web.socket.WebSocketSession;

public class LeaveCommand implements ChatCommand {
    @Override
    public void execute(WebSocketSession session, ChatMessage payload, RoomRegistry registry, ChatWebSocketHandler handler) throws IOException {
        String room = payload.getRoom();
        String sender = payload.getSender();
        registry.leave(session, room);
        handler.broadcastSystem(room, sender, "left");
    }
}
