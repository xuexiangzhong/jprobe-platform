package com.jprobe.server.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.server.router.AgentRegistry;
import com.jprobe.server.router.PendingRequestManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;

/**
 * Agent WebSocket 处理器。
 */
@Component
public class AgentWsHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(AgentWsHandler.class);

    private final AgentRegistry agentRegistry;
    private final PendingRequestManager pendingRequestManager;
    private final EnvelopeCodec codec;
    private final ObjectMapper objectMapper;

    public AgentWsHandler(AgentRegistry agentRegistry,
                          PendingRequestManager pendingRequestManager,
                          ObjectMapper objectMapper) {
        this.agentRegistry = agentRegistry;
        this.pendingRequestManager = pendingRequestManager;
        this.objectMapper = objectMapper;
        this.codec = new EnvelopeCodec(objectMapper);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        Envelope envelope = codec.decode(message.getPayload());
        switch (envelope.getType()) {
            case REQUEST -> handleRequest(session, envelope);
            case RESPONSE, ERROR -> pendingRequestManager.complete(envelope);
            case PING -> session.sendMessage(new TextMessage(codec.encode(EnvelopeBuilder.pong(envelope))));
            case PONG -> { /* ignore */ }
            default -> log.debug("Ignored message type: {}", envelope.getType());
        }
    }

    private void handleRequest(WebSocketSession session, Envelope envelope) throws Exception {
        JsonNode payload = envelope.getPayload();
        if (payload == null || !payload.has("action")) {
            return;
        }
        String action = payload.get("action").asText();
        if (!"register".equals(action) && !"heartbeat".equals(action)) {
            return;
        }

        AgentRegistration registration = objectMapper.convertValue(payload, AgentRegistration.class);
        agentRegistry.update(registration, session);
        session.getAttributes().put("agentId", registration.getAgentId());

        if ("register".equals(action)) {
            log.info("Agent registered: {}, instances={}",
                    registration.getAgentId(),
                    registration.getInstances() == null ? 0 : registration.getInstances().size());
        } else {
            log.debug("Agent heartbeat: {}, instances={}",
                    registration.getAgentId(),
                    registration.getInstances() == null ? 0 : registration.getInstances().size());
        }

        if ("register".equals(action)) {
            JsonNode responsePayload = objectMapper.valueToTree(Map.of(
                    "status", "ok",
                    "agentId", registration.getAgentId(),
                    "heartbeatIntervalMs", 30_000
            ));
            Envelope response = EnvelopeBuilder.response(envelope, MessageEndpoint.SERVER, responsePayload);
            session.sendMessage(new TextMessage(codec.encode(response)));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object agentId = session.getAttributes().get("agentId");
        if (agentId != null) {
            agentRegistry.unregister(agentId.toString());
            log.info("Agent disconnected: {}", agentId);
        }
    }
}
