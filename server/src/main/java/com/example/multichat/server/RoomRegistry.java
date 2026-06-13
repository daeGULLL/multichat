package com.example.multichat.server;

import com.example.multichat.common.RoomInfo;
import com.example.multichat.common.RoomMemberInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Component
public class RoomRegistry {
    private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> sessionRooms = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Set<WebSocketSession>>> roomSenders = new ConcurrentHashMap<>();
    private final Map<String, Map<String, RoomMemberInfo>> roomMembers = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Set<WebSocketSession>>> roomClientSessions = new ConcurrentHashMap<>();
    private final Map<String, String> sessionSenders = new ConcurrentHashMap<>();
    private final Map<String, String> sessionClientIds = new ConcurrentHashMap<>();
    private final Map<String, String> roomTokens = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> roomBannedClientIds = new ConcurrentHashMap<>();

    public boolean canJoin(String room, String sender, String token, String clientId) {
        String normalizedSender = normalizeSender(sender);
        String normalizedClientId = normalizeClientId(clientId);
        if (normalizedClientId.isEmpty()) {
            return false;
        }
        if (isClientBanned(room, normalizedClientId)) {
            return false;
        }
        if (isSenderPresent(room, normalizedSender)) {
            return false;
        }
        String existingToken = roomTokens.get(room);
        if (existingToken == null) {
            return true;
        }
        return existingToken.equals(normalizeToken(token));
    }

    public synchronized void join(WebSocketSession session, String room, String sender, String token, String clientId) {
        String normalized = normalizeSender(sender);
        String normalizedToken = normalizeToken(token);
        String normalizedClientId = normalizeClientId(clientId);
        Set<WebSocketSession> roomSessions = rooms.computeIfAbsent(room, key -> ConcurrentHashMap.newKeySet());
        boolean firstMember = roomSessions.isEmpty();
        roomSessions.add(session);
        sessionRooms.computeIfAbsent(session.getId(), key -> ConcurrentHashMap.newKeySet()).add(room);
        sessionSenders.put(session.getId(), normalized);
        sessionClientIds.put(session.getId(), normalizedClientId);
        roomSenders
                .computeIfAbsent(room, key -> new ConcurrentHashMap<>())
                .computeIfAbsent(normalized, key -> ConcurrentHashMap.newKeySet())
                .add(session);
        roomMembers
            .computeIfAbsent(room, key -> new ConcurrentHashMap<>())
            .put(normalizedClientId, new RoomMemberInfo(normalizedClientId, normalized));
        roomClientSessions
            .computeIfAbsent(room, key -> new ConcurrentHashMap<>())
            .computeIfAbsent(normalizedClientId, key -> ConcurrentHashMap.newKeySet())
            .add(session);
        if (firstMember && !normalizedToken.isEmpty()) {
            roomTokens.put(room, normalizedToken);
        }
    }

    public synchronized void leave(WebSocketSession session, String room) {
        removeSessionFromRoom(room, session);
        Set<String> roomsForSession = sessionRooms.get(session.getId());
        if (roomsForSession != null) {
            roomsForSession.remove(room);
        }
        removeSessionFromSender(room, session);
        String clientId = sessionClientIds.get(session.getId());
        if (clientId != null) {
            removeSessionFromClientId(room, session, clientId);
        }
    }

    public synchronized void removeSession(WebSocketSession session) {
        Set<String> roomsForSession = sessionRooms.remove(session.getId());
        String sender = sessionSenders.remove(session.getId());
        String clientId = sessionClientIds.remove(session.getId());
        if (roomsForSession == null) {
            return;
        }

        for (String room : roomsForSession) {
            removeSessionFromRoom(room, session);
            if (sender != null) {
                removeSessionFromSender(room, session, sender);
            }
            if (clientId != null) {
                removeSessionFromClientId(room, session, clientId);
            }
        }
    }

    public Set<WebSocketSession> getSessions(String room) {
        return rooms.getOrDefault(room, Collections.emptySet());
    }

    public Set<WebSocketSession> getSessionsBySender(String room, String sender) {
        Map<String, Set<WebSocketSession>> senders = roomSenders.get(room);
        if (senders == null) {
            return Collections.emptySet();
        }
        return senders.getOrDefault(normalizeSender(sender), Collections.emptySet());
    }

