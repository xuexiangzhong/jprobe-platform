package com.jprobe.agent.registry;

import com.jprobe.protocol.agent.AgentRegistration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跟踪本机实例与 IPC 端口映射。
 */
public class InstanceTracker {

    private final Map<String, ManagedInstance> byInstanceId = new ConcurrentHashMap<String, ManagedInstance>();
    private final Map<String, String> pidToInstanceId = new ConcurrentHashMap<String, String>();
    private final Map<String, Long> firstSeenAt = new ConcurrentHashMap<String, Long>();

    public void recordFirstSeen(String pid) {
        if (!firstSeenAt.containsKey(pid)) {
            firstSeenAt.put(pid, System.currentTimeMillis());
        }
    }

    public long getFirstSeenAt(String pid) {
        Long seen = firstSeenAt.get(pid);
        return seen != null ? seen : System.currentTimeMillis();
    }

    public String getOrCreateInstanceId(JvmProcessInfo process) {
        final String pid = process.pid();
        return pidToInstanceId.computeIfAbsent(pid, new java.util.function.Function<String, String>() {
            @Override
            public String apply(String ignored) {
                return "inst-" + getHostname() + "-" + pid;
            }
        });
    }

    public ManagedInstance get(String instanceId) {
        return byInstanceId.get(instanceId);
    }

    public List<ManagedInstance> listAll() {
        return Collections.unmodifiableList(new ArrayList<ManagedInstance>(byInstanceId.values()));
    }

    public void upsert(JvmProcessInfo process, String instanceId, String status, Integer ipcPort) {
        upsert(process, instanceId, status, ipcPort, null);
    }

    public void upsert(JvmProcessInfo process, String instanceId, String status,
                       Integer ipcPort, String statusMessage) {
        ManagedInstance instance = new ManagedInstance(process, instanceId, status, ipcPort, statusMessage);
        byInstanceId.put(instanceId, instance);
        pidToInstanceId.put(process.pid(), instanceId);
    }

    /**
     * 移除已退出 JVM 的实例记录，返回被移除的 instanceId 列表。
     */
    public List<String> removeExcept(Collection<String> activePids) {
        List<String> removed = new ArrayList<String>();
        for (String pid : new ArrayList<String>(pidToInstanceId.keySet())) {
            if (activePids.contains(pid)) {
                continue;
            }
            String instanceId = pidToInstanceId.remove(pid);
            if (instanceId != null && byInstanceId.remove(instanceId) != null) {
                removed.add(instanceId);
            }
            firstSeenAt.remove(pid);
        }
        return removed;
    }

    public AgentRegistration.InstanceInfo toRegistration(ManagedInstance instance) {
        AgentRegistration.InstanceInfo info = new AgentRegistration.InstanceInfo();
        info.setInstanceId(instance.getInstanceId());
        info.setPid(instance.getProcess().pidAsLong());
        info.setMainClass(instance.getProcess().mainClass());
        info.setJvmVersion(instance.getProcess().jvmVersion());
        info.setStartTime(instance.getProcess().startTime());
        info.setProbeVersion("1.0.0-SNAPSHOT");
        info.setStatus(instance.getStatus());
        info.setAppName(instance.getProcess().appName());
        info.setJpsName(instance.getProcess().jpsName());
        info.setStatusMessage(instance.getStatusMessage());
        return info;
    }

    private static String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "local";
        }
    }

    public static final class ManagedInstance {

        private final JvmProcessInfo process;
        private final String instanceId;
        private final String status;
        private final Integer ipcPort;
        private final String statusMessage;

        public ManagedInstance(JvmProcessInfo process, String instanceId, String status,
                               Integer ipcPort, String statusMessage) {
            this.process = process;
            this.instanceId = instanceId;
            this.status = status;
            this.ipcPort = ipcPort;
            this.statusMessage = statusMessage;
        }

        public JvmProcessInfo getProcess() {
            return process;
        }

        public String getInstanceId() {
            return instanceId;
        }

        public String getStatus() {
            return status;
        }

        public Integer getIpcPort() {
            return ipcPort;
        }

        public String getStatusMessage() {
            return statusMessage;
        }

        public boolean isAttached() {
            return "attached".equals(status) && ipcPort != null;
        }
    }
}
