package com.jprobe.core.capability;

import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;

import java.lang.instrument.Instrumentation;
import java.util.stream.Stream;

/**
 * Capability 执行上下文，由 Probe 在调用插件时注入。
 */
public class CapabilityContext {

    private final Instrumentation instrumentation;
    private final ClassLoader appClassLoader;

    public CapabilityContext(Instrumentation instrumentation, ClassLoader appClassLoader) {
        this.instrumentation = instrumentation;
        this.appClassLoader = appClassLoader;
    }

    public Instrumentation getInstrumentation() {
        return instrumentation;
    }

    public ClassLoader getAppClassLoader() {
        return appClassLoader;
    }
}
