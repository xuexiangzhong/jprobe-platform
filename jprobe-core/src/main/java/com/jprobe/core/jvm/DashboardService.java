package com.jprobe.core.jvm;

import com.jprobe.core.util.Maps;

import java.lang.management.ClassLoadingMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JVM Dashboard 快照（对标 Arthas dashboard 单行指标）。
 */
public class DashboardService {

    public Map<String, Object> collectSnapshot() {
        long now = System.currentTimeMillis();
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        ClassLoadingMXBean classes = ManagementFactory.getClassLoadingMXBean();
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("timestamp", now);
        snapshot.put("uptimeMs", runtime.getUptime());

        Map<String, Object> cpu = new LinkedHashMap<>();
        cpu.put("processLoad", CpuMetricsService.getProcessCpuLoad());
        cpu.put("systemLoad", CpuMetricsService.getSystemCpuLoad());
        cpu.put("systemLoadAverage", os.getSystemLoadAverage());
        cpu.put("availableProcessors", os.getAvailableProcessors());
        snapshot.put("cpu", cpu);

        MemoryUsage heap = memory.getHeapMemoryUsage();
        Map<String, Object> mem = new LinkedHashMap<>();
        mem.put("heapUsed", heap.getUsed());
        mem.put("heapMax", heap.getMax());
        mem.put("heapCommitted", heap.getCommitted());
        mem.put("nonHeapUsed", memory.getNonHeapMemoryUsage().getUsed());
        snapshot.put("memory", mem);

        Map<String, Object> threadStats = new LinkedHashMap<>();
        threadStats.put("count", threads.getThreadCount());
        threadStats.put("peak", threads.getPeakThreadCount());
        threadStats.put("daemon", threads.getDaemonThreadCount());
        long[] deadlocked = threads.findDeadlockedThreads();
        threadStats.put("deadlockedCount", deadlocked == null ? 0 : deadlocked.length);
        snapshot.put("threads", threadStats);

        Map<String, Object> classStats = new LinkedHashMap<>();
        classStats.put("loaded", classes.getLoadedClassCount());
        classStats.put("totalLoaded", classes.getTotalLoadedClassCount());
        snapshot.put("classes", classStats);

        snapshot.put("gc", collectGcStats());
        return snapshot;
    }

    public Map<String, Object> collectStream(int intervalMs, int count) throws InterruptedException {
        int samples = Math.min(Math.max(count, 1), 60);
        int interval = Math.min(Math.max(intervalMs, 200), 10_000);
        List<Map<String, Object>> series = new ArrayList<>(samples);
        for (int i = 0; i < samples; i++) {
            series.add(collectSnapshot());
            if (i < samples - 1) {
                Thread.sleep(interval);
            }
        }
        return Maps.of(
                "samples", series,
                "intervalMs", interval,
                "count", samples
        );
    }

    private List<Map<String, Object>> collectGcStats() {
        List<Map<String, Object>> gcs = new ArrayList<>();
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", gc.getName());
            item.put("collectionCount", gc.getCollectionCount());
            item.put("collectionTimeMs", gc.getCollectionTime());
            gcs.add(item);
        }
        return gcs;
    }
}
