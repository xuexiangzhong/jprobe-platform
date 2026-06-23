package com.jprobe.agent.attach;

import com.jprobe.agent.ProbeJarResolver;
import com.jprobe.agent.util.JvmVersionSupport;
import com.jprobe.core.util.Compat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 动态 Attach Probe 到目标 JVM。
 */
public class ProbeAttacher {

    private static final Logger log = LoggerFactory.getLogger(ProbeAttacher.class);
    private static final long PORT_WAIT_TIMEOUT_MS = 15_000;

    private final Path probeJarPath;

    public ProbeAttacher(Path probeJarPath) {
        this.probeJarPath = probeJarPath;
    }

    public int attach(String pid, String instanceId) throws Exception {
        return attach(pid, instanceId, null);
    }

    public int attach(String pid, String instanceId, String knownJavaVersion) throws Exception {
        if (knownJavaVersion != null && !JvmVersionSupport.isProbeCompatible(knownJavaVersion)) {
            throw new UnsupportedOperationException(JvmVersionSupport.unsupportedMessage(knownJavaVersion));
        }
        com.sun.tools.attach.VirtualMachine vm = com.sun.tools.attach.VirtualMachine.attach(pid);
        try {
            String javaVersion = vm.getSystemProperties().getProperty("java.version", knownJavaVersion);
            if (!JvmVersionSupport.isProbeCompatible(javaVersion)) {
                throw new UnsupportedOperationException(JvmVersionSupport.unsupportedMessage(javaVersion));
            }

            Integer existingPort = resolveIpcPort(vm, pid);
            if (isProbeLoaded(vm)) {
                if (existingPort != null) {
                    log.info("Probe already attached to pid {}, ipcPort={}", pid, existingPort);
                    return existingPort;
                }
                log.info("Probe already loaded on pid {}, waiting for IPC port", pid);
            } else {
            String agentArgs = "mode=ipc,instanceId=" + instanceId + ",pid=" + pid;
            ProbeJarResolver.validateProbeJar(probeJarPath);
            vm.loadAgent(probeJarPath.toAbsolutePath().toString(), agentArgs);
                log.info("Attached probe to pid {}, instanceId={}", pid, instanceId);
            }

            Integer port = waitForIpcPort(vm, pid);
            if (port == null) {
                String targetTmp = vm.getSystemProperties().getProperty("java.io.tmpdir", "?");
                throw new IllegalStateException(
                        "Probe IPC port not available for pid " + pid
                                + " (target java.io.tmpdir=" + targetTmp + ")");
            }
            return port;
        } finally {
            vm.detach();
        }
    }

    /**
     * Probe 在目标 JVM 内设置 System Property；Attach 期间通过目标 JVM 属性读取，而非 Host Agent 的 tmpdir。
     */
    private boolean isProbeLoaded(com.sun.tools.attach.VirtualMachine vm) {
        try {
            if ("true".equals(vm.getSystemProperties().getProperty("jprobe.loaded"))) {
                return true;
            }
            String loaded = vm.getAgentProperties().getProperty("jprobe.loaded");
            return "true".equals(loaded);
        } catch (Exception e) {
            return false;
        }
    }

    private Integer resolveIpcPort(com.sun.tools.attach.VirtualMachine vm, String pid) {
        try {
            String portStr = vm.getSystemProperties().getProperty("jprobe.ipc.port");
            if (Compat.isNotBlank(portStr)) {
                return Integer.parseInt(portStr.trim());
            }
        } catch (Exception e) {
            log.debug("Unable to read jprobe.ipc.port from target JVM pid {}: {}", pid, e.getMessage());
        }
        return readIpcPortFile(vm, pid);
    }

    private Integer readIpcPortFile(com.sun.tools.attach.VirtualMachine vm, String pid) {
        try {
            String tmpDir = vm.getSystemProperties().getProperty("java.io.tmpdir");
            if (Compat.isBlank(tmpDir)) {
                tmpDir = System.getProperty("java.io.tmpdir");
            }
            Path portFile = Paths.get(tmpDir, "jprobe-ipc-" + pid + ".port");
            if (!Files.exists(portFile)) {
                return null;
            }
            byte[] bytes = Files.readAllBytes(portFile);
            return Integer.parseInt(new String(bytes, StandardCharsets.UTF_8).trim());
        } catch (Exception e) {
            log.debug("Unable to read IPC port file for pid {}: {}", pid, e.getMessage());
            return null;
        }
    }

    private Integer waitForIpcPort(com.sun.tools.attach.VirtualMachine vm, String pid) throws InterruptedException {
        long deadline = System.currentTimeMillis() + PORT_WAIT_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            Integer port = resolveIpcPort(vm, pid);
            if (port != null) {
                return port;
            }
            Thread.sleep(200);
        }
        return null;
    }

    public static Path ipcPortFile(String pid) {
        return Paths.get(System.getProperty("java.io.tmpdir"), "jprobe-ipc-" + pid + ".port");
    }
}
