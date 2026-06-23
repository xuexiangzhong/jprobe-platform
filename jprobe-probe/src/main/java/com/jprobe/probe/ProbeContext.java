package com.jprobe.probe;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityExecutor;
import com.jprobe.core.capability.CapabilityRegistry;

import java.lang.instrument.Instrumentation;

/**
 * Probe 运行时上下文。
 */
public class ProbeContext {

    private static volatile ProbeContext instance;

    private final Instrumentation instrumentation;
    private final CapabilityRegistry registry;
    private final CapabilityExecutor executor;
    private final ObjectMapper objectMapper;
    private final String instanceId;
    private final String appName;

    private ProbeContext(Instrumentation instrumentation, String instanceId, String appName) {
        this.instrumentation = instrumentation;
        this.instanceId = instanceId;
        this.appName = appName;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.registry = new CapabilityRegistry();
        this.registry.registerAll(ProbePlugins.createAll(objectMapper));
        CapabilityContext context = new CapabilityContext(instrumentation, Thread.currentThread().getContextClassLoader());
        this.executor = new CapabilityExecutor(registry, context, objectMapper);
    }

    public static ProbeContext init(Instrumentation instrumentation, String instanceId, String appName) {
        if (instance == null) {
            synchronized (ProbeContext.class) {
                if (instance == null) {
                    instance = new ProbeContext(instrumentation, instanceId, appName);
                }
            }
        }
        return instance;
    }

    public static ProbeContext get() {
        if (instance == null) {
            throw new IllegalStateException("ProbeContext not initialized");
        }
        return instance;
    }

    public Instrumentation getInstrumentation() {
        return instrumentation;
    }

    public CapabilityRegistry getRegistry() {
        return registry;
    }

    public CapabilityExecutor getExecutor() {
        return executor;
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public String getAppName() {
        return appName;
    }
}
