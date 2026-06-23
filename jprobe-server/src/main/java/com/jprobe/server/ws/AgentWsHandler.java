package com.jprobe.server.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.command.InteractionCommand;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.server.auth.JProbeServerProperties;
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
    private final WebSocketSendCoordinator sendCoordinator;
    private final EnvelopeCodec codec;
    private final ObjectMapper objectMapper;
    private final JProbeServerProperties properties;

    public AgentWsHandler(AgentRegistry agentRegistry,
                          PendingRequestManager pendingRequestManager,
                          WebSocketSendCoordinator sendCoordinator,
                          ObjectMapper objectMapper,
                          JProbeServerProperties properties) {
        this.agentRegistry = agentRegistry;
        this.pendingRequestManager = pendingRequestManager;
        this.sendCoordinator = sendCoordinator;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.codec = new EnvelopeCodec(objectMapper);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        Envelope envelope = codec.decode(message.getPayload());
        switch (envelope.getType()) {
            case REQUEST -> handleAgentUplink(session, envelope);
            case RESPONSE, ERROR -> pendingRequestManager.complete(envelope);
            case PING -> handlePing(session, envelope);
            case PONG -> { /* ignore */ }
            default -> log.debug("Ignored message type: {}", envelope.getType());
        }
    }

    private void handlePing(WebSocketSession session, Envelope envelope) throws Exception {
        Object agentId = session.getAttributes().get("agentId");
        if (agentId != null) {
            agentRegistry.touchHeartbeat(agentId.toString());
        }
        sendCoordinator.sendMessage(session, new TextMessage(codec.encode(EnvelopeBuilder.pong(envelope))));
    }

    private void handleAgentUplink(WebSocketSession session, Envelope envelope) throws Exception {
        JsonNode payload = envelope.getPayload();
        if (payload == null || !payload.has("action")) {
            return;
        }
        InteractionCommand action = InteractionCommand.agentAction(payload.get("action").asText()).orElse(null);
        if (action == null) {
            log.debug("Ignored agent uplink action: {}", payload.get("action").asText());
            return;
        }

        AgentRegistration registration = objectMapper.convertValue(payload, AgentRegistration.class);
        agentRegistry.update(registration, session);
        session.getAttributes().put("agentId", registration.getAgentId());

        if (action == InteractionCommand.AGENT_REGISTER) {
            log.info("Agent registered: {}, instances={}",
                    registration.getAgentId(),
                    registration.getInstances() == null ? 0 : registration.getInstances().size());
        } else {
            log.debug("Agent heartbeat: {}, instances={}",
                    registration.getAgentId(),
                    registration.getInstances() == null ? 0 : registration.getInstances().size());
        }

        if (action == InteractionCommand.AGENT_REGISTER) {
            long heartbeatIntervalMs = properties.getWebsocket().getHeartbeatIntervalMs();
            JsonNode responsePayload = objectMapper.valueToTree(Map.of(
                    "status", "ok",
                    "agentId", registration.getAgentId(),
                    "heartbeatIntervalMs", heartbeatIntervalMs,
                    "heartbeatTimeoutMs", properties.getWebsocket().getHeartbeatTimeoutMs()
            ));
            Envelope response = EnvelopeBuilder.response(envelope, MessageEndpoint.SERVER, responsePayload);
            sendCoordinator.sendMessage(session, new TextMessage(codec.encode(response)));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sendCoordinator.removeSession(session);
        Object agentId = session.getAttributes().get("agentId");
        if (agentId == null) {
            return;
        }
        agentRegistry.findByAgentId(agentId.toString()).ifPresent(connection -> {
            if (connection.session() == session) {
                agentRegistry.unregister(agentId.toString());
                log.info("Agent disconnected: {}", agentId);
            }
        });
    }
}
