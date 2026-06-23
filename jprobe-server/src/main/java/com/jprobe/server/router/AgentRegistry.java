package com.jprobe.server.router;

import com.jprobe.protocol.agent.AgentRegistration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 与实例注册表（内存实现，Phase 1）。
 */
public class AgentRegistry {

    private static final Logger log = LoggerFactory.getLogger(AgentRegistry.class);

    private final Map<String, AgentConnection> agents = new ConcurrentHashMap<>();
    private final Map<String, String> instanceToAgent = new ConcurrentHashMap<>();

    public void register(AgentRegistration registration, WebSocketSession session) {
        update(registration, session);
    }

    public void update(AgentRegistration registration, WebSocketSession session) {
        long now = System.currentTimeMillis();
        AgentConnection existing = agents.get(registration.getAgentId());
        if (existing != null) {
            replaceSessionIfNeeded(existing, session);
            clearInstanceMappings(existing, registration.getAgentId());
        }

        long registeredAt = existing != null ? existing.registeredAt() : now;
        AgentConnection connection = new AgentConnection(
                registration.getAgentId(), session, registration, now, registeredAt);
        agents.put(registration.getAgentId(), connection);
        bindInstances(registration);
    }

    public void touchHeartbeat(String agentId) {
        AgentConnection existing = agents.get(agentId);
        if (existing == null) {
            return;
        }
        agents.put(agentId, existing.withLastHeartbeatAt(System.currentTimeMillis()));
    }

    public List<String> evictStale(long timeoutMs) {
        long now = System.currentTimeMillis();
        List<String> evicted = new ArrayList<>();
        for (Map.Entry<String, AgentConnection> entry : agents.entrySet()) {
            AgentConnection connection = entry.getValue();
            if (now - connection.lastHeartbeatAt() < timeoutMs) {
                continue;
            }
            if (agents.remove(entry.getKey(), connection)) {
                evicted.add(entry.getKey());
                removeInstanceMappings(connection);
                closeSessionQuietly(connection.session(), CloseStatus.SESSION_NOT_RELIABLE.withReason("Heartbeat timeout"));
            }
        }
        return evicted;
    }

    public void unregister(String agentId) {
        AgentConnection removed = agents.remove(agentId);
        if (removed != null) {
            removeInstanceMappings(removed);
        }
    }

    public Optional<AgentConnection> findByAgentId(String agentId) {
        return Optional.ofNullable(agents.get(agentId));
    }

    public Optional<AgentConnection> findByInstanceId(String instanceId) {
        String agentId = instanceToAgent.get(instanceId);
        if (agentId == null) {
            return Optional.empty();
        }
        return findByAgentId(agentId);
    }

    public List<AgentRegistration.InstanceInfo> listInstances() {
        List<AgentRegistration.InstanceInfo> instances = new ArrayList<>();
        for (AgentConnection connection : agents.values()) {
            if (connection.registration().getInstances() != null) {
                instances.addAll(connection.registration().getInstances());
            }
        }
        return instances;
    }

    public List<Map<String, Object>> listInstanceViews() {
        List<Map<String, Object>> views = new ArrayList<>();
        for (AgentConnection connection : agents.values()) {
            String hostname = connection.registration().getHost() != null
                    ? connection.registration().getHost().getHostname() : "unknown";
            String agentId = connection.agentId();
            if (connection.registration().getInstances() == null) {
                continue;
            }
            for (AgentRegistration.InstanceInfo instance : connection.registration().getInstances()) {
                views.add(toInstanceView(instance, hostname, agentId));
            }
        }
        return views;
    }

    public List<Map<String, Object>> listAgentSummaries() {
        List<Map<String, Object>> views = new ArrayList<>();
        for (AgentConnection connection : agents.values()) {
            views.add(toAgentSummary(connection));
        }
        return views;
    }

    public List<Map<String, Object>> listAgentViews() {
        List<Map<String, Object>> views = new ArrayList<>();
        for (AgentConnection connection : agents.values()) {
            Map<String, Object> agentView = new LinkedHashMap<>(toAgentSummary(connection));
            agentView.put("instances", listInstanceViewsForConnection(connection));
            views.add(agentView);
        }
        return views;
    }

    public Optional<List<Map<String, Object>>> listAgentInstances(String agentId) {
        return findByAgentId(agentId).map(this::listInstanceViewsForConnection);
    }

