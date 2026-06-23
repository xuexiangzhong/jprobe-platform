package com.jprobe.agent;

import com.jprobe.core.util.Compat;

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
    private String probeJar;
    private boolean help;
    private boolean autoAttach = true;
    private boolean replaceRunning;
    private boolean standalone;

    public boolean isHelp() {
        return help;
    }

    public boolean isStandalone() {
        return standalone;
    }

    public void enableStandalone() {
        this.standalone = true;
    }

    /** 是否连接 Server（standalone 模式为 false）。 */
    public boolean isServerEnabled() {
        return !standalone && isConfigured();
    }

    public boolean isConfigured() {
        return Compat.isNotBlank(serverUrl) || (serverHost != null && serverPort > 0);
    }

    public String getServerUrl() {
        if (Compat.isNotBlank(serverUrl)) {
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
        if (Compat.isNotBlank(agentId)) {
            return agentId;
        }
        return "agent-" + getHostname();
    }

    public boolean isReplaceRunning() {
        return replaceRunning;
    }

    public boolean isAutoAttach() {
        return autoAttach;
    }

    public String getProbeJar() {
        return probeJar;
    }

    public static AgentStartupOptions parseCommandLine(String[] args) {
        AgentStartupOptions options = new AgentStartupOptions();
        if (args == null) {
            return options;
        }
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--help".equals(arg) || "-?".equals(arg)) {
                options.help = true;
            } else if ("--host".equals(arg) || "-h".equals(arg)) {
                options.serverHost = nextValue(args, ++i, arg);
            } else if ("--port".equals(arg) || "-p".equals(arg)) {
                options.serverPort = Integer.parseInt(nextValue(args, ++i, arg));
            } else if ("--server".equals(arg) || "-s".equals(arg)) {
                applyServerAddress(options, nextValue(args, ++i, arg));
            } else if ("--app-name".equals(arg) || "-a".equals(arg)) {
                options.appName = nextValue(args, ++i, arg);
            } else if ("--instance-id".equals(arg)) {
                options.instanceId = nextValue(args, ++i, arg);
            } else if ("--agent-id".equals(arg)) {
                options.agentId = nextValue(args, ++i, arg);
            } else if ("--probe-jar".equals(arg)) {
                options.probeJar = nextValue(args, ++i, arg);
            } else if ("--no-auto-attach".equals(arg)) {
                options.autoAttach = false;
            } else if ("--replace".equals(arg)) {
                options.replaceRunning = true;
            } else if ("--standalone".equals(arg)) {
                options.standalone = true;
            } else {
                throw new IllegalArgumentException("Unknown argument: " + arg);
            }
        }
        options.applyDefaults();
        return options;
    }

    public static AgentStartupOptions parseAgentArgs(String agentArgs) {
        AgentStartupOptions options = new AgentStartupOptions();
        if (Compat.isBlank(agentArgs)) {
            return options;
        }
        for (String part : agentArgs.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String key = kv[0].trim();
            String value = kv[1].trim();
            if ("server".equals(key)) {
                applyServerAddress(options, value);
            } else if ("host".equals(key)) {
                options.serverHost = value;
            } else if ("port".equals(key)) {
                options.serverPort = Integer.parseInt(value);
            } else if ("app".equals(key) || "appName".equals(key) || "app-name".equals(key)) {
                options.appName = value;
            } else if ("instanceId".equals(key) || "instance-id".equals(key)) {
                options.instanceId = value;
            } else if ("agentId".equals(key) || "agent-id".equals(key)) {
                options.agentId = value;
            } else if ("probeJar".equals(key) || "probe-jar".equals(key)) {
                options.probeJar = value;
            }
        }
        options.applyDefaults();
        return options;
    }

    public static AgentStartupOptions fromSystemProperties() {
        AgentStartupOptions options = new AgentStartupOptions();
        String url = System.getProperty("jprobe.server.url");
        if (Compat.isNotBlank(url)) {
            options.serverUrl = url;
        }
        String host = System.getProperty("jprobe.server.host");
        if (Compat.isNotBlank(host)) {
            options.serverHost = host;
        }
        String port = System.getProperty("jprobe.server.port");
        if (Compat.isNotBlank(port)) {
            options.serverPort = Integer.parseInt(port);
        }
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
        String probeJar = System.getProperty("jprobe.probe.jar");
        if (Compat.isNotBlank(probeJar)) {
            options.probeJar = probeJar;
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
        if (other.probeJar != null) {
            this.probeJar = other.probeJar;
        }
        if (other.help) {
            this.help = true;
        }
        if (other.replaceRunning) {
            this.replaceRunning = true;
        }
        if (other.standalone) {
            this.standalone = true;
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
        System.out.println("JProbe Agent\n");
        System.out.println("Usage:");
        System.out.println("  java -jar jprobe-agent.jar --server <host:port> [options]");
        System.out.println("  java -jar jprobe-agent.jar --standalone [options]");
        System.out.println("  java -jar jprobe-agent.jar local <command> [options]\n");
        System.out.println("Host Agent 模式（默认，Java 8+ 容器可直接运行，对标 arthas-boot）：");
        System.out.println("  扫描本机 Java 进程，自动 Attach；联网时注册到控制面。\n");
        System.out.println("Options:");
        System.out.println("  -s, --server <host:port>   控制面地址，如 127.0.0.1:9092");
        System.out.println("      --standalone           单机模式：不连接 Server，本机独立完成排查");
        System.out.println("  -h, --host <ip>            控制面 IP");
        System.out.println("  -p, --port <port>          控制面端口");
        System.out.println("  -a, --app-name <name>      应用名称（javaagent 模式使用）");
        System.out.println("      --instance-id <id>     实例 ID（默认自动生成）");
        System.out.println("      --agent-id <id>        Agent ID（默认 agent-<hostname>）");
        System.out.println("      --probe-jar <path>     Attach 用的 probe jar（默认自动解析）");
        System.out.println("      --no-auto-attach       仅发现进程，不自动 Attach");
        System.out.println("      --replace              替换已在运行的 Host Agent（会先 kill 旧进程）");
        System.out.println("      --help                   显示帮助\n");
        System.out.println("本地单机命令（无需 Server）：");
        System.out.println("  local local.list                              列出本机 JVM");
        System.out.println("  local local.invoke -i <id> -c <capability>  执行诊断能力\n");
        System.out.println("javaagent 模式:");
        System.out.println("  java -javaagent:jprobe-probe.jar=mode=ipc,... -jar app.jar\n");
        System.out.println("系统属性（可选）:");
        System.out.println("  -Djprobe.server.host=127.0.0.1");
        System.out.println("  -Djprobe.server.port=9092");
        System.out.println("  -Djprobe.server.url=ws://127.0.0.1:9092/ws/agent");
    }
}
