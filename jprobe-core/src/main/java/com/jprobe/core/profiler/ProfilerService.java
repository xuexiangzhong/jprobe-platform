package com.jprobe.core.profiler;

import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * CPU 采样剖析（优先 async-profiler，不可用时 ThreadMXBean 栈采样降级）。
 */
public class ProfilerService {

    private static final ProfilerService INSTANCE = new ProfilerService();

    public static ProfilerService getInstance() {
        return INSTANCE;
    }

    private static final Logger log = LoggerFactory.getLogger(ProfilerService.class);

    private final AsyncProfilerBridge asyncProfiler = new AsyncProfilerBridge();
    private final ThreadMXBean threadMxBean = ManagementFactory.getThreadMXBean();

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile String engine = "none";
    private volatile String event = "cpu";
    private volatile long startedAtMs;
    private volatile Thread fallbackSampler;
    private final Map<String, AtomicInteger> fallbackSamples = new ConcurrentHashMap<>();

    public Map<String, Object> start(String event, String interval) {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("Profiler already running");
        }
        this.event = Compat.isBlank(event) ? "cpu" : event;
        this.startedAtMs = System.currentTimeMillis();
        fallbackSamples.clear();

        if (asyncProfiler.isAvailable()) {
            try {
                asyncProfiler.execute("start,event=" + this.event + ",interval=" + normalizeInterval(interval));
                engine = "async-profiler";
                return statusMap();
            } catch (Exception e) {
                log.warn("async-profiler start failed, fallback to stack sampler: {}", e.getMessage());
            }
        }

        engine = "stack-sampler";
        startFallbackSampler(parseIntervalMs(interval));
        return statusMap();
    }

    public Map<String, Object> stop(String format) {
        if (!running.compareAndSet(true, false)) {
            throw new IllegalStateException("Profiler is not running");
        }
        String outputFormat = Compat.isBlank(format) ? "collapsed" : format;
        long durationMs = System.currentTimeMillis() - startedAtMs;

        try {
            if ("async-profiler".equals(engine)) {
                String cmd = "flamegraph".equalsIgnoreCase(outputFormat)
                        ? "stop,flamegraph"
                        : "stop,collapsed";
                try {
                    String data = asyncProfiler.execute(cmd);
                    return Maps.of(
                            "running", false,
                            "engine", engine,
                            "format", outputFormat,
                            "durationMs", durationMs,
                            "data", data == null ? "" : data
                    );
                } catch (Exception e) {
                    throw new IllegalStateException("async-profiler stop failed: " + e.getMessage(), e);
                }
            }

            stopFallbackSampler();
            String collapsed = buildCollapsedFromFallback();
            return Maps.of(
                    "running", false,
                    "engine", engine,
                    "format", "collapsed",
                    "durationMs", durationMs,
                    "data", collapsed
            );
        } finally {
            engine = "none";
        }
    }

    public Map<String, Object> status() {
        return statusMap();
    }

    private Map<String, Object> statusMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("running", running.get());
        map.put("engine", engine);
        map.put("event", event);
        map.put("durationMs", running.get() ? System.currentTimeMillis() - startedAtMs : 0);
        map.put("asyncProfilerAvailable", asyncProfiler.isAvailable());
        return map;
    }

    private void startFallbackSampler(int intervalMs) {
        fallbackSampler = new Thread(() -> {
            while (running.get()) {
                sampleThreadsOnce();
                try {
                    Thread.sleep(intervalMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "jprobe-profiler-fallback");
        fallbackSampler.setDaemon(true);
        fallbackSampler.start();
    }

    private void stopFallbackSampler() {
        Thread sampler = fallbackSampler;
        if (sampler != null) {
            sampler.interrupt();
        }
    }

    private void sampleThreadsOnce() {
        for (long id : threadMxBean.getAllThreadIds()) {
            ThreadInfo info = threadMxBean.getThreadInfo(id, 16);
            if (info == null || info.getStackTrace() == null || info.getStackTrace().length == 0) {
                continue;
            }
            String trace = collapseStack(info.getStackTrace());
            fallbackSamples.computeIfAbsent(trace, k -> new AtomicInteger()).incrementAndGet();
        }
    }

    private String collapseStack(StackTraceElement[] stackTrace) {
        List<String> frames = new ArrayList<>();
        for (int i = stackTrace.length - 1; i >= 0; i--) {
            StackTraceElement frame = stackTrace[i];
            frames.add(frame.getClassName() + "." + frame.getMethodName());
        }
        return String.join(";", frames);
    }

    private String buildCollapsedFromFallback() {
        List<Map.Entry<String, AtomicInteger>> sorted = new ArrayList<>(fallbackSamples.entrySet());
        sorted.sort(Comparator.comparingInt(e -> -e.getValue().get()));
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, AtomicInteger> entry : sorted) {
            sb.append(entry.getKey()).append(' ').append(entry.getValue()).append('\n');
        }
        return sb.toString();
    }

    private String normalizeInterval(String interval) {
        if (Compat.isBlank(interval)) {
            return "10ms";
        }
        return interval.matches("\\d+") ? interval + "ms" : interval;
    }

    private int parseIntervalMs(String interval) {
        if (Compat.isBlank(interval)) {
            return 10;
        }
        String trimmed = interval.trim().toLowerCase();
        if (trimmed.endsWith("ms")) {
            return Math.max(5, Integer.parseInt(trimmed.substring(0, trimmed.length() - 2)));
        }
        if (trimmed.matches("\\d+")) {
            return Math.max(5, Integer.parseInt(trimmed));
        }
        return 10;
    }
}
