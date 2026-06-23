package com.jprobe.protocol.capability;

import com.jprobe.protocol.command.InteractionCommand;

/**
 * Capability ID 常量（兼容层，值来自 {@link InteractionCommand}）。
 */
public final class CapabilityIds {

    public static final String DASHBOARD_SNAPSHOT = InteractionCommand.DASHBOARD_SNAPSHOT.getCode();
    public static final String DASHBOARD_STREAM = InteractionCommand.DASHBOARD_STREAM.getCode();
    public static final String JVM_INFO = InteractionCommand.JVM_INFO.getCode();

    public static final String THREAD_LIST = InteractionCommand.THREAD_LIST.getCode();
    public static final String THREAD_STACK = InteractionCommand.THREAD_STACK.getCode();
    public static final String THREAD_DEADLOCK = InteractionCommand.THREAD_DEADLOCK.getCode();
    public static final String THREAD_TOP = InteractionCommand.THREAD_TOP.getCode();

    public static final String ENV_SYSPROP = InteractionCommand.ENV_SYSPROP.getCode();
    public static final String ENV_SYSENV = InteractionCommand.ENV_SYSENV.getCode();
    public static final String ENV_VMOPTION = InteractionCommand.ENV_VMOPTION.getCode();

    public static final String CLASS_SEARCH = InteractionCommand.CLASS_SEARCH.getCode();
    public static final String CLASS_METHOD = InteractionCommand.CLASS_METHOD.getCode();
    public static final String CLASSLOADER_TREE = InteractionCommand.CLASSLOADER_TREE.getCode();
    public static final String CLASS_DUMP = InteractionCommand.CLASS_DUMP.getCode();

    public static final String DECOMPILE_CLASS = InteractionCommand.DECOMPILE_CLASS.getCode();

    public static final String METHOD_WATCH = InteractionCommand.METHOD_WATCH.getCode();
    public static final String METHOD_TRACE = InteractionCommand.METHOD_TRACE.getCode();
    public static final String METHOD_MONITOR = InteractionCommand.METHOD_MONITOR.getCode();
    public static final String STACK_CURRENT = InteractionCommand.STACK_CURRENT.getCode();

    public static final String TIMETUNNEL_RECORD = InteractionCommand.TIMETUNNEL_RECORD.getCode();
    public static final String TIMETUNNEL_REPLAY = InteractionCommand.TIMETUNNEL_REPLAY.getCode();
    public static final String TIMETUNNEL_SEARCH = InteractionCommand.TIMETUNNEL_SEARCH.getCode();

    public static final String MEMORY_INFO = InteractionCommand.MEMORY_INFO.getCode();
    public static final String MEMORY_HISTO = InteractionCommand.MEMORY_HISTO.getCode();
    public static final String DUMP_HEAP = InteractionCommand.DUMP_HEAP.getCode();
    public static final String DUMP_HEAP_DOWNLOAD = InteractionCommand.DUMP_HEAP_DOWNLOAD.getCode();
    public static final String DUMP_HEAP_CHUNK = InteractionCommand.DUMP_HEAP_CHUNK.getCode();

    public static final String PROFILER_START = InteractionCommand.PROFILER_START.getCode();
    public static final String PROFILER_STOP = InteractionCommand.PROFILER_STOP.getCode();
    public static final String PROFILER_STATUS = InteractionCommand.PROFILER_STATUS.getCode();

    public static final String HOTSWAP_COMPILE = InteractionCommand.HOTSWAP_COMPILE.getCode();
    public static final String HOTSWAP_REDEFINE = InteractionCommand.HOTSWAP_REDEFINE.getCode();
    public static final String HOTSWAP_RETRANSFORM = InteractionCommand.HOTSWAP_RETRANSFORM.getCode();

    public static final String LOGGER_LIST = InteractionCommand.LOGGER_LIST.getCode();
    public static final String LOGGER_SET_LEVEL = InteractionCommand.LOGGER_SET_LEVEL.getCode();

    public static final String STATIC_GET = InteractionCommand.STATIC_GET.getCode();
    public static final String OGNL_EVAL = InteractionCommand.OGNL_EVAL.getCode();
    public static final String MBEAN_INFO = InteractionCommand.MBEAN_INFO.getCode();
    public static final String VMTOOL_GET_INSTANCES = InteractionCommand.VMTOOL_GET_INSTANCES.getCode();

    private CapabilityIds() {
    }
}
