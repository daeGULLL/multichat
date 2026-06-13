package com.example.multichat.server.command;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.common.EmojiCatalog;
import com.example.multichat.server.ChatWebSocketHandler;
import com.example.multichat.server.RoomRegistry;
import java.io.IOException;
import org.springframework.web.socket.WebSocketSession;

public class EmojiCommand implements ChatCommand {
    @Override
    public void execute(WebSocketSession session, ChatMessage payload, RoomRegistry registry, ChatWebSocketHandler handler) throws IOException {
        String emoji = payload.getEmoji();
        if (!EmojiCatalog.isAllowed(emoji)) {
            handler.sendError(session, "emoji_not_allowed");
            return;
        }
        handler.broadcastEmoji(session, payload);
    }
}
