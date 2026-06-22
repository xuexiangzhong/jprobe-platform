package com.jprobe.agent.registry;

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
        List<JvmProcessInfo> processes = new ArrayList<>();
        try {
            for (com.sun.tools.attach.VirtualMachineDescriptor descriptor
                    : com.sun.tools.attach.VirtualMachine.list()) {
                String pid = descriptor.id();
                String displayName = descriptor.displayName();
                if (shouldSkip(displayName)) {
                    continue;
                }
                processes.add(toProcessInfo(pid, displayName));
            }
        } catch (Exception e) {
            log.warn("Failed to list local JVM processes: {}", e.getMessage());
        }
        return processes;
    }

    private boolean shouldSkip(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return false;
        }
        String lower = displayName.toLowerCase();
        return lower.contains("jprobe-agent")
                || lower.contains("jprobe-server")
                || lower.contains("arthas")
                || lower.contains("jcmd")
                || lower.contains("jstat");
    }

    private JvmProcessInfo toProcessInfo(String pid, String displayName) {
        String appName = extractAppName(displayName);
        String mainClass = displayName;
        String jvmVersion = System.getProperty("java.version");
        long startTime = 0;

        try {
            com.sun.tools.attach.VirtualMachine vm = com.sun.tools.attach.VirtualMachine.attach(pid);
            try {
                jvmVersion = vm.getSystemProperties().getProperty("java.version", jvmVersion);
                String command = vm.getSystemProperties().getProperty("sun.java.command", displayName);
                mainClass = command;
                appName = extractAppName(command);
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

        return new JvmProcessInfo(pid, displayName, mainClass, jvmVersion, startTime, appName);
    }

    static String extractAppName(String command) {
        if (command == null || command.isBlank()) {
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
