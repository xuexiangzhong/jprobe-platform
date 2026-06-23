package com.jprobe.server.router;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.protocol.message.RouteInfo;
import com.jprobe.server.ws.WebSocketSendCoordinator;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.concurrent.CompletableFuture;

/**
 * 通过 Agent 长连接下发指令：按 instanceId 路由，等待 Agent 执行后返回。
 */
@Component
public class AgentCommandSender {

    private final AgentRegistry agentRegistry;
    private final PendingRequestManager pendingRequestManager;
    private final WebSocketSendCoordinator sendCoordinator;
    private final EnvelopeCodec codec;
    private final ObjectMapper objectMapper;

    public AgentCommandSender(AgentRegistry agentRegistry,
                              PendingRequestManager pendingRequestManager,
                              WebSocketSendCoordinator sendCoordinator,
                              ObjectMapper objectMapper) {
        this.agentRegistry = agentRegistry;
        this.pendingRequestManager = pendingRequestManager;
        this.sendCoordinator = sendCoordinator;
        this.objectMapper = objectMapper;
        this.codec = new EnvelopeCodec(objectMapper);
    }

    /**
     * 向目标实例所在 Agent 发送操作指令并同步等待结果。
     *
     * @param instanceId 注册时上报的目标 JVM 实例 ID
     * @param request    操作类型（capabilityId）及参数
     * @param timeoutMs  等待 Agent 响应的超时时间
     */
    public Envelope sendCommand(String instanceId, CapabilityRequest request, long timeoutMs) throws Exception {
        AgentRegistry.AgentConnection connection = agentRegistry.findByInstanceId(instanceId)
                .orElseThrow(() -> new AgentCommandException("INSTANCE_NOT_FOUND",
                        "Instance not found: " + instanceId));

        WebSocketSession session = connection.session();
        if (session == null || !session.isOpen()) {
            throw new AgentCommandException("AGENT_OFFLINE",
                    "Agent offline for instance: " + instanceId);
        }

        Envelope command = buildCommandEnvelope(connection.agentId(), instanceId, request);
        CompletableFuture<Envelope> future = pendingRequestManager.register(command.getId());
        sendCoordinator.sendMessage(session, new TextMessage(codec.encode(command)));
        Envelope response = pendingRequestManager.await(command.getId(), future, timeoutMs);
        if (response.getType() == MessageType.ERROR) {
            throw toCommandException(response);
        }
        return response;
    }

    Envelope buildCommandEnvelope(String agentId, String instanceId, CapabilityRequest request) {
        Envelope envelope = EnvelopeBuilder.of(
                MessageType.REQUEST,
                MessageEndpoint.SERVER,
                MessageEndpoint.AGENT,
                objectMapper.valueToTree(request));
        envelope.setRoute(new RouteInfo(agentId, instanceId, null));
        return envelope;
    }

    private AgentCommandException toCommandException(Envelope response) {
        JsonNode payload = response.getPayload();
        String code = payload != null ? payload.path("code").asText("CAPABILITY_FAILED") : "CAPABILITY_FAILED";
        String message = payload != null ? payload.path("message").asText("Agent command failed") : "Agent command failed";
        return new AgentCommandException(code, message);
    }

    public static class AgentCommandException extends RuntimeException {
        private final String code;

        public AgentCommandException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }
}
