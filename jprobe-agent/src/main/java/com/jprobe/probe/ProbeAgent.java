package com.jprobe.probe;

import com.jprobe.agent.AgentStartupOptions;

import java.lang.instrument.Instrumentation;

/**
 * 进程内探针 javaagent 入口。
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
        AgentStartupOptions options = AgentStartupOptions.fromSystemProperties()
                .merge(AgentStartupOptions.parseAgentArgs(args));
        ProbeBootstrap.start(instrumentation, options, args);
    }
}