    private void replaceSessionIfNeeded(AgentConnection existing, WebSocketSession newSession) {
        WebSocketSession oldSession = existing.session();
        if (oldSession == newSession || oldSession == null || !oldSession.isOpen()) {
            return;
        }
        closeSessionQuietly(oldSession, CloseStatus.NORMAL.withReason("Replaced by new connection"));
        log.info("Closed stale WebSocket session for agent {}", existing.agentId());
    }

    private void bindInstances(AgentRegistration registration) {
        if (registration.getInstances() == null) {
            return;
        }
        for (AgentRegistration.InstanceInfo instance : registration.getInstances()) {
            instanceToAgent.put(instance.getInstanceId(), registration.getAgentId());
        }
    }

    private void clearInstanceMappings(AgentConnection existing, String agentId) {
        if (existing.registration().getInstances() == null) {
            return;
        }
        for (AgentRegistration.InstanceInfo instance : existing.registration().getInstances()) {
            instanceToAgent.remove(instance.getInstanceId(), agentId);
        }
    }

    private void removeInstanceMappings(AgentConnection connection) {
        if (connection.registration().getInstances() == null) {
            return;
        }
        for (AgentRegistration.InstanceInfo instance : connection.registration().getInstances()) {
            instanceToAgent.remove(instance.getInstanceId(), connection.agentId());
        }
    }

    private static void closeSessionQuietly(WebSocketSession session, CloseStatus status) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            session.close(status);
        } catch (Exception e) {
            log.debug("Failed to close WebSocket session {}: {}", session.getId(), e.getMessage());
        }
    }

    private List<Map<String, Object>> listInstanceViewsForConnection(AgentConnection connection) {
        List<Map<String, Object>> instanceViews = new ArrayList<>();
        AgentRegistration.HostInfo host = connection.registration().getHost();
        String hostname = host != null ? host.getHostname() : "unknown";
        if (connection.registration().getInstances() != null) {
            for (AgentRegistration.InstanceInfo instance : connection.registration().getInstances()) {
                instanceViews.add(toInstanceView(instance, hostname, connection.agentId()));
            }
        }
        return instanceViews;
    }

    private Map<String, Object> toAgentSummary(AgentConnection connection) {
        Map<String, Object> agentView = new LinkedHashMap<>();
        agentView.put("agentId", connection.agentId());
        agentView.put("connected", connection.session() != null && connection.session().isOpen());
        agentView.put("registeredAt", connection.registeredAt());
        agentView.put("lastHeartbeatAt", connection.lastHeartbeatAt());

        AgentRegistration.HostInfo host = connection.registration().getHost();
        if (host != null) {
            agentView.put("hostname", host.getHostname());
            agentView.put("ip", host.getIp());
            agentView.put("os", host.getOs());
            agentView.put("agentVersion", host.getAgentVersion());
        }

        int attachedCount = 0;
        int instanceCount = 0;
        if (connection.registration().getInstances() != null) {
            instanceCount = connection.registration().getInstances().size();
            for (AgentRegistration.InstanceInfo instance : connection.registration().getInstances()) {
                if ("attached".equals(instance.getStatus())) {
                    attachedCount++;
                }
            }
        }
        agentView.put("instanceCount", instanceCount);
        agentView.put("attachedCount", attachedCount);
        return agentView;
    }

    private static Map<String, Object> toInstanceView(AgentRegistration.InstanceInfo instance,
                                                      String hostname, String agentId) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("instanceId", instance.getInstanceId());
        view.put("pid", instance.getPid());
        view.put("mainClass", instance.getMainClass());
        view.put("jvmVersion", instance.getJvmVersion());
        view.put("startTime", instance.getStartTime());
        view.put("probeVersion", instance.getProbeVersion());
        view.put("status", instance.getStatus());
        view.put("appName", instance.getAppName());
        view.put("jpsName", instance.getJpsName());
        view.put("statusMessage", instance.getStatusMessage());
        view.put("hostname", hostname);
        view.put("agentId", agentId);
        return view;
    }

    public record AgentConnection(
            String agentId,
            WebSocketSession session,
            AgentRegistration registration,
            long lastHeartbeatAt,
            long registeredAt
    ) {
        AgentConnection withLastHeartbeatAt(long heartbeatAt) {
            return new AgentConnection(agentId, session, registration, heartbeatAt, registeredAt);
        }
    }
}
