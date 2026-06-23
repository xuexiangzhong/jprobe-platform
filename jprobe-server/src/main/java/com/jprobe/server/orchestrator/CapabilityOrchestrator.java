package com.jprobe.server.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.server.audit.AuditService;
import com.jprobe.server.auth.CapabilityGuard;
import com.jprobe.server.router.AgentCommandSender;
import org.springframework.stereotype.Service;

/**
 * Capability 调用编排器：Server 发起指令 → Agent 执行 → 返回结果。
 */
@Service
public class CapabilityOrchestrator {

    private final AgentCommandSender commandSender;
    private final AuditService auditService;
    private final CapabilityGuard capabilityGuard;
    private final ObjectMapper objectMapper;

    public CapabilityOrchestrator(AgentCommandSender commandSender,
                                  AuditService auditService,
                                  CapabilityGuard capabilityGuard,
                                  ObjectMapper objectMapper) {
        this.commandSender = commandSender;
        this.auditService = auditService;
        this.capabilityGuard = capabilityGuard;
        this.objectMapper = objectMapper;
    }

    public CapabilityResponse invoke(String instanceId, CapabilityRequest request, String operator) throws Exception {
        capabilityGuard.checkAllowed(request.getCapabilityId());

        long timeout = request.getTimeoutMs() > 0 ? request.getTimeoutMs() : 30_000;
        Envelope responseEnvelope;
        try {
            responseEnvelope = commandSender.sendCommand(instanceId, request, timeout);
        } catch (AgentCommandSender.AgentCommandException e) {
            throw mapCommandException(e);
        }

        CapabilityResponse response = objectMapper.convertValue(responseEnvelope.getPayload(), CapabilityResponse.class);
        auditService.record(instanceId, request.getCapabilityId(), operator, response.getStatus());
        return response;
    }

    private RuntimeException mapCommandException(AgentCommandSender.AgentCommandException e) {
        return switch (e.getCode()) {
            case "INSTANCE_NOT_FOUND" -> new InstanceNotFoundException(e.getMessage());
            case "AGENT_OFFLINE", "INSTANCE_NOT_ATTACHED" -> new AgentOfflineException(e.getMessage());
            default -> e;
        };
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
