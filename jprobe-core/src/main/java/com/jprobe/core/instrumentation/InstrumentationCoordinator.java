package com.jprobe.core.instrumentation;

import net.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.bytebuddy.matcher.ElementMatchers;

import java.lang.instrument.Instrumentation;
import java.util.HashSet;
import java.util.Set;

/**
 * 统一 Watch / Trace / Monitor 的 ByteBuddy 增强，避免互相覆盖 transformer。
 */
public final class InstrumentationCoordinator {

    private static volatile Instrumentation instrumentation;
    private static volatile ResettableClassFileTransformer transformer;

    private InstrumentationCoordinator() {
    }

    public static void bind(Instrumentation inst) {
        if (inst != null) {
            instrumentation = inst;
        }
    }

    public static void refresh() {
        if (instrumentation == null) {
            return;
        }
        EnhancementSupport.reset(instrumentation, transformer);
        transformer = null;

        Set<String> patterns = new HashSet<>();
        patterns.addAll(WatchService.getInstance().activeClassPatterns());
        patterns.addAll(TraceService.getInstance().activeClassPatterns());
        patterns.addAll(MonitorService.getInstance().activeClassPatterns());
        if (patterns.isEmpty()) {
            return;
        }

        transformer = EnhancementSupport.installAdvice(
                instrumentation,
                patterns,
                UnifiedMethodAdvice.class,
                ElementMatchers.any());
        for (String pattern : patterns) {
            EnhancementSupport.retransform(
                    instrumentation,
                    EnhancementSupport.findLoadedClasses(instrumentation, pattern));
        }
    }
}
