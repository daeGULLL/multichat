package com.example.multichat.server.command;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.server.ChatWebSocketHandler;
import com.example.multichat.server.RoomRegistry;
import java.io.IOException;
import org.springframework.web.socket.WebSocketSession;

public interface ChatCommand {
    void execute(WebSocketSession session, ChatMessage payload, RoomRegistry registry, ChatWebSocketHandler handler) throws IOException;
}
