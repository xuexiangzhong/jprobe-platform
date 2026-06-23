package com.jprobe.agent.registry;

/**
 * 本机 Java 进程信息。
 */
public final class JvmProcessInfo {

    private final String pid;
    private final String jpsName;
    private final String mainClass;
    private final String jvmVersion;
    private final long startTime;
    private final String appName;

    public JvmProcessInfo(String pid, String jpsName, String mainClass,
                          String jvmVersion, long startTime, String appName) {
        this.pid = pid;
        this.jpsName = jpsName;
        this.mainClass = mainClass;
        this.jvmVersion = jvmVersion;
        this.startTime = startTime;
        this.appName = appName;
    }

    public String pid() {
        return pid;
    }

    public String jpsName() {
        return jpsName;
    }

    public String mainClass() {
        return mainClass;
    }

    public String jvmVersion() {
        return jvmVersion;
    }

    public long startTime() {
        return startTime;
    }

    public String appName() {
        return appName;
    }

    public long pidAsLong() {
        return Long.parseLong(pid);
    }
}
