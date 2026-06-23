package com.jprobe.core.instrumentation;

import net.bytebuddy.asm.Advice;

/**
 * ByteBuddy Advice，委托 {@link WatchService} 记录方法调用。
 */
public class WatchAdvice {

    @Advice.OnMethodEnter
    public static long onEnter() {
        return System.currentTimeMillis();
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    public static void onExit(@Advice.Origin("#t") String className,
                              @Advice.Origin("#m") String methodName,
                              @Advice.AllArguments Object[] args,
                              @Advice.Return Object returnValue,
                              @Advice.Thrown Throwable thrown,
                              @Advice.Enter long startMs) {
        WatchService.getInstance().record(
                className,
                methodName,
                args,
                returnValue,
                thrown,
                System.currentTimeMillis() - startMs
        );
    }
}
