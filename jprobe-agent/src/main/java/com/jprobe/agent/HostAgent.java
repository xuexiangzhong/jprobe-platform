package com.jprobe.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jprobe.agent.attach.ProbeAttacher;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.agent.registry.JvmProcessInfo;
import com.jprobe.agent.registry.LocalJvmDiscovery;
import com.jprobe.agent.transport.HostAgentWsClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 宿主机 Agent：发现本机 JVM、Attach Probe、向 Server 注册全部实例。
 */
public class HostAgent {

    private static final Logger log = LoggerFactory.getLogger(HostAgent.class);
    private static final long SCAN_INTERVAL_SECONDS = 10;

    private final AgentStartupOptions options;
    private final LocalJvmDiscovery discovery = new LocalJvmDiscovery();
    private final InstanceTracker instanceTracker = new InstanceTracker();
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final ScheduledExecutorService scanner = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jprobe-jvm-scanner");
        t.setDaemon(true);
        return t;
    });

    private ProbeAttacher probeAttacher;
    private HostAgentWsClient wsClient;
    private final long hostPid = ProcessHandle.current().pid();

    public HostAgent(AgentStartupOptions options) {
        this.options = options;
    }

    public void start() {
        Path probeJar = resolveProbeJar();
        probeAttacher = new ProbeAttacher(probeJar);

        wsClient = new HostAgentWsClient(
                options.getServerUrl(),
                options.getAgentId(),
                instanceTracker,
                objectMapper,
                this::scanAndAttach
        );

        scanAndAttach();
        wsClient.start();

        scanner.scheduleAtFixedRate(this::scanAndSync, SCAN_INTERVAL_SECONDS,
                SCAN_INTERVAL_SECONDS, TimeUnit.SECONDS);
        log.info("Host Agent started, probeJar={}", probeJar);
    }

    private void scanAndSync() {
        scanAndAttach();
        wsClient.publishInstances("heartbeat");
    }

    private void scanAndAttach() {
        List<JvmProcessInfo> processes = discovery.listProcesses();
        log.debug("Discovered {} JVM processes", processes.size());

        for (JvmProcessInfo process : processes) {
            if (process.pidAsLong() == hostPid) {
                continue;
            }
            String instanceId = instanceTracker.getOrCreateInstanceId(process);

            InstanceTracker.ManagedInstance existing = instanceTracker.get(instanceId);
            if (existing != null && existing.isAttached()) {
                instanceTracker.upsert(process, instanceId, existing.status(), existing.ipcPort());
                wsClient.registerIpcClient(instanceId, existing.ipcPort());
                continue;
            }

            String status = "discovered";
            Integer ipcPort = null;

            if (options.isAutoAttach()) {
                try {
                    ipcPort = probeAttacher.attach(process.pid(), instanceId);
                    wsClient.registerIpcClient(instanceId, ipcPort);
                    status = "attached";
                    log.info("Attached instance pid={}, app={}, instanceId={}", process.pid(),
                            process.appName(), instanceId);
                } catch (Exception e) {
                    status = "attach_failed";
                    log.warn("Attach failed for pid {} ({}): {}", process.pid(), process.appName(), e.getMessage());
                }
            }

            InstanceTracker.ManagedInstance previous = instanceTracker.get(instanceId);
            if (previous != null && previous.isAttached() && ipcPort == null) {
                ipcPort = previous.ipcPort();
                status = previous.status();
            }

            instanceTracker.upsert(process, instanceId, status, ipcPort);
        }
    }

    private Path resolveProbeJar() {
        try {
            return Path.of(HostAgent.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (Exception e) {
            throw new IllegalStateException("Unable to locate probe jar", e);
        }
    }

    public void stop() {
        scanner.shutdownNow();
    }
}
