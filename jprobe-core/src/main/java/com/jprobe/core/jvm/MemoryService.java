package com.jprobe.core.jvm;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内存诊断（对标 Arthas memory）。
 */
public class MemoryService {

    public Map<String, Object> collectInfo() {
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("heap", toMemoryMap(memory.getHeapMemoryUsage()));
        info.put("nonHeap", toMemoryMap(memory.getNonHeapMemoryUsage()));
        info.put("pools", listPools());
        return info;
    }

    private List<Map<String, Object>> listPools() {
        List<Map<String, Object>> pools = new ArrayList<>();
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", pool.getName());
            item.put("type", pool.getType().name());
            item.put("usage", toMemoryMap(pool.getUsage()));
            item.put("peakUsage", toMemoryMap(pool.getPeakUsage()));
            pools.add(item);
        }
        return pools;
    }

    private Map<String, Object> toMemoryMap(MemoryUsage usage) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("init", usage.getInit());
        map.put("used", usage.getUsed());
        map.put("committed", usage.getCommitted());
        map.put("max", usage.getMax());
        return map;
    }
}
