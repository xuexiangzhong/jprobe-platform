package com.jprobe.protocol.agent;

import com.jprobe.protocol.command.InteractionCommand;

import java.util.List;

/**
 * Agent 注册请求载荷。
 */
public class AgentRegistration {

    private String action;
    private String agentId;
    private HostInfo host;
    private List<InstanceInfo> instances;

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public void setAction(InteractionCommand command) {
        if (command != null && command.isAgentUplink()) {
            this.action = command.getCode();
        } else if (command != null) {
            throw new IllegalArgumentException("Not an agent uplink command: " + command);
        }
    }

    public String getAgentId() {
        return agentId;
    }

    public void setAgentId(String agentId) {
        this.agentId = agentId;
    }

    public HostInfo getHost() {
        return host;
    }

    public void setHost(HostInfo host) {
        this.host = host;
    }

    public List<InstanceInfo> getInstances() {
        return instances;
    }

    public void setInstances(List<InstanceInfo> instances) {
        this.instances = instances;
    }

    public static class HostInfo {
        private String hostname;
        private String ip;
        private String os;
        private String agentVersion;

        public String getHostname() {
            return hostname;
        }

        public void setHostname(String hostname) {
            this.hostname = hostname;
        }

        public String getIp() {
            return ip;
        }

        public void setIp(String ip) {
            this.ip = ip;
        }

        public String getOs() {
            return os;
        }

        public void setOs(String os) {
            this.os = os;
        }

        public String getAgentVersion() {
            return agentVersion;
        }

        public void setAgentVersion(String agentVersion) {
            this.agentVersion = agentVersion;
        }
    }

    public static class InstanceInfo {
        private String instanceId;
        private long pid;
        private String mainClass;
        private String jvmVersion;
        private long startTime;
        private String probeVersion;
        private String status;
        private String appName;
        private String jpsName;
        private String statusMessage;

        public String getInstanceId() {
            return instanceId;
        }

        public void setInstanceId(String instanceId) {
            this.instanceId = instanceId;
        }

        public long getPid() {
            return pid;
        }

        public void setPid(long pid) {
            this.pid = pid;
        }

        public String getMainClass() {
            return mainClass;
        }

        public void setMainClass(String mainClass) {
            this.mainClass = mainClass;
        }

        public String getJvmVersion() {
            return jvmVersion;
        }

        public void setJvmVersion(String jvmVersion) {
            this.jvmVersion = jvmVersion;
        }

        public long getStartTime() {
            return startTime;
        }

        public void setStartTime(long startTime) {
            this.startTime = startTime;
        }

        public String getProbeVersion() {
            return probeVersion;
        }

        public void setProbeVersion(String probeVersion) {
            this.probeVersion = probeVersion;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getAppName() {
            return appName;
        }

        public void setAppName(String appName) {
            this.appName = appName;
        }

        public String getJpsName() {
            return jpsName;
        }

        public void setJpsName(String jpsName) {
            this.jpsName = jpsName;
        }

        public String getStatusMessage() {
            return statusMessage;
        }

        public void setStatusMessage(String statusMessage) {
            this.statusMessage = statusMessage;
        }
    }
}
