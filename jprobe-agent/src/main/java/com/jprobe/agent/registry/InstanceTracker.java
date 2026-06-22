package com.jprobe.agent.registry;

import com.jprobe.protocol.agent.AgentRegistration;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跟踪本机实例与 IPC 端口映射。
 */
public class InstanceTracker {

    private final Map<String, ManagedInstance> byInstanceId = new ConcurrentHashMap<>();
    private final Map<String, String> pidToInstanceId = new ConcurrentHashMap<>();

    public String getOrCreateInstanceId(JvmProcessInfo process) {
        return pidToInstanceId.computeIfAbsent(process.pid(), pid -> "inst-" + getHostname() + "-" + pid);
    }

    public ManagedInstance get(String instanceId) {
        return byInstanceId.get(instanceId);
    }

    public List<ManagedInstance> listAll() {
        return List.copyOf(byInstanceId.values());
    }

    public void upsert(JvmProcessInfo process, String instanceId, String status, Integer ipcPort) {
        ManagedInstance instance = new ManagedInstance(process, instanceId, status, ipcPort);
        byInstanceId.put(instanceId, instance);
        pidToInstanceId.put(process.pid(), instanceId);
    }

    public AgentRegistration.InstanceInfo toRegistration(ManagedInstance instance) {
        AgentRegistration.InstanceInfo info = new AgentRegistration.InstanceInfo();
        info.setInstanceId(instance.instanceId());
        info.setPid(instance.process().pidAsLong());
        info.setMainClass(instance.process().mainClass());
        info.setJvmVersion(instance.process().jvmVersion());
        info.setStartTime(instance.process().startTime());
        info.setProbeVersion("1.0.0-SNAPSHOT");
        info.setStatus(instance.status());
        info.setAppName(instance.process().appName());
        return info;
    }

    private static String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "local";
        }
    }

    public record ManagedInstance(
            JvmProcessInfo process,
            String instanceId,
            String status,
            Integer ipcPort
    ) {
        public boolean isAttached() {
            return "attached".equals(status) && ipcPort != null;
        }
    }
}
