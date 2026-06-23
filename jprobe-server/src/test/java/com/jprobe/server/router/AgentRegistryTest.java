package com.jprobe.server.router;

import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.command.InteractionCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentRegistryTest {

    private AgentRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new AgentRegistry();
    }

    @Test
    void updateRegistersAgentAndInstances() {
        WebSocketSession session = openSession("session-1");
        AgentRegistration registration = registration("agent-1", "instance-1");

        registry.update(registration, session);

        Optional<AgentRegistry.AgentConnection> connection = registry.findByAgentId("agent-1");
        assertTrue(connection.isPresent());
        assertEquals(session, connection.get().session());
        assertTrue(registry.findByInstanceId("instance-1").isPresent());
    }

    @Test
    void touchHeartbeatRefreshesLastHeartbeatAt() throws InterruptedException {
        WebSocketSession session = openSession("session-1");
        registry.update(registration("agent-1", "instance-1"), session);

        long firstHeartbeat = registry.findByAgentId("agent-1").orElseThrow().lastHeartbeatAt();
        Thread.sleep(5);
        registry.touchHeartbeat("agent-1");
        long refreshedHeartbeat = registry.findByAgentId("agent-1").orElseThrow().lastHeartbeatAt();

        assertTrue(refreshedHeartbeat >= firstHeartbeat);
    }

    @Test
    void evictStaleRemovesAgentWithoutRecentHeartbeat() {
        WebSocketSession session = openSession("session-1");
        registry.update(registration("agent-1", "instance-1"), session);

        List<String> evicted = registry.evictStale(0);

        assertEquals(List.of("agent-1"), evicted);
        assertFalse(registry.findByAgentId("agent-1").isPresent());
        assertFalse(registry.findByInstanceId("instance-1").isPresent());
    }

    @Test
    void evictStaleKeepsFreshAgent() {
        WebSocketSession session = openSession("session-1");
        registry.update(registration("agent-1", "instance-1"), session);

        List<String> evicted = registry.evictStale(60_000);

        assertTrue(evicted.isEmpty());
        assertTrue(registry.findByAgentId("agent-1").isPresent());
    }

    @Test
    void updateReplacesSessionAndRefreshesInstances() {
        WebSocketSession oldSession = openSession("session-1");
        WebSocketSession newSession = openSession("session-2");
        registry.update(registration("agent-1", "instance-1"), oldSession);
        registry.update(registration("agent-1", "instance-2"), newSession);

        AgentRegistry.AgentConnection connection = registry.findByAgentId("agent-1").orElseThrow();
        assertEquals(newSession, connection.session());
        assertFalse(registry.findByInstanceId("instance-1").isPresent());
        assertTrue(registry.findByInstanceId("instance-2").isPresent());
    }

    private static WebSocketSession openSession(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    private static AgentRegistration registration(String agentId, String instanceId) {
        AgentRegistration registration = new AgentRegistration();
        registration.setAction(InteractionCommand.AGENT_REGISTER);
        registration.setAgentId(agentId);

        AgentRegistration.InstanceInfo instance = new AgentRegistration.InstanceInfo();
        instance.setInstanceId(instanceId);
        instance.setPid(1234);
        instance.setStatus("attached");
        registration.setInstances(Collections.singletonList(instance));
        return registration;
    }
}
