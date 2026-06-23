package com.jprobe.agent.registry;

import com.jprobe.core.util.Compat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 扫描本机 Java 进程（对标 arthas-boot 列表）。
 */
public class LocalJvmDiscovery {

    private static final Logger log = LoggerFactory.getLogger(LocalJvmDiscovery.class);

    public List<JvmProcessInfo> listProcesses() {
        List<JvmProcessInfo> processes = new ArrayList<JvmProcessInfo>();
        try {
            for (com.sun.tools.attach.VirtualMachineDescriptor descriptor
                    : com.sun.tools.attach.VirtualMachine.list()) {
                String pid = descriptor.id();
                String displayName = descriptor.displayName();
                if (PlatformJvmFilter.shouldSkipDisplayName(displayName)) {
                    continue;
                }
                JvmProcessInfo info = toProcessInfo(pid, displayName);
                if (PlatformJvmFilter.shouldSkip(displayName, info.mainClass())) {
                    log.debug("Skip platform JVM pid={}, command={}", pid, info.mainClass());
                    continue;
                }
                processes.add(info);
            }
        } catch (Exception e) {
            log.warn("Failed to list local JVM processes: {}", e.getMessage());
        }
        return processes;
    }

    private JvmProcessInfo toProcessInfo(String pid, String jpsDisplayName) {
        String jpsName = jpsDisplayName != null ? jpsDisplayName.trim() : "";
        String appName = extractAppName(jpsName);
        String mainClass = jpsName;
        String jvmVersion = System.getProperty("java.version");
        long startTime = 0;

        try {
            com.sun.tools.attach.VirtualMachine vm = com.sun.tools.attach.VirtualMachine.attach(pid);
            try {
                jvmVersion = vm.getSystemProperties().getProperty("java.version", jvmVersion);
                String command = vm.getSystemProperties().getProperty("sun.java.command", "");
                if (Compat.isNotBlank(command)) {
                    mainClass = command.trim();
                    appName = extractAppName(command);
                } else if (Compat.isNotBlank(jpsName)) {
                    mainClass = jpsName;
                    appName = extractAppName(jpsName);
                }
                String startTimeProp = vm.getSystemProperties().getProperty("jprobe.start.time");
                if (startTimeProp != null) {
                    startTime = Long.parseLong(startTimeProp);
                }
            } finally {
                vm.detach();
            }
        } catch (Exception e) {
            log.debug("Unable to inspect pid {}: {}", pid, e.getMessage());
        }

        if ("unknown-app".equals(appName) && Compat.isNotBlank(jpsName)) {
            appName = shortLabel(jpsName);
        }

        return new JvmProcessInfo(pid, jpsName, mainClass, jvmVersion, startTime, appName);
    }

    /** jps 短名兜底：取 displayName 最后一段或 jar 名。 */
    static String shortLabel(String jpsName) {
        String trimmed = jpsName.trim();
        if (trimmed.contains(".jar")) {
            return extractAppName(trimmed);
        }
        if (trimmed.contains(" ")) {
            return trimmed.split("\\s+")[0];
        }
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (slash >= 0 && slash < trimmed.length() - 1) {
            return trimmed.substring(slash + 1);
        }
        return trimmed;
    }

    static String extractAppName(String command) {
        if (Compat.isBlank(command)) {
            return "unknown-app";
        }
        String trimmed = command.trim();
        if (trimmed.contains(".jar")) {
            for (String part : trimmed.split("\\s+")) {
                if (part.endsWith(".jar")) {
                    String name = part.substring(part.lastIndexOf('/') + 1);
                    name = name.substring(name.lastIndexOf('\\') + 1);
                    return name.replace(".jar", "");
                }
            }
        }
        if (trimmed.contains(" ")) {
            return trimmed.split("\\s+")[0];
        }
        int dot = trimmed.lastIndexOf('.');
        return dot > 0 ? trimmed.substring(dot + 1) : trimmed;
    }
}
