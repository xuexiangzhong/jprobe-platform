package com.jprobe.probe;

import java.lang.instrument.Instrumentation;

/**
 * 进程内探针 javaagent 入口（Java 8 字节码，支持 Attach 到 JDK 8–21）。
 */
public final class ProbeAgent {

    private ProbeAgent() {
    }

    public static void premain(String args, Instrumentation instrumentation) {
        bootstrap(args, instrumentation);
    }

    public static void agentmain(String args, Instrumentation instrumentation) {
        bootstrap(args, instrumentation);
    }

    private static void bootstrap(String args, Instrumentation instrumentation) {
        ProbeOptions options = ProbeOptions.fromSystemProperties()
                .merge(ProbeOptions.parseAgentArgs(args));
        ProbeBootstrap.start(instrumentation, options, args);
    }
}
