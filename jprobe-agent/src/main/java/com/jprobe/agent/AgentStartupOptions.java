package com.jprobe.agent;

import java.util.UUID;

/**
 * Agent 启动参数，支持命令行、javaagent 参数字符串与系统属性。
 */
public final class AgentStartupOptions {

    private static final String DEFAULT_WS_PATH = "/ws/agent";

    private String serverHost;
    private int serverPort;
    private String serverUrl;
    private String appName = "unknown-app";
    private String instanceId;
    private String agentId;
    private boolean help;
    private boolean autoAttach = true;

    public boolean isHelp() {
        return help;
    }

    public boolean isConfigured() {
        return serverUrl != null && !serverUrl.isBlank();
    }

    public String getServerUrl() {
        if (serverUrl != null && !serverUrl.isBlank()) {
            return normalizeWsUrl(serverUrl);
        }
        if (serverHost != null && serverPort > 0) {
            return "ws://" + serverHost + ":" + serverPort + DEFAULT_WS_PATH;
        }
        return null;
    }

    public String getAppName() {
        return appName;
    }

    public String getInstanceId() {
        return instanceId != null ? instanceId : UUID.randomUUID().toString();
    }

    public String getAgentId() {
        if (agentId != null && !agentId.isBlank()) {
            return agentId;
        }
        return "agent-" + getHostname();
    }

    public boolean isAutoAttach() {
        return autoAttach;
    }

    public static AgentStartupOptions parseCommandLine(String[] args) {
        AgentStartupOptions options = new AgentStartupOptions();
        if (args == null) {
            return options;
        }
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--help", "-?" -> options.help = true;
                case "--host", "-h" -> options.serverHost = nextValue(args, ++i, arg);
                case "--port", "-p" -> options.serverPort = Integer.parseInt(nextValue(args, ++i, arg));
                case "--server", "-s" -> applyServerAddress(options, nextValue(args, ++i, arg));
                case "--app-name", "-a" -> options.appName = nextValue(args, ++i, arg);
                case "--instance-id" -> options.instanceId = nextValue(args, ++i, arg);
                case "--agent-id" -> options.agentId = nextValue(args, ++i, arg);
                case "--no-auto-attach" -> options.autoAttach = false;
                default -> throw new IllegalArgumentException("Unknown argument: " + arg);
            }
        }
        options.applyDefaults();
        return options;
    }

    public static AgentStartupOptions parseAgentArgs(String agentArgs) {
        AgentStartupOptions options = new AgentStartupOptions();
        if (agentArgs == null || agentArgs.isBlank()) {
            return options;
        }
        for (String part : agentArgs.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String key = kv[0].trim();
            String value = kv[1].trim();
            switch (key) {
                case "server" -> applyServerAddress(options, value);
                case "host" -> options.serverHost = value;
                case "port" -> options.serverPort = Integer.parseInt(value);
                case "app", "appName", "app-name" -> options.appName = value;
                case "instanceId", "instance-id" -> options.instanceId = value;
                case "agentId", "agent-id" -> options.agentId = value;
                default -> { /* ignore unknown */ }
            }
        }
        options.applyDefaults();
        return options;
    }

    public static AgentStartupOptions fromSystemProperties() {
        AgentStartupOptions options = new AgentStartupOptions();
        String url = System.getProperty("jprobe.server.url");
        if (url != null && !url.isBlank()) {
            options.serverUrl = url;
        }
        String host = System.getProperty("jprobe.server.host");
        if (host != null && !host.isBlank()) {
            options.serverHost = host;
        }
        String port = System.getProperty("jprobe.server.port");
        if (port != null && !port.isBlank()) {
            options.serverPort = Integer.parseInt(port);
        }
        String appName = System.getProperty("jprobe.app.name");
        if (appName != null && !appName.isBlank()) {
            options.appName = appName;
        }
        String instanceId = System.getProperty("jprobe.instance.id");
        if (instanceId != null && !instanceId.isBlank()) {
            options.instanceId = instanceId;
        }
        String agentId = System.getProperty("jprobe.agent.id");
        if (agentId != null && !agentId.isBlank()) {
            options.agentId = agentId;
        }
        options.applyDefaults();
        return options;
    }

    /**
     * 合并多个来源，后传入的优先。
     */
    public AgentStartupOptions merge(AgentStartupOptions other) {
        if (other == null) {
            return this;
        }
        if (other.serverUrl != null) {
            this.serverUrl = other.serverUrl;
        }
        if (other.serverHost != null) {
            this.serverHost = other.serverHost;
        }
        if (other.serverPort > 0) {
            this.serverPort = other.serverPort;
        }
        if (other.appName != null && !"unknown-app".equals(other.appName)) {
            this.appName = other.appName;
        }
        if (other.instanceId != null) {
            this.instanceId = other.instanceId;
        }
        if (other.agentId != null) {
            this.agentId = other.agentId;
        }
        if (other.help) {
            this.help = true;
        }
        applyDefaults();
        return this;
    }

    private void applyDefaults() {
        if (serverUrl == null && serverHost != null && serverPort > 0) {
            serverUrl = "ws://" + serverHost + ":" + serverPort + DEFAULT_WS_PATH;
        }
    }

    private static void applyServerAddress(AgentStartupOptions options, String value) {
        String normalized = value.trim();
        if (normalized.startsWith("ws://") || normalized.startsWith("wss://")
                || normalized.startsWith("http://") || normalized.startsWith("https://")) {
            options.serverUrl = normalizeWsUrl(normalized);
            return;
        }
        int colon = normalized.lastIndexOf(':');
        if (colon <= 0) {
            throw new IllegalArgumentException("Invalid server address: " + value + ", expected host:port");
        }
        options.serverHost = normalized.substring(0, colon);
        options.serverPort = Integer.parseInt(normalized.substring(colon + 1));
        options.applyDefaults();
    }

    private static String nextValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + flag);
        }
        return args[index];
    }

    private static String normalizeWsUrl(String url) {
        String normalized = url.trim();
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
            normalized = normalized + DEFAULT_WS_PATH;
        }
        return normalized;
    }

    private static String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "local";
        }
    }

    public static void printUsage() {
        System.out.println("""
                JProbe Agent

                Usage:
                  java -jar jprobe-agent.jar --server <host:port> [options]

                Host Agent 模式（默认）:
                  扫描本机 Java 进程，自动 Attach 并注册到控制面，无需修改业务启动命令。

                Options:
                  -s, --server <host:port>   控制面地址，如 127.0.0.1:8080
                  -h, --host <ip>            控制面 IP
                  -p, --port <port>          控制面端口
                  -a, --app-name <name>      应用名称（javaagent 模式使用）
                      --instance-id <id>     实例 ID（默认自动生成）
                      --agent-id <id>        Agent ID（默认 agent-<hostname>）
                      --no-auto-attach       仅发现进程，不自动 Attach
                      --help                   显示帮助

                javaagent 模式:
                  java -javaagent:jprobe-agent.jar=server=127.0.0.1:8080,app=demo-app -jar app.jar

                系统属性（可选）:
                  -Djprobe.server.host=127.0.0.1
                  -Djprobe.server.port=8080
                  -Djprobe.server.url=ws://127.0.0.1:8080/ws/agent
                """);
    }
}
