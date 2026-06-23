package com.jprobe.agent.util;

import com.jprobe.core.util.Compat;

/**
 * 解析目标 JVM 版本。Probe（jprobe-probe）为 Java 8 字节码，可 Attach 到 JDK 8–21。
 */
public final class JvmVersionSupport {

    /** 目标 JVM 最低主版本（Java 8）。 */
    public static final int MIN_PROBE_JAVA_MAJOR = 8;

    /** 当前 Probe 已验证支持的最高主版本。 */
    public static final int MAX_PROBE_JAVA_MAJOR = 21;

    private JvmVersionSupport() {
    }

    public static int parseMajor(String javaVersion) {
        if (Compat.isBlank(javaVersion)) {
            return 0;
        }
        String version = javaVersion.trim();
        if (version.startsWith("1.")) {
            int end = version.indexOf('.', 2);
            String segment = end > 0 ? version.substring(2, end) : version.substring(2);
            try {
                return Integer.parseInt(segment);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        int dot = version.indexOf('.');
        String major = dot > 0 ? version.substring(0, dot) : version;
        int dash = major.indexOf('-');
        if (dash > 0) {
            major = major.substring(0, dash);
        }
        try {
            return Integer.parseInt(major);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static boolean isProbeCompatible(String javaVersion) {
        int major = parseMajor(javaVersion);
        return major >= MIN_PROBE_JAVA_MAJOR && major <= MAX_PROBE_JAVA_MAJOR;
    }

    public static String unsupportedMessage(String javaVersion) {
        int major = parseMajor(javaVersion);
        if (major > 0 && major < MIN_PROBE_JAVA_MAJOR) {
            return "目标 JVM Java " + major
                    + " 不支持 Attach Probe（需要 Java " + MIN_PROBE_JAVA_MAJOR + "+）";
        }
        if (major > MAX_PROBE_JAVA_MAJOR) {
            return "目标 JVM Java " + major
                    + " 尚未验证（当前支持 Java " + MIN_PROBE_JAVA_MAJOR + "–" + MAX_PROBE_JAVA_MAJOR + "）";
        }
        return "目标 JVM Java " + (major > 0 ? major : "?") + " 不支持 Attach Probe";
    }
}