    public Set<WebSocketSession> getSessionsByClientId(String room, String clientId) {
        Map<String, Set<WebSocketSession>> byClientId = roomClientSessions.get(room);
        if (byClientId == null) {
            return Collections.emptySet();
        }
        return byClientId.getOrDefault(normalizeClientId(clientId), Collections.emptySet());
    }

    public List<RoomMemberInfo> getMembers(String room, String excludingClientId) {
        Map<String, RoomMemberInfo> members = roomMembers.get(room);
        if (members == null) {
            return List.of();
        }
        String normalizedExclude = normalizeClientId(excludingClientId);
        List<RoomMemberInfo> values = new ArrayList<>();
        for (RoomMemberInfo member : members.values()) {
            if (!member.getClientId().equals(normalizedExclude)) {
                values.add(member);
            }
        }
        values.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return values;
    }

    public String getRoomToken(String room) {
        return roomTokens.get(room);
    }

    public synchronized void banClientId(String room, String clientId) {
        String normalized = normalizeClientId(clientId);
        if (normalized.isEmpty()) {
            return;
        }
        roomBannedClientIds.computeIfAbsent(room, key -> ConcurrentHashMap.newKeySet()).add(normalized);
    }

    public List<RoomInfo> getRoomInfo() {
        List<RoomInfo> info = new ArrayList<>();
        for (Map.Entry<String, Set<WebSocketSession>> entry : rooms.entrySet()) {
            info.add(new RoomInfo(entry.getKey(), entry.getValue().size()));
        }
        info.sort((a, b) -> a.getRoom().compareToIgnoreCase(b.getRoom()));
        return info;
    }

    private void removeSessionFromRoom(String room, WebSocketSession session) {
        Set<WebSocketSession> sessions = rooms.get(room);
        if (sessions == null) {
            return;
        }
        sessions.remove(session);
        if (sessions.isEmpty()) {
            rooms.remove(room);
        }
    }

    private void removeSessionFromSender(String room, WebSocketSession session) {
        String sender = sessionSenders.get(session.getId());
        if (sender != null) {
            removeSessionFromSender(room, session, sender);
        }
    }

    private void removeSessionFromSender(String room, WebSocketSession session, String sender) {
        Map<String, Set<WebSocketSession>> senders = roomSenders.get(room);
        if (senders == null) {
            return;
        }
        Set<WebSocketSession> sessions = senders.get(sender);
        if (sessions == null) {
            return;
        }
        sessions.remove(session);
        if (sessions.isEmpty()) {
            senders.remove(sender);
        }
        if (senders.isEmpty()) {
            roomSenders.remove(room);
            roomTokens.remove(room);
        }
    }

    private void removeSessionFromClientId(String room, WebSocketSession session, String clientId) {
        Map<String, Set<WebSocketSession>> sessionsByClientId = roomClientSessions.get(room);
        if (sessionsByClientId != null) {
            Set<WebSocketSession> sessions = sessionsByClientId.get(clientId);
            if (sessions != null) {
                sessions.remove(session);
                if (sessions.isEmpty()) {
                    sessionsByClientId.remove(clientId);
                }
            }
            if (sessionsByClientId.isEmpty()) {
                roomClientSessions.remove(room);
            }
        }

        Map<String, RoomMemberInfo> members = roomMembers.get(room);
        if (members != null) {
            members.remove(clientId);
            if (members.isEmpty()) {
                roomMembers.remove(room);
            }
        }
    }

    private String normalizeSender(String sender) {
        if (sender == null || sender.isBlank()) {
            return "anonymous";
        }
        return sender.trim();
    }

    private String normalizeToken(String token) {
        if (token == null) {
            return "";
        }
        return token.trim();
    }

    private String normalizeClientId(String clientId) {
        if (clientId == null) {
            return "";
        }
        return clientId.trim();
    }

    private boolean isSenderPresent(String room, String sender) {
        Map<String, Set<WebSocketSession>> senders = roomSenders.get(room);
        if (senders == null) {
            return false;
        }
        Set<WebSocketSession> sessions = senders.get(sender);
        return sessions != null && !sessions.isEmpty();
    }

    private boolean isClientBanned(String room, String clientId) {
        Set<String> banned = roomBannedClientIds.get(room);
        return banned != null && banned.contains(clientId);
    }
}
