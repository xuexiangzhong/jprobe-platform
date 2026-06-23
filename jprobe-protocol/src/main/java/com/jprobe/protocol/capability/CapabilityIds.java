package com.jprobe.protocol.capability;

/**
 * 全部 Capability ID 常量。
 * 完整说明见 docs/architecture/capabilities.md
 */
public final class CapabilityIds {

    // JVM
    public static final String DASHBOARD_SNAPSHOT = "dashboard.snapshot";
    public static final String DASHBOARD_STREAM = "dashboard.stream";
    public static final String JVM_INFO = "jvm.info";

    // Thread
    public static final String THREAD_LIST = "thread.list";
    public static final String THREAD_STACK = "thread.stack";
    public static final String THREAD_DEADLOCK = "thread.deadlock";
    public static final String THREAD_TOP = "thread.top";

    // Environment
    public static final String ENV_SYSPROP = "env.sysprop";
    public static final String ENV_SYSENV = "env.sysenv";
    public static final String ENV_VMOPTION = "env.vmoption";

    // Class
    public static final String CLASS_SEARCH = "class.search";
    public static final String CLASS_METHOD = "class.method";
    public static final String CLASSLOADER_TREE = "classloader.tree";
    public static final String CLASS_DUMP = "class.dump";

    // Decompile
    public static final String DECOMPILE_CLASS = "decompile.class";

    // Method trace
    public static final String METHOD_WATCH = "method.watch";
    public static final String METHOD_TRACE = "method.trace";
    public static final String METHOD_MONITOR = "method.monitor";
    public static final String STACK_CURRENT = "stack.current";

    // Time tunnel
    public static final String TIMETUNNEL_RECORD = "timetunnel.record";
    public static final String TIMETUNNEL_REPLAY = "timetunnel.replay";
    public static final String TIMETUNNEL_SEARCH = "timetunnel.search";

    // Memory
    public static final String MEMORY_INFO = "memory.info";
    public static final String MEMORY_HISTO = "memory.histo";
    public static final String DUMP_HEAP = "dump.heap";
    public static final String DUMP_HEAP_DOWNLOAD = "dump.heap.download";
    public static final String DUMP_HEAP_CHUNK = "dump.heap.chunk";

    // Profiler
    public static final String PROFILER_START = "profiler.start";
    public static final String PROFILER_STOP = "profiler.stop";
    public static final String PROFILER_STATUS = "profiler.status";

    // Hotswap
    public static final String HOTSWAP_COMPILE = "hotswap.compile";
    public static final String HOTSWAP_REDEFINE = "hotswap.redefine";
    public static final String HOTSWAP_RETRANSFORM = "hotswap.retransform";

    // Logger
    public static final String LOGGER_LIST = "logger.list";
    public static final String LOGGER_SET_LEVEL = "logger.setLevel";

    // Advanced
    public static final String STATIC_GET = "static.get";
    public static final String OGNL_EVAL = "ognl.eval";
    public static final String MBEAN_INFO = "mbean.info";
    public static final String VMTOOL_GET_INSTANCES = "vmtool.getInstances";

    private CapabilityIds() {
    }
}
