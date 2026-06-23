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
 * method.trace：在目标类内记录调用树（对标 Arthas trace 简化版）。
 */
public class TraceService {

    private static final int MAX_TRACES = 500;
    private static final ThreadLocal<ActiveTrace> ACTIVE = new ThreadLocal<>();

    private static final TraceService INSTANCE = new TraceService();

    public static TraceService getInstance() {
        return INSTANCE;
    }

    private final ConcurrentHashMap<String, TraceSession> sessions = new ConcurrentHashMap<>();
    private Instrumentation instrumentation;

    public void bind(Instrumentation instrumentation) {
        InstrumentationCoordinator.bind(instrumentation);
        this.instrumentation = instrumentation;
    }

    public Set<String> activeClassPatterns() {
        return sessions.values().stream()
                .filter(s -> s.active)
                .map(TraceSession::classPattern)
                .collect(Collectors.toSet());
    }

    public Map<String, Object> start(String classPattern, String methodPattern, int maxDepth) {
        ensureInstrumentation();
        String sessionId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        TraceSession session = new TraceSession(
                sessionId,
                normalize(classPattern),
                normalize(methodPattern, "*"),
                Math.min(Math.max(maxDepth, 1), 32)
        );
        sessions.put(sessionId, session);
        InstrumentationCoordinator.refresh();
        return Maps.of(
                "sessionId", sessionId,
                "status", "started",
                "classPattern", session.classPattern(),
                "methodPattern", session.methodPattern(),
                "maxDepth", session.maxDepth()
        );
    }

    public Map<String, Object> stop(String sessionId) {
        TraceSession removed = sessions.remove(sessionId);
        if (removed == null) {
            throw new IllegalArgumentException("Trace session not found: " + sessionId);
        }
        removed.active = false;
        InstrumentationCoordinator.refresh();
        return Maps.of("sessionId", sessionId, "status", "stopped");
    }

    public Map<String, Object> poll(String sessionId, long sinceSequence) {
        TraceSession session = sessions.get(sessionId);
        if (session == null) {
            throw new IllegalArgumentException("Trace session not found: " + sessionId);
        }
        List<Map<String, Object>> traces = new ArrayList<>();
        for (TraceRecord record : session.records) {
            if (record.sequence() > sinceSequence) {
                traces.add(record.toMap());
            }
        }
        return Maps.of(
                "sessionId", sessionId,
                "traces", traces,
                "latestSequence", session.sequence.get(),
                "active", session.active
        );
    }

    void enter(String className, String methodName) {
        ActiveTrace active = ACTIVE.get();
        if (active == null) {
            TraceSession session = findSessionForRoot(className, methodName);
            if (session == null) {
                return;
            }
            active = new ActiveTrace(session);
            ACTIVE.set(active);
        }
        if (!PatternMatcher.matches(className, active.session.classPattern())) {
            return;
        }
        if (active.depth >= active.session.maxDepth()) {
            return;
        }
        active.frames.add(className + "." + methodName);
        active.depth++;
    }

    void exit(String className, String methodName, Throwable thrown, long costMs) {
        ActiveTrace active = ACTIVE.get();
        if (active == null) {
            return;
        }
        if (!PatternMatcher.matches(className, active.session.classPattern())) {
            return;
        }
        if (active.depth <= 0) {
            return;
        }
        active.depth--;
        if (active.depth == 0) {
            active.session.appendTrace(active.frames, costMs, thrown);
            ACTIVE.remove();
        }
    }

    private TraceSession findSessionForRoot(String className, String methodName) {
        for (TraceSession session : sessions.values()) {
            if (!session.active) {
                continue;
            }
            if (PatternMatcher.matches(className, session.classPattern())
                    && PatternMatcher.matches(methodName, session.methodPattern())) {
                return session;
            }
        }
        return null;
    }

    private void ensureInstrumentation() {
        if (instrumentation == null) {
            throw new IllegalStateException("TraceService not bound to Instrumentation");
        }
    }

    private static String normalize(String pattern) {
        if (Compat.isBlank(pattern)) {
            throw new IllegalArgumentException("classPattern is required");
        }
        return pattern.trim();
    }

    private static String normalize(String pattern, String defaultValue) {
        if (Compat.isBlank(pattern)) {
            return defaultValue;
        }
        return pattern.trim();
    }

    private static final class ActiveTrace {
        private final TraceSession session;
        private final List<String> frames = new ArrayList<>();
        private int depth;

        private ActiveTrace(TraceSession session) {
            this.session = session;
        }
    }

    private static final class TraceSession {
        private final String sessionId;
        private final String classPattern;
        private final String methodPattern;
        private final int maxDepth;
        private final ConcurrentLinkedQueue<TraceRecord> records = new ConcurrentLinkedQueue<>();
        private final AtomicLong sequence = new AtomicLong(0);
        private volatile boolean active = true;

        private TraceSession(String sessionId, String classPattern, String methodPattern, int maxDepth) {
            this.sessionId = sessionId;
            this.classPattern = classPattern;
            this.methodPattern = methodPattern;
            this.maxDepth = maxDepth;
        }

        String classPattern() {
            return classPattern;
        }

        String methodPattern() {
            return methodPattern;
        }

        int maxDepth() {
            return maxDepth;
        }

        void appendTrace(List<String> frames, long costMs, Throwable thrown) {
            while (records.size() >= MAX_TRACES) {
                records.poll();
            }
            long seq = sequence.incrementAndGet();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("frames", new ArrayList<>(frames));
            data.put("costMs", costMs);
            if (thrown != null) {
                data.put("throwable", thrown.getClass().getName() + ": " + thrown.getMessage());
            }
            records.add(new TraceRecord(seq, System.currentTimeMillis(), data));
        }
    }

    private static final class TraceRecord {
        private final long sequence;
        private final long timestamp;
        private final Map<String, Object> data;

        private TraceRecord(long sequence, long timestamp, Map<String, Object> data) {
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
