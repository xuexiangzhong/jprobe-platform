package com.jprobe.core.jvm;

import com.jprobe.core.util.Compat;

import java.lang.management.ClassLoadingMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * JVM 信息服务。
 */
public class VmInfoService {

    public Map<String, Object> collectInfo() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        ClassLoadingMXBean classLoading = ManagementFactory.getClassLoadingMXBean();
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("jvmName", runtime.getVmName());
        info.put("jvmVersion", runtime.getVmVersion());
        info.put("jvmVendor", runtime.getVmVendor());
        info.put("specVersion", runtime.getSpecVersion());
        info.put("pid", Compat.getPid());
        info.put("startTime", runtime.getStartTime());
        info.put("uptimeMs", runtime.getUptime());
        info.put("inputArguments", runtime.getInputArguments());
        info.put("heap", toMemoryMap(memory.getHeapMemoryUsage()));
        info.put("nonHeap", toMemoryMap(memory.getNonHeapMemoryUsage()));
        info.put("loadedClassCount", classLoading.getLoadedClassCount());
        info.put("totalLoadedClassCount", classLoading.getTotalLoadedClassCount());
        info.put("unloadedClassCount", classLoading.getUnloadedClassCount());
        info.put("osName", os.getName());
        info.put("osArch", os.getArch());
        info.put("osVersion", os.getVersion());
        info.put("availableProcessors", os.getAvailableProcessors());
        info.put("systemLoadAverage", os.getSystemLoadAverage());
        info.put("processCpuLoad", CpuMetricsService.getProcessCpuLoad());
        info.put("systemCpuLoad", CpuMetricsService.getSystemCpuLoad());
        info.put("gc", collectGcInfo());
        return info;
    }

    private Map<String, Object> toMemoryMap(MemoryUsage usage) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("init", usage.getInit());
        map.put("used", usage.getUsed());
        map.put("committed", usage.getCommitted());
        map.put("max", usage.getMax());
        return map;
    }

    private List<Map<String, Object>> collectGcInfo() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .map(this::toGcMap)
                .collect(Collectors.toList());
    }

    private Map<String, Object> toGcMap(GarbageCollectorMXBean gc) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", gc.getName());
        map.put("collectionCount", gc.getCollectionCount());
        map.put("collectionTimeMs", gc.getCollectionTime());
        return map;
    }
}
