package com.jprobe.agent.registry;

/**
 * 本机 Java 进程信息。
 */
public record JvmProcessInfo(
        String pid,
        String displayName,
        String mainClass,
        String jvmVersion,
        long startTime,
        String appName
) {
    public long pidAsLong() {
        return Long.parseLong(pid);
    }
}
