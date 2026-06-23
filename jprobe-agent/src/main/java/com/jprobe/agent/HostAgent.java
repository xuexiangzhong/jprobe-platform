package com.jprobe.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jprobe.agent.attach.ProbeAttacher;
import com.jprobe.agent.executor.AgentCommandExecutor;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.agent.registry.JvmProcessInfo;
import com.jprobe.agent.registry.LocalJvmDiscovery;
import com.jprobe.agent.transport.HostAgentWsClient;
import com.jprobe.agent.util.JvmVersionSupport;
import com.jprobe.core.util.Compat;
import com.jprobe.protocol.command.InteractionCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 宿主机 Agent：本机 JVM 发现、Attach、诊断执行。
 * <p>
 * 单机模式下可独立完成排查；联网模式下额外向 Server 注册并响应远程指令。
 */
public class HostAgent {

    private static final Logger log = LoggerFactory.getLogger(HostAgent.class);
    private static final long SCAN_INTERVAL_SECONDS = 10;
    private static final long ATTACH_DELAY_MS = resolveAttachDelayMs();

    private static long resolveAttachDelayMs() {
        long seconds = 30L;
        String property = System.getProperty("jprobe.attach.delay.seconds");
        if (Compat.isNotBlank(property)) {
            seconds = Long.parseLong(property.trim());
        }
        return seconds * 1000L;
    }

