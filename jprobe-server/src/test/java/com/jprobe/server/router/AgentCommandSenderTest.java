package com.jprobe.server.router;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.InvokeMode;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.server.ws.WebSocketSendCoordinator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AgentCommandSenderTest {

    private final AgentCommandSender sender = new AgentCommandSender(
            new AgentRegistry(),
            new PendingRequestManager(),
            new WebSocketSendCoordinator(),
            new ObjectMapper());

    @Test
    void buildCommandEnvelopeContainsInstanceRouteAndCapability() {
        CapabilityRequest request = new CapabilityRequest();
        request.setCapabilityId("jvm.info");
        request.setMode(InvokeMode.SYNC);
        request.setTimeoutMs(15_000);

        Envelope command = sender.buildCommandEnvelope("agent-host-1", "inst-local-1234", request);

        assertEquals(MessageType.REQUEST, command.getType());
        assertEquals(MessageEndpoint.SERVER, command.getSource());
        assertEquals(MessageEndpoint.AGENT, command.getTarget());
        assertNotNull(command.getId());
        assertEquals("agent-host-1", command.getRoute().getAgentId());
        assertEquals("inst-local-1234", command.getRoute().getInstanceId());
        assertEquals("jvm.info", command.getPayload().get("capabilityId").asText());
        assertEquals(15_000, command.getPayload().get("timeoutMs").asLong());
    }
}
