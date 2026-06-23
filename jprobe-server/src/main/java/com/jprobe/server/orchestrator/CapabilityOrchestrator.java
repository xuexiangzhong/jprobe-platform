package com.jprobe.server.orchestrator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.protocol.message.RouteInfo;
import com.jprobe.server.audit.AuditService;
import com.jprobe.server.auth.CapabilityGuard;
import com.jprobe.server.router.AgentRegistry;
import com.jprobe.server.router.PendingRequestManager;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Capability 调用编排器。
 */
@Service
public class CapabilityOrchestrator {

    private final AgentRegistry agentRegistry;
    private final PendingRequestManager pendingRequestManager;
    private final AuditService auditService;
    private final CapabilityGuard capabilityGuard;
    private final EnvelopeCodec codec;
    private final ObjectMapper objectMapper;

    public CapabilityOrchestrator(AgentRegistry agentRegistry,
                                  PendingRequestManager pendingRequestManager,
                                  AuditService auditService,
                                  CapabilityGuard capabilityGuard,
                                  ObjectMapper objectMapper) {
        this.agentRegistry = agentRegistry;
        this.pendingRequestManager = pendingRequestManager;
        this.auditService = auditService;
        this.capabilityGuard = capabilityGuard;
        this.objectMapper = objectMapper;
        this.codec = new EnvelopeCodec(objectMapper);
    }

    public CapabilityResponse invoke(String instanceId, CapabilityRequest request, String operator) throws Exception {
        capabilityGuard.checkAllowed(request.getCapabilityId());

        var connection = agentRegistry.findByInstanceId(instanceId)
                .orElseThrow(() -> new InstanceNotFoundException("Instance not found: " + instanceId));

        if (!connection.session().isOpen()) {
            throw new AgentOfflineException("Agent offline for instance: " + instanceId);
        }

        Envelope envelope = EnvelopeBuilder.of(MessageType.REQUEST, MessageEndpoint.SERVER,
                MessageEndpoint.PROBE, objectMapper.valueToTree(request));
        envelope.setRoute(new RouteInfo(connection.agentId(), instanceId, null));

        CompletableFuture<Envelope> future = pendingRequestManager.register(envelope.getId());
        connection.session().sendMessage(new TextMessage(codec.encode(envelope)));

        long timeout = request.getTimeoutMs() > 0 ? request.getTimeoutMs() : 30_000;
        Envelope responseEnvelope = pendingRequestManager.await(future, timeout);

        CapabilityResponse response = objectMapper.convertValue(responseEnvelope.getPayload(), CapabilityResponse.class);
        auditService.record(instanceId, request.getCapabilityId(), operator, response.getStatus());
        return response;
    }

    public static class InstanceNotFoundException extends RuntimeException {
        public InstanceNotFoundException(String message) {
            super(message);
        }
    }

    public static class AgentOfflineException extends RuntimeException {
        public AgentOfflineException(String message) {
            super(message);
        }
    }
}
