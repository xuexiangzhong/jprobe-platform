package com.jprobe.probe;

import com.jprobe.core.util.Compat;
import com.jprobe.probe.ipc.LocalChannelServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.instrument.Instrumentation;

/**
 * Probe 启动引导（Java 8 字节码，Attach 后默认 IPC 模式）。
 */
public final class ProbeBootstrap {

    private static final Logger log = LoggerFactory.getLogger(ProbeBootstrap.class);

    private ProbeBootstrap() {
    }

    public static void start(Instrumentation instrumentation) {
        start(instrumentation, ProbeOptions.fromSystemProperties(), null);
    }

    public static void start(Instrumentation instrumentation, ProbeOptions options, String agentArgs) {
        if (isIpcMode(options, agentArgs)) {
            startIpcMode(instrumentation, options, agentArgs);
            return;
        }

        if (options == null || !options.isConfigured()) {
            log.info("Server address not configured, probe running in local-only mode");
            return;
        }

        log.warn("Probe direct WebSocket mode requires JDK 11+; use Host Agent attach (IPC mode) on JDK 8–21");
    }

    private static void startIpcMode(Instrumentation instrumentation, ProbeOptions options, String agentArgs) {
        String instanceId = parseArg(agentArgs, "instanceId", options.getInstanceId());
        String pid = parseArg(agentArgs, "pid", String.valueOf(Compat.getPid()));
        String appName = options.getAppName();
        if ("unknown-app".equals(appName)) {
            appName = System.getProperty("sun.java.command", "unknown-app");
        }

        ProbeContext context = ProbeContext.init(instrumentation, instanceId, appName);
        try {
            LocalChannelServer server = new LocalChannelServer(context, pid);
            server.start();
            log.info("JProbe probe started (ipc mode), instanceId={}, pid={}", instanceId, pid);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to start probe IPC server", e);
        }
    }

    private static boolean isIpcMode(ProbeOptions options, String agentArgs) {
        if (agentArgs != null && agentArgs.contains("mode=ipc")) {
            return true;
        }
        return "ipc".equalsIgnoreCase(System.getProperty("jprobe.mode"));
    }

    private static String parseArg(String agentArgs, String key, String defaultValue) {
        if (agentArgs == null) {
            return defaultValue;
        }
        for (String part : agentArgs.split(",")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && key.equals(kv[0].trim())) {
                return kv[1].trim();
            }
        }
        return defaultValue;
    }
}
