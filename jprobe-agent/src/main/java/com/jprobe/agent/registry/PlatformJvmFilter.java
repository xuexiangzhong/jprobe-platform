package com.jprobe.agent.registry;

import com.jprobe.core.util.Compat;

/**
 * 判断 JVM 是否为 JProbe 平台自身进程，避免 Attach 到 server/agent 导致日志刷屏。
 */
public final class PlatformJvmFilter {

    private PlatformJvmFilter() {
    }

    public static boolean shouldSkip(String jpsDisplayName, String sunJavaCommand) {
        if (shouldSkipDisplayName(jpsDisplayName)) {
            return true;
        }
        return shouldSkipCommand(sunJavaCommand);
    }

    public static boolean shouldSkipDisplayName(String displayName) {
        if (Compat.isBlank(displayName)) {
            return false;
        }
        String lower = displayName.toLowerCase();
        return containsAny(lower,
                "jprobe-agent",
                "jprobe-probe",
                "jprobe-server",
                "jprobeserverapplication",
                "hostagentmain",
                "probeagent",
                "demoapp",
                "arthas",
                "jcmd",
                "jstat",
                "jps-builders",
                "jps.cmdline",
                "buildmain",
                "jetbrains.jps");
    }

    public static boolean shouldSkipCommand(String command) {
        if (Compat.isBlank(command)) {
            return false;
        }
        String lower = command.toLowerCase();
        if (containsAny(lower,
                "jprobe-agent",
                "jprobe-probe",
                "jprobe-server",
                "com.jprobe.server",
                "com.jprobe.agent.hostagentmain",
                "com.jprobe.probe.probeagent",
                "com.jprobe.agent.demoapp",
                "hostagentmain",
                "jprobeserverapplication")) {
            return true;
        }
        // Spring Boot fat jar 在 jps 中常显示为 JarLauncher，需看启动命令里的 jar 名
        if (lower.contains("jarlauncher") || lower.contains("spring-boot-loader")) {
            return lower.contains("jprobe-server")
                    || lower.contains("jprobe-agent")
                    || lower.contains("jprobe-probe");
        }
        return false;
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
