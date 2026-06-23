package com.jprobe.core.jvm;

import com.jprobe.core.util.Maps;

import java.lang.management.ClassLoadingMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
        mem.put("heapUsagePercent", usagePercent(heap));
        snapshot.put("memory", mem);
        snapshot.put("memoryPools", collectMemoryPoolSummary());

        Map<String, Object> threadStats = new LinkedHashMap<>();
        threadStats.put("count", threads.getThreadCount());
        threadStats.put("peak", threads.getPeakThreadCount());
        threadStats.put("daemon", threads.getDaemonThreadCount());
        // 快照轮询路径不做死锁检测（findDeadlockedThreads 在高压 JVM 上可能阻塞数秒），请用 thread.deadlock
        threadStats.put("deadlockedCount", 0);
        threadStats.put("states", collectThreadStateCounts(threads));
        snapshot.put("threads", threadStats);

        Map<String, Object> classStats = new LinkedHashMap<>();
        classStats.put("loaded", classes.getLoadedClassCount());
        classStats.put("totalLoaded", classes.getTotalLoadedClassCount());
        snapshot.put("classes", classStats);

        snapshot.put("gc", collectGcStats());
        return snapshot;
    }

    /**
     * 线程状态分布（无栈采集，仅 getThreadInfo(ids, 0) 计数）。
     */
    private Map<String, Integer> collectThreadStateCounts(ThreadMXBean threads) {
        Map<String, Integer> states = new LinkedHashMap<>();
        states.put("RUNNABLE", 0);
        states.put("BLOCKED", 0);
        states.put("WAITING", 0);
        states.put("TIMED_WAITING", 0);
        states.put("NEW", 0);
        states.put("TERMINATED", 0);

        long[] ids = threads.getAllThreadIds();
        if (ids.length == 0) {
            return states;
        }
        ThreadInfo[] infos = threads.getThreadInfo(ids, 0);
        for (ThreadInfo info : infos) {
            if (info == null) {
                continue;
            }
            String state = info.getThreadState().name();
            states.merge(state, 1, Integer::sum);
        }
        return states;
    }

    /**
     * 关键内存池摘要（Eden / Old / Metaspace 等），避免完整 memory.info 的 peakUsage 遍历。
     */
    private List<Map<String, Object>> collectMemoryPoolSummary() {
        List<Map<String, Object>> summary = new ArrayList<>();
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (!isKeyMemoryPool(pool)) {
                continue;
            }
            String name = pool.getName();
            MemoryUsage usage = pool.getUsage();
            if (usage == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", name);
            item.put("type", pool.getType().name());
            item.put("used", usage.getUsed());
            item.put("max", usage.getMax());
            item.put("committed", usage.getCommitted());
            item.put("usagePercent", usagePercent(usage));
            summary.add(item);
        }
        return summary;
    }

    /**
     * 内存使用率：优先 used/max；max 未定义（-1）时回退 used/committed。
     */
    static double usagePercent(MemoryUsage usage) {
        if (usage == null) {
            return -1d;
        }
        long used = usage.getUsed();
        long max = usage.getMax();
        if (max > 0) {
            return (double) used / max;
        }
        long committed = usage.getCommitted();
        if (committed > 0) {
            return (double) used / committed;
        }
        return -1d;
    }

    private static boolean isKeyMemoryPool(MemoryPoolMXBean pool) {
        MemoryType type = pool.getType();
        if (type != MemoryType.HEAP && type != MemoryType.NON_HEAP) {
            return false;
        }
        String lower = pool.getName().toLowerCase(Locale.ROOT);
        // 跳过 Code Cache 等低诊断价值池
        if (lower.contains("code cache") || lower.contains("codeheap")) {
            return false;
        }
        return true;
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
