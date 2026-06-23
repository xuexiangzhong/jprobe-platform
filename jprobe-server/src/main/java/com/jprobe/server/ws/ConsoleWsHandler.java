package com.jprobe.server.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.server.stream.StreamRelayService;
import com.jprobe.server.stream.StreamSessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.UUID;

/**
 * Console WebSocket：watch 事件订阅。
 */
@Component
public class ConsoleWsHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ConsoleWsHandler.class);

    private final StreamSessionManager sessionManager;
    private final StreamRelayService relayService;
    private final ObjectMapper objectMapper;

    public ConsoleWsHandler(StreamSessionManager sessionManager,
                            StreamRelayService relayService,
                            ObjectMapper objectMapper) {
        this.sessionManager = sessionManager;
        this.relayService = relayService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String consoleSessionId = UUID.randomUUID().toString();
        session.getAttributes().put("consoleSessionId", consoleSessionId);
        sessionManager.registerConsole(consoleSessionId, session);
        sessionManager.sendMessage(consoleSessionId, Map.of(
                "type", "connected",
                "consoleSessionId", consoleSessionId
        ));
        log.info("Console WS connected: {}", consoleSessionId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        JsonNode payload = objectMapper.readTree(message.getPayload());
        String action = payload.path("action").asText("");
        String consoleSessionId = (String) session.getAttributes().get("consoleSessionId");

        switch (action) {
            case "subscribe" -> {
                String watchSessionId = payload.path("watchSessionId").asText("");
                String instanceId = payload.path("instanceId").asText("");
                if (watchSessionId.isBlank() || instanceId.isBlank()) {
                    sessionManager.sendMessage(consoleSessionId, Map.of(
                            "type", "error",
                            "message", "watchSessionId and instanceId are required"
                    ));
                    return;
                }
                relayService.startWatchRelay(instanceId, watchSessionId, consoleSessionId);
                sessionManager.sendMessage(consoleSessionId, Map.of(
                        "type", "subscribed",
                        "watchSessionId", watchSessionId
                ));
            }
            case "unsubscribe" -> {
                String watchSessionId = payload.path("watchSessionId").asText("");
                if (!watchSessionId.isBlank()) {
                    relayService.stopWatchRelay(watchSessionId);
                }
                sessionManager.sendMessage(consoleSessionId, Map.of(
                        "type", "unsubscribed",
                        "watchSessionId", watchSessionId
                ));
            }
            case "ping" -> sessionManager.sendMessage(consoleSessionId, Map.of("type", "pong"));
            default -> sessionManager.sendMessage(consoleSessionId, Map.of(
                    "type", "error",
                    "message", "Unknown action: " + action
            ));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String consoleSessionId = (String) session.getAttributes().get("consoleSessionId");
        if (consoleSessionId != null) {
            sessionManager.unregisterConsole(consoleSessionId);
            log.info("Console WS disconnected: {}", consoleSessionId);
        }
    }
}
