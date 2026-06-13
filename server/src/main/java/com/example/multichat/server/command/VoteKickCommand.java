package com.example.multichat.server.command;

import com.example.multichat.common.ChatMessage;
import com.example.multichat.server.ChatWebSocketHandler;
import com.example.multichat.server.RoomRegistry;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.socket.WebSocketSession;

public class VoteKickCommand implements ChatCommand {
    @Override
    public void execute(WebSocketSession session, ChatMessage payload, RoomRegistry registry, ChatWebSocketHandler handler) throws IOException {
        String room = payload.getRoom();
        String targetClientId = payload.getTarget();
        if (targetClientId == null || targetClientId.isBlank()) {
            handler.sendError(session, "target_required");
            return;
        }

        String selfClientId = payload.getClientId() == null ? "" : payload.getClientId().trim();
        if (!selfClientId.isEmpty() && targetClientId.trim().equalsIgnoreCase(selfClientId)) {
            handler.sendError(session, "cannot_kick_self");
            return;
        }

        String sessionId = session.getId();
        synchronized (handler.voteRegistry) {
            Map<String, Set<String>> roomVotes = handler.voteRegistry.computeIfAbsent(room, key -> new ConcurrentHashMap<>());
            Set<String> voters = roomVotes.computeIfAbsent(targetClientId, key -> ConcurrentHashMap.newKeySet());
            if (!voters.add(sessionId)) {
                handler.sendError(session, "already_voted");
                return;
            }

            int total = registry.getSessions(room).size();
            int threshold = Math.max(2, (total / 2) + 1);
            int votes = voters.size();

            handler.broadcastSystem(room, payload.getSender(), "voted to kick member (" + votes + "/" + threshold + ")");

            if (votes >= threshold) {
                handler.kickTarget(room, targetClientId);
                roomVotes.remove(targetClientId);
            }
        }
    }
}
