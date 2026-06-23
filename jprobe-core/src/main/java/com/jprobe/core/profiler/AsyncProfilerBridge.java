package com.jprobe.core.profiler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * async-profiler 反射桥接，避免 native 库缺失时类加载失败。
 */
final class AsyncProfilerBridge {

    private static final Logger log = LoggerFactory.getLogger(AsyncProfilerBridge.class);

    private final Object profiler;
    private final java.lang.reflect.Method executeMethod;
    private final boolean available;

    AsyncProfilerBridge() {
        Object instance = null;
        java.lang.reflect.Method execute = null;
        boolean ok = false;
        try {
            Class<?> cls = Class.forName("one.profiler.AsyncProfiler");
            instance = cls.getMethod("getInstance").invoke(null);
            execute = cls.getMethod("execute", String.class);
            execute.invoke(instance, "version");
            ok = true;
        } catch (Throwable e) {
            log.debug("async-profiler unavailable: {}", e.getMessage());
        }
        this.profiler = instance;
        this.executeMethod = execute;
        this.available = ok;
    }

    boolean isAvailable() {
        return available;
    }

    String execute(String command) throws Exception {
        if (!available) {
            throw new IllegalStateException("async-profiler not available");
        }
        Object result = executeMethod.invoke(profiler, command);
        return result == null ? "" : result.toString();
    }
}
