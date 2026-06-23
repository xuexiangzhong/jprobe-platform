package com.jprobe.core.instrumentation;

import net.bytebuddy.asm.Advice;

/**
 * 统一方法 Advice：同时驱动 Watch / Trace / Monitor。
 */
public class UnifiedMethodAdvice {

    @Advice.OnMethodEnter
    public static long onEnter(@Advice.Origin("#t") String className,
                               @Advice.Origin("#m") String methodName) {
        TraceService.getInstance().enter(className, methodName);
        return System.currentTimeMillis();
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    public static void onExit(@Advice.Origin("#t") String className,
                              @Advice.Origin("#m") String methodName,
                              @Advice.AllArguments Object[] args,
                              @Advice.Return Object returnValue,
                              @Advice.Thrown Throwable thrown,
                              @Advice.Enter long startMs) {
        long costMs = System.currentTimeMillis() - startMs;
        WatchService.getInstance().record(className, methodName, args, returnValue, thrown, costMs);
        MonitorService.getInstance().record(className, methodName, thrown, costMs);
        TraceService.getInstance().exit(className, methodName, thrown, costMs);
    }
}
