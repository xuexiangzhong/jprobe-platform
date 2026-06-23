package com.jprobe.probe;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.probe.plugin.classkit.ClassDumpPlugin;
import com.jprobe.probe.plugin.classkit.ClassLoaderTreePlugin;
import com.jprobe.probe.plugin.classkit.ClassMethodPlugin;
import com.jprobe.probe.plugin.classkit.ClassSearchPlugin;
import com.jprobe.probe.plugin.decompile.DecompileClassPlugin;
import com.jprobe.probe.plugin.dump.HeapDumpChunkPlugin;
import com.jprobe.probe.plugin.dump.HeapDumpDownloadPlugin;
import com.jprobe.probe.plugin.dump.HeapDumpPlugin;
import com.jprobe.probe.plugin.env.EnvSysenvPlugin;
import com.jprobe.probe.plugin.env.EnvSyspropPlugin;
import com.jprobe.probe.plugin.env.EnvVmoptionPlugin;
import com.jprobe.probe.plugin.jvm.DashboardSnapshotPlugin;
import com.jprobe.probe.plugin.jvm.DashboardStreamPlugin;
import com.jprobe.probe.plugin.jvm.JvmInfoPlugin;
import com.jprobe.probe.plugin.jvm.MemoryHistoPlugin;
import com.jprobe.probe.plugin.jvm.MemoryInfoPlugin;
import com.jprobe.probe.plugin.logger.LoggerListPlugin;
import com.jprobe.probe.plugin.logger.LoggerSetLevelPlugin;
import com.jprobe.probe.plugin.profiler.ProfilerStartPlugin;
import com.jprobe.probe.plugin.profiler.ProfilerStatusPlugin;
import com.jprobe.probe.plugin.profiler.ProfilerStopPlugin;
import com.jprobe.probe.plugin.thread.StackCurrentPlugin;
import com.jprobe.probe.plugin.thread.ThreadDeadlockPlugin;
import com.jprobe.probe.plugin.thread.ThreadListPlugin;
import com.jprobe.probe.plugin.thread.ThreadStackPlugin;
import com.jprobe.probe.plugin.thread.ThreadTopPlugin;
import com.jprobe.probe.plugin.trace.MethodMonitorPlugin;
import com.jprobe.probe.plugin.trace.MethodTracePlugin;
import com.jprobe.probe.plugin.trace.MethodWatchPlugin;

import java.util.Arrays;
import java.util.List;

/**
 * 注册排查核心 Capability 插件。
 */
public final class ProbePlugins {

    private ProbePlugins() {
    }

    public static List<CapabilityPlugin> createAll(ObjectMapper objectMapper) {
        return Arrays.asList(
                new ThreadListPlugin(objectMapper),
                new ThreadDeadlockPlugin(objectMapper),
                new ThreadStackPlugin(objectMapper),
                new ThreadTopPlugin(objectMapper),
                new StackCurrentPlugin(objectMapper),
                new DashboardSnapshotPlugin(objectMapper),
                new DashboardStreamPlugin(objectMapper),
                new JvmInfoPlugin(objectMapper),
                new MemoryInfoPlugin(objectMapper),
                new MemoryHistoPlugin(objectMapper),
                new HeapDumpPlugin(objectMapper),
                new HeapDumpDownloadPlugin(objectMapper),
                new HeapDumpChunkPlugin(objectMapper),
                new ProfilerStartPlugin(objectMapper),
                new ProfilerStopPlugin(objectMapper),
                new ProfilerStatusPlugin(objectMapper),
                new MethodWatchPlugin(objectMapper),
                new MethodTracePlugin(objectMapper),
                new MethodMonitorPlugin(objectMapper),
                new ClassSearchPlugin(objectMapper),
                new ClassMethodPlugin(objectMapper),
                new ClassLoaderTreePlugin(objectMapper),
                new ClassDumpPlugin(objectMapper),
                new DecompileClassPlugin(objectMapper),
                new EnvSyspropPlugin(objectMapper),
                new EnvSysenvPlugin(objectMapper),
                new EnvVmoptionPlugin(objectMapper),
                new LoggerListPlugin(objectMapper),
                new LoggerSetLevelPlugin(objectMapper)
        );
    }
}
