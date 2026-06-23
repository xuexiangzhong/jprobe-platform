package com.jprobe.probe;

import com.jprobe.core.util.Compat;

/**
 * Probe 启动参数（Java 8 兼容，Attach 模式以 IPC 为主）。
 */
public final class ProbeOptions {

    private String appName = "unknown-app";
    private String instanceId;
    private String agentId;
    private String serverUrl;

    public String getAppName() {
        return appName;
    }

    public String getInstanceId() {
        return instanceId != null ? instanceId : "probe-local";
    }

    public String getAgentId() {
        if (Compat.isNotBlank(agentId)) {
            return agentId;
        }
        return "agent-local";
    }

    public boolean isConfigured() {
        return Compat.isNotBlank(serverUrl);
    }

    public String getServerUrl() {
        return serverUrl;
    }

    public static ProbeOptions fromSystemProperties() {
        ProbeOptions options = new ProbeOptions();
        String appName = System.getProperty("jprobe.app.name");
        if (Compat.isNotBlank(appName)) {
            options.appName = appName;
        }
        String instanceId = System.getProperty("jprobe.instance.id");
        if (Compat.isNotBlank(instanceId)) {
            options.instanceId = instanceId;
        }
        String agentId = System.getProperty("jprobe.agent.id");
        if (Compat.isNotBlank(agentId)) {
            options.agentId = agentId;
        }
        String url = System.getProperty("jprobe.server.url");
        if (Compat.isNotBlank(url)) {
            options.serverUrl = url;
        }
        return options;
    }

    public static ProbeOptions parseAgentArgs(String agentArgs) {
        ProbeOptions options = new ProbeOptions();
        if (agentArgs == null || Compat.isBlank(agentArgs)) {
            return options;
        }
        for (String part : agentArgs.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String key = kv[0].trim();
            String value = kv[1].trim();
            if ("app".equals(key) || "appName".equals(key)) {
                options.appName = value;
            } else if ("instanceId".equals(key)) {
                options.instanceId = value;
            } else if ("agentId".equals(key)) {
                options.agentId = value;
            } else if ("server".equals(key)) {
                options.serverUrl = normalizeWsUrl(value);
            }
        }
        return options;
    }

    public ProbeOptions merge(ProbeOptions other) {
        if (other == null) {
            return this;
        }
        if (Compat.isNotBlank(other.appName) && !"unknown-app".equals(other.appName)) {
            this.appName = other.appName;
        }
        if (Compat.isNotBlank(other.instanceId)) {
            this.instanceId = other.instanceId;
        }
        if (Compat.isNotBlank(other.agentId)) {
            this.agentId = other.agentId;
        }
        if (Compat.isNotBlank(other.serverUrl)) {
            this.serverUrl = other.serverUrl;
        }
        return this;
    }

    private static String normalizeWsUrl(String value) {
        String normalized = value.trim();
        if (normalized.startsWith("http://")) {
            return "ws://" + normalized.substring("http://".length());
        }
        if (normalized.startsWith("https://")) {
            return "wss://" + normalized.substring("https://".length());
        }
        if (!normalized.contains("/ws/")) {
            if (normalized.endsWith("/")) {
                normalized = normalized.substring(0, normalized.length() - 1);
            }
            normalized = normalized + "/ws/agent";
        }
        return normalized;
    }
}
