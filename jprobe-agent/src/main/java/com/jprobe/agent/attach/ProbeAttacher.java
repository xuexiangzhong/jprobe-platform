package com.jprobe.agent.attach;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * 动态 Attach Probe 到目标 JVM。
 */
public class ProbeAttacher {

    private static final Logger log = LoggerFactory.getLogger(ProbeAttacher.class);
    private static final Duration PORT_WAIT_TIMEOUT = Duration.ofSeconds(15);

    private final Path probeJarPath;

    public ProbeAttacher(Path probeJarPath) {
        this.probeJarPath = probeJarPath;
    }

    public int attach(String pid, String instanceId) throws Exception {
        com.sun.tools.attach.VirtualMachine vm = com.sun.tools.attach.VirtualMachine.attach(pid);
        try {
            if (isProbeLoaded(vm)) {
                Integer existingPort = readIpcPort(pid);
                if (existingPort != null) {
                    log.info("Probe already attached to pid {}, ipcPort={}", pid, existingPort);
                    return existingPort;
                }
            }

            String agentArgs = "mode=ipc,instanceId=" + instanceId + ",pid=" + pid;
            vm.loadAgent(probeJarPath.toAbsolutePath().toString(), agentArgs);
            log.info("Attached probe to pid {}, instanceId={}", pid, instanceId);

            Integer port = waitForIpcPort(pid);
            if (port == null) {
                throw new IllegalStateException("Probe IPC port not available for pid " + pid);
            }
            return port;
        } finally {
            vm.detach();
        }
    }

    private boolean isProbeLoaded(com.sun.tools.attach.VirtualMachine vm) {
        try {
            String loaded = vm.getAgentProperties().getProperty("jprobe.loaded");
            return "true".equals(loaded);
        } catch (Exception e) {
            return false;
        }
    }

    private Integer readIpcPort(String pid) {
        try {
            Path portFile = ipcPortFile(pid);
            if (!Files.exists(portFile)) {
                return null;
            }
            return Integer.parseInt(Files.readString(portFile).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private Integer waitForIpcPort(String pid) throws InterruptedException {
        long deadline = System.currentTimeMillis() + PORT_WAIT_TIMEOUT.toMillis();
        while (System.currentTimeMillis() < deadline) {
            Integer port = readIpcPort(pid);
            if (port != null) {
                return port;
            }
            Thread.sleep(200);
        }
        return null;
    }

    public static Path ipcPortFile(String pid) {
        return Path.of(System.getProperty("java.io.tmpdir"), "jprobe-ipc-" + pid + ".port");
    }
}