    private final AgentStartupOptions options;
    private final LocalJvmDiscovery discovery = new LocalJvmDiscovery();
    private final InstanceTracker instanceTracker = new InstanceTracker();
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final AgentCommandExecutor commandExecutor = new AgentCommandExecutor(instanceTracker, objectMapper);
    private final ScheduledExecutorService scanner = Executors.newSingleThreadScheduledExecutor(new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "jprobe-jvm-scanner");
            t.setDaemon(true);
            return t;
        }
    });

    private ProbeAttacher probeAttacher;
    private HostAgentWsClient wsClient;
    private final long hostPid = Compat.getPid();
    private final AtomicBoolean stopped = new AtomicBoolean(false);

    public HostAgent(AgentStartupOptions options) {
        this.options = options;
    }

    public InstanceTracker getInstanceTracker() {
        return instanceTracker;
    }

    public AgentCommandExecutor getCommandExecutor() {
        return commandExecutor;
    }

    /** 联网模式：连接 Server 并定时同步。 */
    public void start() {
        if (!options.isServerEnabled()) {
            startStandalone();
            return;
        }
        initProbeAttacher();
        wsClient = new HostAgentWsClient(
                options.getServerUrl(),
                options.getAgentId(),
                instanceTracker,
                commandExecutor,
                objectMapper,
                new Runnable() {
                    @Override
                    public void run() {
                        scanOnce();
                    }
                }
        );

        scanOnce();
        wsClient.start();
        startScanner(true);
        log.info("Host Agent started (connected mode), probeJar={}", probeAttacher);
    }

    /** 单机常驻：仅本机扫描与 Attach，不连接 Server。 */
    public void startStandalone() {
        initProbeAttacher();
        scanOnce();
        startScanner(false);
        log.info("Host Agent started (standalone mode), probeJar={}", probeAttacher);
    }

    /** 本地一次性命令：扫描 + Attach，不启动后台线程。 */
    public void startLocalOnly() {
        initProbeAttacher();
        scanOnce();
    }

    public void scanOnce() {
        scanAndAttach();
    }

    private void initProbeAttacher() {
        if (probeAttacher == null) {
            Path probeJar = ProbeJarResolver.resolve(options, HostAgent.class);
            probeAttacher = new ProbeAttacher(probeJar);
        }
    }

    private void startScanner(final boolean syncToServer) {
        scanner.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                scanOnce();
                if (syncToServer && wsClient != null) {
                    wsClient.publishInstances(InteractionCommand.AGENT_HEARTBEAT);
                }
            }
        }, SCAN_INTERVAL_SECONDS, SCAN_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void scanAndAttach() {
        if (stopped.get()) {
            return;
        }
        List<JvmProcessInfo> processes = discovery.listProcesses();
        log.debug("Discovered {} JVM processes", processes.size());

        Set<String> activePids = new HashSet<String>();
        for (JvmProcessInfo process : processes) {
            if (process.pidAsLong() == hostPid) {
                continue;
            }
            activePids.add(process.pid());
            instanceTracker.recordFirstSeen(process.pid());
            String instanceId = instanceTracker.getOrCreateInstanceId(process);

            InstanceTracker.ManagedInstance existing = instanceTracker.get(instanceId);
            if (existing != null && existing.isAttached()) {
                instanceTracker.upsert(process, instanceId, existing.getStatus(), existing.getIpcPort(), null);
                commandExecutor.registerIpcClient(instanceId, existing.getIpcPort());
                continue;
            }

            String status = "discovered";
            Integer ipcPort = null;
            String statusMessage = null;

            if (options.isAutoAttach()) {
                if (!JvmVersionSupport.isProbeCompatible(process.jvmVersion())) {
                    status = "unsupported_jvm";
                    statusMessage = JvmVersionSupport.unsupportedMessage(process.jvmVersion());
                    log.warn("Skip attach pid {} ({}): {}", process.pid(), process.jpsName(), statusMessage);
                } else if (isPermanentAttachFailure(existing)) {
                    status = "attach_failed";
                    statusMessage = existing.getStatusMessage();
                } else if (!isReadyForAttach(process.pid())) {
                    status = "discovered";
                    statusMessage = "等待应用启动完成后再 Attach（默认 " + (ATTACH_DELAY_MS / 1000) + "s）";
                } else {
                    try {
                        ipcPort = probeAttacher.attach(process.pid(), instanceId, process.jvmVersion());
                        commandExecutor.registerIpcClient(instanceId, ipcPort);
                        status = "attached";
                        log.info("Attached instance pid={}, app={}, jps={}, instanceId={}",
                                process.pid(), process.appName(), process.jpsName(), instanceId);
                    } catch (Exception e) {
                        status = "attach_failed";
                        statusMessage = formatAttachError(e);
                        log.warn("Attach failed for pid {} ({}): {}", process.pid(), process.jpsName(), statusMessage, e);
                    }
                }
            }

            InstanceTracker.ManagedInstance previous = instanceTracker.get(instanceId);
            if (previous != null && previous.isAttached() && ipcPort == null) {
                ipcPort = previous.getIpcPort();
                status = previous.getStatus();
                statusMessage = previous.getStatusMessage();
            }

            instanceTracker.upsert(process, instanceId, status, ipcPort, statusMessage);
        }

        for (String removedInstanceId : instanceTracker.removeExcept(activePids)) {
            commandExecutor.unregisterIpcClient(removedInstanceId);
            log.info("Removed stale instance: {}", removedInstanceId);
        }
    }

    public void stop() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        log.info("Host Agent shutting down gracefully...");
        if (wsClient != null) {
            wsClient.stop();
            wsClient = null;
        }
        scanner.shutdown();
        try {
            if (!scanner.awaitTermination(10, TimeUnit.SECONDS)) {
                scanner.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            scanner.shutdownNow();
        }
        log.info("Host Agent stopped");
    }

    private boolean isReadyForAttach(String pid) {
        return System.currentTimeMillis() - instanceTracker.getFirstSeenAt(pid) >= ATTACH_DELAY_MS;
    }

    private static boolean isPermanentAttachFailure(InstanceTracker.ManagedInstance existing) {
        if (existing == null || !"attach_failed".equals(existing.getStatus())) {
            return false;
        }
        String message = existing.getStatusMessage();
        if (Compat.isBlank(message)) {
            return false;
        }
        String lower = message.toLowerCase();
        return lower.contains("agent-class")
                || lower.contains("wrong jar")
                || lower.contains("host agent")
                || lower.contains("manifest");
    }

    private static String formatAttachError(Exception e) {
        String message = e.getMessage();
        Throwable cause = e.getCause();
        if (Compat.isBlank(message) && cause != null) {
            message = cause.getMessage();
        }
        if (Compat.isBlank(message)) {
            message = e.getClass().getSimpleName();
        }
        if (cause != null && Compat.isNotBlank(cause.getMessage())
                && !message.contains(cause.getMessage())) {
            message = message + ": " + cause.getMessage();
        }
        return message;
    }
}
