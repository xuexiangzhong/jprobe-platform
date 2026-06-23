package com.jprobe.server.router;

import com.jprobe.protocol.agent.AgentRegistration;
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

    private final Map<String, AgentConnection> agents = new ConcurrentHashMap<>();
    private final Map<String, String> instanceToAgent = new ConcurrentHashMap<>();

    public void register(AgentRegistration registration, WebSocketSession session) {
        update(registration, session);
    }

    public void update(AgentRegistration registration, WebSocketSession session) {
        AgentConnection existing = agents.get(registration.getAgentId());
        if (existing != null && existing.registration().getInstances() != null) {
            for (AgentRegistration.InstanceInfo instance : existing.registration().getInstances()) {
                instanceToAgent.remove(instance.getInstanceId(), registration.getAgentId());
            }
        }

        AgentConnection connection = new AgentConnection(registration.getAgentId(), session, registration);
        agents.put(registration.getAgentId(), connection);
        if (registration.getInstances() != null) {
            for (AgentRegistration.InstanceInfo instance : registration.getInstances()) {
                instanceToAgent.put(instance.getInstanceId(), registration.getAgentId());
            }
        }
    }

    public void unregister(String agentId) {
        AgentConnection removed = agents.remove(agentId);
        if (removed != null && removed.registration().getInstances() != null) {
            for (AgentRegistration.InstanceInfo instance : removed.registration().getInstances()) {
                instanceToAgent.remove(instance.getInstanceId(), agentId);
            }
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

    public List<Map<String, Object>> listAgentViews() {
        List<Map<String, Object>> views = new ArrayList<>();
        for (AgentConnection connection : agents.values()) {
            Map<String, Object> agentView = new LinkedHashMap<>();
            agentView.put("agentId", connection.agentId());

            AgentRegistration.HostInfo host = connection.registration().getHost();
            if (host != null) {
                agentView.put("hostname", host.getHostname());
                agentView.put("ip", host.getIp());
                agentView.put("os", host.getOs());
                agentView.put("agentVersion", host.getAgentVersion());
            }

            List<Map<String, Object>> instanceViews = new ArrayList<>();
            int attachedCount = 0;
            String hostname = host != null ? host.getHostname() : "unknown";
            if (connection.registration().getInstances() != null) {
                for (AgentRegistration.InstanceInfo instance : connection.registration().getInstances()) {
                    instanceViews.add(toInstanceView(instance, hostname, connection.agentId()));
                    if ("attached".equals(instance.getStatus())) {
                        attachedCount++;
                    }
                }
            }
            agentView.put("instances", instanceViews);
            agentView.put("instanceCount", instanceViews.size());
            agentView.put("attachedCount", attachedCount);
            views.add(agentView);
        }
        return views;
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

    public record AgentConnection(String agentId, WebSocketSession session, AgentRegistration registration) {
    }
}
