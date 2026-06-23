package com.jprobe.core.instrumentation;

import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;
import com.jprobe.core.util.PatternMatcher;

import java.lang.instrument.Instrumentation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collectors;

/**
 * method.monitor：方法调用次数与耗时统计（对标 Arthas monitor）。
 */
public class MonitorService {

    private static final MonitorService INSTANCE = new MonitorService();

    public static MonitorService getInstance() {
        return INSTANCE;
    }

    private final ConcurrentHashMap<String, MonitorSession> sessions = new ConcurrentHashMap<>();
    private Instrumentation instrumentation;

    public void bind(Instrumentation instrumentation) {
        InstrumentationCoordinator.bind(instrumentation);
        this.instrumentation = instrumentation;
    }

    public Set<String> activeClassPatterns() {
        return sessions.values().stream()
                .filter(s -> s.active)
                .map(MonitorSession::classPattern)
                .collect(Collectors.toSet());
    }

    public Map<String, Object> start(String classPattern, String methodPattern) {
        ensureInstrumentation();
        String sessionId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        MonitorSession session = new MonitorSession(
                sessionId,
                normalize(classPattern, "*"),
                normalize(methodPattern, "*")
        );
        sessions.put(sessionId, session);
        InstrumentationCoordinator.refresh();
        return Maps.of(
                "sessionId", sessionId,
                "status", "started",
                "classPattern", session.classPattern(),
                "methodPattern", session.methodPattern()
        );
    }

    public Map<String, Object> stop(String sessionId) {
        MonitorSession removed = sessions.remove(sessionId);
        if (removed == null) {
            throw new IllegalArgumentException("Monitor session not found: " + sessionId);
        }
        removed.active = false;
        InstrumentationCoordinator.refresh();
        return Maps.of("sessionId", sessionId, "status", "stopped");
    }

    public Map<String, Object> poll(String sessionId, boolean reset) {
        MonitorSession session = sessions.get(sessionId);
        if (session == null) {
            throw new IllegalArgumentException("Monitor session not found: " + sessionId);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MethodStats stats : session.stats.values()) {
            rows.add(stats.snapshot(reset));
        }
        rows.sort((a, b) -> String.valueOf(a.get("className")).compareTo(String.valueOf(b.get("className"))));
        return Maps.of(
                "sessionId", sessionId,
                "timestamp", System.currentTimeMillis(),
                "rows", rows,
                "active", session.active
        );
    }

    void record(String className, String methodName, Throwable thrown, long costMs) {
        if (sessions.isEmpty()) {
            return;
        }
        for (MonitorSession session : sessions.values()) {
            if (!session.active) {
                continue;
            }
            if (!PatternMatcher.matches(className, session.classPattern())) {
                continue;
            }
            if (!PatternMatcher.matches(methodName, session.methodPattern())) {
                continue;
            }
            session.record(className, methodName, thrown, costMs);
        }
    }

    private void ensureInstrumentation() {
        if (instrumentation == null) {
            throw new IllegalStateException("MonitorService not bound to Instrumentation");
        }
    }

    private static String normalize(String pattern, String defaultValue) {
        if (Compat.isBlank(pattern)) {
            return defaultValue;
        }
        return pattern.trim();
    }

    private static final class MonitorSession {
        private final String sessionId;
        private final String classPattern;
        private final String methodPattern;
        private final ConcurrentHashMap<String, MethodStats> stats = new ConcurrentHashMap<>();
        private volatile boolean active = true;

        private MonitorSession(String sessionId, String classPattern, String methodPattern) {
            this.sessionId = sessionId;
            this.classPattern = classPattern;
            this.methodPattern = methodPattern;
        }

        String classPattern() {
            return classPattern;
        }

        String methodPattern() {
            return methodPattern;
        }

        void record(String className, String methodName, Throwable thrown, long costMs) {
            String key = className + "#" + methodName;
            stats.computeIfAbsent(key, ignored -> new MethodStats(className, methodName))
                    .record(thrown, costMs);
        }
    }

    private static final class MethodStats {
        private final String className;
        private final String methodName;
        private final LongAdder total = new LongAdder();
        private final LongAdder success = new LongAdder();
        private final LongAdder failed = new LongAdder();
        private final LongAdder totalCostMs = new LongAdder();
        private final AtomicLong minCostMs = new AtomicLong(Long.MAX_VALUE);
        private final AtomicLong maxCostMs = new AtomicLong(0);

        private MethodStats(String className, String methodName) {
            this.className = className;
            this.methodName = methodName;
        }

        void record(Throwable thrown, long costMs) {
            total.increment();
            if (thrown == null) {
                success.increment();
            } else {
                failed.increment();
            }
            totalCostMs.add(costMs);
            minCostMs.updateAndGet(current -> Math.min(current, costMs));
            maxCostMs.updateAndGet(current -> Math.max(current, costMs));
        }

        Map<String, Object> snapshot(boolean reset) {
            long totalCount = total.sum();
            long successCount = success.sum();
            long failedCount = failed.sum();
            long costSum = totalCostMs.sum();
            long min = minCostMs.get() == Long.MAX_VALUE ? 0 : minCostMs.get();
            long max = maxCostMs.get();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("className", className);
            row.put("methodName", methodName);
            row.put("total", totalCount);
            row.put("success", successCount);
            row.put("failed", failedCount);
            row.put("avgCostMs", totalCount == 0 ? 0 : (double) costSum / totalCount);
            row.put("minCostMs", min);
            row.put("maxCostMs", max);

            if (reset) {
                total.reset();
                success.reset();
                failed.reset();
                totalCostMs.reset();
                minCostMs.set(Long.MAX_VALUE);
                maxCostMs.set(0);
            }
            return row;
        }
    }
}
