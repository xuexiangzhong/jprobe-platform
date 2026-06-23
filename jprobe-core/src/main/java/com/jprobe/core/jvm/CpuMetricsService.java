package com.jprobe.core.jvm;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;

/**
 * 进程与系统 CPU 指标（HotSpot {@code com.sun.management} 扩展）。
 */
public final class CpuMetricsService {

    private CpuMetricsService() {
    }

    public static double getProcessCpuLoad() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        if (os instanceof com.sun.management.OperatingSystemMXBean) {
            com.sun.management.OperatingSystemMXBean sunOs =
                    (com.sun.management.OperatingSystemMXBean) os;
            double load = sunOs.getProcessCpuLoad();
            return load >= 0 ? load : -1;
        }
        return -1;
    }

    public static double getSystemCpuLoad() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        if (os instanceof com.sun.management.OperatingSystemMXBean) {
            com.sun.management.OperatingSystemMXBean sunOs =
                    (com.sun.management.OperatingSystemMXBean) os;
            double load = sunOs.getSystemCpuLoad();
            return load >= 0 ? load : -1;
        }
        return -1;
    }
}
