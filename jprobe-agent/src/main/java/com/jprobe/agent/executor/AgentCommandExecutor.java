package com.jprobe.agent.executor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.agent.ipc.LocalChannelClient;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.core.util.Maps;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.command.InteractionCommand;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 侧指令执行器：按 instanceId 定位目标 JVM，转发 Probe 执行诊断能力。
 * <p>
 * Server 经长连接下发指令与 Agent 本地 CLI 共用此执行器，保证单机/联网行为一致。
 */
public class AgentCommandExecutor {

    public static final String CODE_INSTANCE_NOT_FOUND = "INSTANCE_NOT_FOUND";
    public static final String CODE_INSTANCE_NOT_ATTACHED = "INSTANCE_NOT_ATTACHED";
    public static final String CODE_CAPABILITY_FAILED = "CAPABILITY_FAILED";
    public static final String CODE_UNKNOWN_CAPABILITY = "UNKNOWN_CAPABILITY";

    private final InstanceTracker instanceTracker;
    private final ObjectMapper objectMapper;
    private final Map<String, LocalChannelClient> ipcClients = new ConcurrentHashMap<String, LocalChannelClient>();

    public AgentCommandExecutor(InstanceTracker instanceTracker, ObjectMapper objectMapper) {
        this.instanceTracker = instanceTracker;
        this.objectMapper = objectMapper;
    }

    public void registerIpcClient(String instanceId, int port) {
        ipcClients.put(instanceId, new LocalChannelClient(port, objectMapper));
    }

    public void unregisterIpcClient(String instanceId) {
        ipcClients.remove(instanceId);
    }

    public CapabilityResponse invoke(String instanceId, InteractionCommand command, JsonNode params, long timeoutMs) {
        if (!command.isDiagnostic()) {
            throw new IllegalArgumentException("Not a diagnostic command: " + command);
        }
        CapabilityRequest request = new CapabilityRequest();
        request.setCapabilityId(command.getCode());
        request.setParams(params);
        request.setTimeoutMs(timeoutMs);
        return invoke(instanceId, request);
    }

    public CapabilityResponse invoke(String instanceId, CapabilityRequest request) {
        long timeoutMs = request.getTimeoutMs() > 0 ? request.getTimeoutMs() : 30_000L;
        Envelope envelope = EnvelopeBuilder.of(
                MessageType.REQUEST,
                MessageEndpoint.SERVER,
                MessageEndpoint.AGENT,
                objectMapper.valueToTree(request));

        CommandResult result = executeEnvelope(instanceId, envelope, timeoutMs);
        if (result.isSuccess()) {
            return objectMapper.convertValue(result.getPayload(), CapabilityResponse.class);
        }
        CapabilityResponse error = new CapabilityResponse();
        error.setCapabilityId(request.getCapabilityId());
        error.setStatus("error");
        error.setErrorCode(result.getErrorCode());
        error.setErrorMessage(result.getErrorMessage());
        return error;
    }

    /**
     * 供 WebSocket 层使用：执行 Server 下发的 Envelope 并返回可回传的 Envelope。
     */
    public Envelope executeServerEnvelope(Envelope envelope) {
        String instanceId = envelope.getRoute() != null ? envelope.getRoute().getInstanceId() : null;
        if (instanceId == null) {
            return EnvelopeBuilder.error(envelope, MessageEndpoint.AGENT,
                    objectMapper.valueToTree(Maps.of("code", CODE_INSTANCE_NOT_FOUND,
                            "message", "Server command missing instanceId")));
        }

        JsonNode payload = envelope.getPayload();
        String capabilityId = payload != null && payload.has("capabilityId")
                ? payload.get("capabilityId").asText() : null;
        if (capabilityId == null) {
            return EnvelopeBuilder.error(envelope, MessageEndpoint.AGENT,
                    objectMapper.valueToTree(Maps.of("code", CODE_UNKNOWN_CAPABILITY,
                            "message", "Server command missing capabilityId")));
        }

        long timeoutMs = payload != null && payload.has("timeoutMs")
                ? payload.get("timeoutMs").asLong(30_000L) : 30_000L;
        CommandResult result = executeEnvelope(instanceId, envelope, timeoutMs);
        if (result.isSuccess()) {
            return EnvelopeBuilder.response(envelope, MessageEndpoint.AGENT, result.getPayload());
        }
        return EnvelopeBuilder.error(envelope, MessageEndpoint.AGENT,
                objectMapper.valueToTree(Maps.of(
                        "code", result.getErrorCode(),
                        "message", result.getErrorMessage())));
    }

    private CommandResult executeEnvelope(String instanceId, Envelope envelope, long timeoutMs) {
        InstanceTracker.ManagedInstance managed = instanceTracker.get(instanceId);
        if (managed == null) {
            return CommandResult.error(CODE_INSTANCE_NOT_FOUND, "Instance not found: " + instanceId);
        }

        LocalChannelClient client = resolveIpcClient(instanceId, managed);
        if (client == null) {
            String detail = managed.getStatusMessage() != null
                    ? managed.getStatusMessage() : "status=" + managed.getStatus();
            return CommandResult.error(CODE_INSTANCE_NOT_ATTACHED,
                    "Instance not attached: " + instanceId + " (" + detail + ")");
        }

        try {
            Envelope probeResponse = client.invoke(envelope, timeoutMs);
            if (probeResponse.getType() == MessageType.ERROR) {
                JsonNode err = probeResponse.getPayload();
                String code = err != null ? err.path("code").asText(CODE_CAPABILITY_FAILED) : CODE_CAPABILITY_FAILED;
                String message = err != null ? err.path("message").asText("Probe execution failed") : "Probe execution failed";
                return CommandResult.error(code, message);
            }
            return CommandResult.success(probeResponse.getPayload());
        } catch (Exception e) {
            return CommandResult.error(CODE_CAPABILITY_FAILED, e.getMessage());
        }
    }

    private LocalChannelClient resolveIpcClient(String instanceId, InstanceTracker.ManagedInstance managed) {
        LocalChannelClient client = ipcClients.get(instanceId);
        if (client == null && managed.getIpcPort() != null) {
            client = new LocalChannelClient(managed.getIpcPort(), objectMapper);
            ipcClients.put(instanceId, client);
        }
        return client;
    }

    private static final class CommandResult {
        private final boolean success;
        private final JsonNode payload;
        private final String errorCode;
        private final String errorMessage;

        private CommandResult(boolean success, JsonNode payload, String errorCode, String errorMessage) {
            this.success = success;
            this.payload = payload;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
        }

        static CommandResult success(JsonNode payload) {
            return new CommandResult(true, payload, null, null);
        }

        static CommandResult error(String code, String message) {
            return new CommandResult(false, null, code, message);
        }

        boolean isSuccess() {
            return success;
        }

        JsonNode getPayload() {
            return payload;
        }

        String getErrorCode() {
            return errorCode;
        }

        String getErrorMessage() {
            return errorMessage;
        }
    }
}
