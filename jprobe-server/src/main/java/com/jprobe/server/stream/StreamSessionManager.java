package com.jprobe.server.stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.server.ws.WebSocketSendCoordinator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Console WebSocket 会话与 watch 流路由。
 */
@Component
public class StreamSessionManager {

    private static final Logger log = LoggerFactory.getLogger(StreamSessionManager.class);

    private final ObjectMapper objectMapper;
    private final WebSocketSendCoordinator sendCoordinator;
    private final Map<String, WebSocketSession> consoleSessions = new ConcurrentHashMap<>();
    private final Map<String, String> watchToConsole = new ConcurrentHashMap<>();

    public StreamSessionManager(ObjectMapper objectMapper, WebSocketSendCoordinator sendCoordinator) {
        this.objectMapper = objectMapper;
        this.sendCoordinator = sendCoordinator;
    }

    public void registerConsole(String consoleSessionId, WebSocketSession session) {
        consoleSessions.put(consoleSessionId, session);
    }

    public void unregisterConsole(String consoleSessionId) {
        WebSocketSession session = consoleSessions.remove(consoleSessionId);
        if (session != null) {
            sendCoordinator.removeSession(session);
        }
        watchToConsole.entrySet().removeIf(entry -> entry.getValue().equals(consoleSessionId));
    }

    public void linkWatch(String watchSessionId, String consoleSessionId) {
        watchToConsole.put(watchSessionId, consoleSessionId);
    }

    public void unlinkWatch(String watchSessionId) {
        watchToConsole.remove(watchSessionId);
    }

    public void sendWatchEvent(String consoleSessionId, String watchSessionId, JsonNode event) {
        WebSocketSession session = consoleSessions.get(consoleSessionId);
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "type", "watch.event",
                    "watchSessionId", watchSessionId,
                    "event", event
            ));
            sendCoordinator.sendMessage(session, new TextMessage(json));
        } catch (Exception e) {
            log.warn("Failed to push watch event: {}", e.getMessage());
        }
    }

    public void sendMessage(String consoleSessionId, Map<String, Object> payload) {
        WebSocketSession session = consoleSessions.get(consoleSessionId);
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            sendCoordinator.sendMessage(session, new TextMessage(objectMapper.writeValueAsString(payload)));
        } catch (Exception e) {
            log.warn("Failed to send console message: {}", e.getMessage());
        }
    }
}
