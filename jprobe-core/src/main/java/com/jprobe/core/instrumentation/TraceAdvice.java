package com.jprobe.core.instrumentation;

import net.bytebuddy.asm.Advice;

/**
 * ByteBuddy Advice：方法调用树追踪。
 */
public class TraceAdvice {

    @Advice.OnMethodEnter
    public static long onEnter(@Advice.Origin("#t") String className,
                               @Advice.Origin("#m") String methodName) {
        TraceService.getInstance().enter(className, methodName);
        return System.currentTimeMillis();
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    public static void onExit(@Advice.Origin("#t") String className,
                              @Advice.Origin("#m") String methodName,
                              @Advice.Thrown Throwable thrown,
                              @Advice.Enter long startMs) {
        TraceService.getInstance().exit(className, methodName, thrown, System.currentTimeMillis() - startMs);
    }
}
