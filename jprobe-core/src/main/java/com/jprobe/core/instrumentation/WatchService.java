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
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * method.watch：按类模式精确增强，支持 minCostMs 条件过滤。
 */
public class WatchService {

    private static final int MAX_EVENTS_PER_SESSION = 2000;

    private static final WatchService INSTANCE = new WatchService();

    public static WatchService getInstance() {
        return INSTANCE;
    }

    private final ConcurrentHashMap<String, WatchSession> sessions = new ConcurrentHashMap<>();
    private Instrumentation instrumentation;

    public void bind(Instrumentation instrumentation) {
        InstrumentationCoordinator.bind(instrumentation);
        this.instrumentation = instrumentation;
    }

    public Set<String> activeClassPatterns() {
        return sessions.values().stream()
                .filter(s -> s.active)
                .map(WatchSession::classPattern)
                .collect(Collectors.toSet());
    }

    public Map<String, Object> start(String classPattern, String methodPattern,
                                     boolean includeParams, boolean includeReturn,
                                     boolean includeCost, long minCostMs) {
        ensureInstrumentation();
        String sessionId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        WatchSession session = new WatchSession(
                sessionId,
                normalize(classPattern, "*"),
                normalize(methodPattern, "*"),
                includeParams,
                includeReturn,
                includeCost,
                Math.max(minCostMs, 0)
        );
        sessions.put(sessionId, session);
        InstrumentationCoordinator.refresh();
        return Maps.of(
                "sessionId", sessionId,
                "status", "started",
                "classPattern", session.classPattern(),
                "methodPattern", session.methodPattern(),
                "minCostMs", session.minCostMs(),
                "enhancedClasses", EnhancementSupport.findLoadedClasses(instrumentation, session.classPattern()).size()
        );
    }

    public Map<String, Object> stop(String sessionId) {
        WatchSession removed = sessions.remove(sessionId);
        if (removed == null) {
            throw new IllegalArgumentException("Watch session not found: " + sessionId);
        }
        removed.active = false;
        InstrumentationCoordinator.refresh();
        return Maps.of("sessionId", sessionId, "status", "stopped");
    }

    public Map<String, Object> poll(String sessionId, long sinceSequence) {
        WatchSession session = sessions.get(sessionId);
        if (session == null) {
            throw new IllegalArgumentException("Watch session not found: " + sessionId);
        }
        List<Map<String, Object>> events = new ArrayList<>();
        for (WatchEvent event : session.events) {
            if (event.sequence() > sinceSequence) {
                events.add(event.toMap());
            }
        }
        return Maps.of(
                "sessionId", sessionId,
                "events", events,
                "latestSequence", session.sequence.get(),
                "active", session.active
        );
    }

    void record(String className, String methodName, Object[] args, Object returnValue,
                Throwable thrown, long costMs) {
        if (sessions.isEmpty()) {
            return;
        }
        for (WatchSession session : sessions.values()) {
            if (!session.active) {
                continue;
            }
            if (!PatternMatcher.matches(className, session.classPattern())) {
                continue;
            }
            if (!PatternMatcher.matches(methodName, session.methodPattern())) {
                continue;
            }
            if (costMs < session.minCostMs()) {
                continue;
            }
            session.append(className, methodName, args, returnValue, thrown, costMs);
        }
    }

    private void ensureInstrumentation() {
        if (instrumentation == null) {
            throw new IllegalStateException("WatchService not bound to Instrumentation");
        }
    }

    private static String normalize(String pattern, String defaultValue) {
        if (Compat.isBlank(pattern)) {
            return defaultValue;
        }
        return pattern.trim();
    }

    static String stringify(Object value) {
        if (value == null) {
            return "null";
        }
        String text = String.valueOf(value);
        if (text.length() > 512) {
            return text.substring(0, 512) + "...";
        }
        return text;
    }

    private static final class WatchSession {
        private final String sessionId;
        private final String classPattern;
        private final String methodPattern;
        private final boolean includeParams;
        private final boolean includeReturn;
        private final boolean includeCost;
        private final long minCostMs;
        private final ConcurrentLinkedQueue<WatchEvent> events = new ConcurrentLinkedQueue<>();
        private final AtomicLong sequence = new AtomicLong(0);
        private volatile boolean active = true;

        private WatchSession(String sessionId, String classPattern, String methodPattern,
                             boolean includeParams, boolean includeReturn, boolean includeCost,
                             long minCostMs) {
            this.sessionId = sessionId;
            this.classPattern = classPattern;
            this.methodPattern = methodPattern;
            this.includeParams = includeParams;
            this.includeReturn = includeReturn;
            this.includeCost = includeCost;
            this.minCostMs = minCostMs;
        }

        String classPattern() {
            return classPattern;
        }

        String methodPattern() {
            return methodPattern;
        }

        long minCostMs() {
            return minCostMs;
        }

        void append(String className, String methodName, Object[] args, Object returnValue,
                    Throwable thrown, long costMs) {
            while (events.size() >= MAX_EVENTS_PER_SESSION) {
                events.poll();
            }
            long seq = sequence.incrementAndGet();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("className", className);
            data.put("methodName", methodName);
            if (includeCost) {
                data.put("costMs", costMs);
            }
            if (includeParams && args != null) {
                List<String> params = new ArrayList<>(args.length);
                for (Object arg : args) {
                    params.add(stringify(arg));
                }
                data.put("params", params);
            }
            if (includeReturn) {
                data.put("returnObj", thrown == null ? stringify(returnValue) : null);
            }
            if (thrown != null) {
                data.put("throwable", thrown.getClass().getName() + ": " + thrown.getMessage());
            }
            events.add(new WatchEvent(seq, System.currentTimeMillis(), data));
        }
    }

    private static final class WatchEvent {
        private final long sequence;
        private final long timestamp;
        private final Map<String, Object> data;

        private WatchEvent(long sequence, long timestamp, Map<String, Object> data) {
            this.sequence = sequence;
            this.timestamp = timestamp;
            this.data = data;
        }

        long sequence() {
            return sequence;
        }

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>(data);
            map.put("sequence", sequence);
            map.put("timestamp", timestamp);
            return map;
        }
    }
}
