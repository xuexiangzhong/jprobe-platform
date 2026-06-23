package com.jprobe.core.jvm;

import org.junit.jupiter.api.Test;

import java.lang.management.MemoryUsage;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DashboardServiceTest {

    @Test
    void collectSnapshotIncludesMemoryPoolsAndHeapUsage() {
        DashboardService service = new DashboardService();
        Map<String, Object> snapshot = service.collectSnapshot();

        @SuppressWarnings("unchecked")
        Map<String, Object> memory = (Map<String, Object>) snapshot.get("memory");
        assertNotNull(memory);
        double heapUsagePercent = (double) memory.get("heapUsagePercent");
        assertTrue(heapUsagePercent >= 0, "heapUsagePercent should be computable");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> pools = (List<Map<String, Object>>) snapshot.get("memoryPools");
        assertNotNull(pools);
        assertFalse(pools.isEmpty(), "memoryPools should not be empty on a normal JVM");
    }

    @Test
    void usagePercentFallsBackToCommittedWhenMaxUndefined() {
        MemoryUsage usage = new MemoryUsage(0, 512, 1024, -1);
        double percent = DashboardService.usagePercent(usage);
        assertEquals(0.5d, percent, 0.001);
    }
}
