package com.jprobe.protocol.command;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 全平台 Server / Agent / Console 交互指令枚举。
 * <p>
 * 设计原则：
 * <ul>
 *   <li>Agent 持有全部诊断能力，可单机独立执行（{@link InteractionChannel#DIAGNOSTIC}）</li>
 *   <li>Server 负责调度、汇聚结果与 Console 展示（{@link InteractionChannel#REST} / {@link InteractionChannel#CONSOLE_WS}）</li>
 *   <li>Agent 上行仅负责注册与心跳（{@link #AGENT_REGISTER} / {@link #AGENT_HEARTBEAT}）</li>
 * </ul>
 *
 * @see InteractionCommands
 */
public enum InteractionCommand {

    // ── Agent 上行（Agent → Server，payload.action） ──────────────────────
    AGENT_REGISTER(InteractionChannel.AGENT_WS, WireField.ACTION, "register",
            "Agent 注册：上报主机信息与 JVM 实例列表"),
    AGENT_HEARTBEAT(InteractionChannel.AGENT_WS, WireField.ACTION, "heartbeat",
            "Agent 心跳：同步实例状态"),

    // ── 传输层（Envelope.type / 通用 action） ────────────────────────────
    TRANSPORT_PING(InteractionChannel.TRANSPORT, WireField.ENVELOPE_TYPE, "ping",
            "WebSocket 保活探测"),
    TRANSPORT_PONG(InteractionChannel.TRANSPORT, WireField.ENVELOPE_TYPE, "pong",
            "WebSocket 保活响应"),

    // ── Console WebSocket 上行（Console → Server，payload.action） ───────
    CONSOLE_SUBSCRIBE(InteractionChannel.CONSOLE_WS, WireField.ACTION, "subscribe",
            "订阅 method.watch 事件流"),
    CONSOLE_UNSUBSCRIBE(InteractionChannel.CONSOLE_WS, WireField.ACTION, "unsubscribe",
            "取消 watch 订阅"),
    CONSOLE_WS_PING(InteractionChannel.CONSOLE_WS, WireField.ACTION, "ping",
            "Console WebSocket 保活"),

    // ── Console WebSocket 下行（Server → Console，payload.type） ─────────
    CONSOLE_CONNECTED(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "connected",
            "Console WS 连接建立"),
    CONSOLE_SUBSCRIBED(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "subscribed",
            "watch 订阅成功"),
    CONSOLE_UNSUBSCRIBED(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "unsubscribed",
            "watch 取消订阅"),
    CONSOLE_WATCH_EVENT(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "watch.event",
            "watch 实时事件"),
    CONSOLE_WATCH_COMPLETE(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "watch.complete",
            "watch 会话结束"),
    CONSOLE_WS_PONG(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "pong",
            "Console WS 保活响应"),
    CONSOLE_ERROR(InteractionChannel.CONSOLE_WS, WireField.MESSAGE_TYPE, "error",
            "Console WS 错误"),

    // ── 诊断能力（Server → Agent，payload.capabilityId；Agent 可单机执行） ─
    JVM_INFO(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "jvm.info", "JVM 基本信息"),
    DASHBOARD_SNAPSHOT(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "dashboard.snapshot", "Dashboard 快照"),
    DASHBOARD_STREAM(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "dashboard.stream", "Dashboard 流式采样"),

    THREAD_LIST(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "thread.list", "线程列表"),
    THREAD_STACK(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "thread.stack", "线程堆栈"),
    THREAD_DEADLOCK(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "thread.deadlock", "死锁检测"),
    THREAD_TOP(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "thread.top", "CPU 占用最高线程"),
    STACK_CURRENT(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "stack.current", "当前调用栈"),

    ENV_SYSPROP(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "env.sysprop", "系统属性"),
    ENV_SYSENV(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "env.sysenv", "环境变量"),
    ENV_VMOPTION(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "env.vmoption", "JVM 启动参数"),

    CLASS_SEARCH(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "class.search", "类搜索"),
    CLASS_METHOD(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "class.method", "类方法查询"),
    CLASSLOADER_TREE(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "classloader.tree", "ClassLoader 树"),
    CLASS_DUMP(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "class.dump", "导出类字节码"),
    DECOMPILE_CLASS(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "decompile.class", "反编译类"),

    METHOD_WATCH(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "method.watch", "方法 Watch"),
    METHOD_TRACE(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "method.trace", "方法 Trace"),
    METHOD_MONITOR(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "method.monitor", "方法 Monitor"),

    MEMORY_INFO(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "memory.info", "内存概览"),
    MEMORY_HISTO(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "memory.histo", "对象 Histogram"),
    DUMP_HEAP(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "dump.heap", "Heap Dump"),
    DUMP_HEAP_DOWNLOAD(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "dump.heap.download", "Heap Dump 下载元数据"),
    DUMP_HEAP_CHUNK(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "dump.heap.chunk", "Heap Dump 分块"),

    PROFILER_START(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "profiler.start", "启动 Profiler"),
    PROFILER_STOP(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "profiler.stop", "停止 Profiler"),
    PROFILER_STATUS(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "profiler.status", "Profiler 状态"),

    HOTSWAP_COMPILE(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "hotswap.compile", "热编译"),
    HOTSWAP_REDEFINE(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "hotswap.redefine", "热替换类"),
    HOTSWAP_RETRANSFORM(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "hotswap.retransform", "热 Retransform"),

    LOGGER_LIST(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "logger.list", "Logger 列表"),
    LOGGER_SET_LEVEL(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "logger.setLevel", "设置 Logger 级别"),

    STATIC_GET(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "static.get", "静态字段读取"),
    OGNL_EVAL(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "ognl.eval", "OGNL 表达式"),
    MBEAN_INFO(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "mbean.info", "MBean 信息"),
    VMTOOL_GET_INSTANCES(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "vmtool.getInstances", "VM Tool 实例查询"),

    TIMETUNNEL_RECORD(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "timetunnel.record", "TimeTunnel 录制"),
    TIMETUNNEL_REPLAY(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "timetunnel.replay", "TimeTunnel 回放"),
    TIMETUNNEL_SEARCH(InteractionChannel.DIAGNOSTIC, WireField.CAPABILITY_ID, "timetunnel.search", "TimeTunnel 搜索"),

    // ── Agent 本地 CLI（单机排查，不经 Server） ───────────────────────────
    LOCAL_LIST(InteractionChannel.DIAGNOSTIC, WireField.CLI, "local.list",
            "Agent 本地：列出本机 JVM 实例"),
    LOCAL_INVOKE(InteractionChannel.DIAGNOSTIC, WireField.CLI, "local.invoke",
            "Agent 本地：对实例执行诊断能力"),
    LOCAL_ATTACH(InteractionChannel.DIAGNOSTIC, WireField.CLI, "local.attach",
            "Agent 本地：Attach Probe 到目标 JVM"),

    // ── Server REST（Console → Server，Server 再调度 Agent） ───────────────
    REST_LIST_AGENTS(InteractionChannel.REST, WireField.HTTP, "GET /api/v1/agents", "列出 Agent"),
    REST_LIST_AGENT_INSTANCES(InteractionChannel.REST, WireField.HTTP, "GET /api/v1/agents/{agentId}/instances",
            "列出 Agent 下实例"),
    REST_LIST_INSTANCES(InteractionChannel.REST, WireField.HTTP, "GET /api/v1/instances", "列出全部实例"),
    REST_INVOKE_CAPABILITY(InteractionChannel.REST, WireField.HTTP,
            "POST /api/v1/instances/{instanceId}/capabilities/{capabilityId}/invoke",
            "调用诊断能力（转发 Agent 执行）"),
    REST_HEAP_DUMP_DOWNLOAD(InteractionChannel.REST, WireField.HTTP,
            "GET /api/v1/instances/{instanceId}/dumps/{dumpId}", "下载 Heap Dump"),
    REST_AUDIT_LOGS(InteractionChannel.REST, WireField.HTTP, "GET /api/v1/audit/logs", "审计日志");

    /**
     * JSON 载荷中使用的字段名。
     */
    public enum WireField {
        ACTION,
        CAPABILITY_ID,
        ENVELOPE_TYPE,
        MESSAGE_TYPE,
        HTTP,
        CLI
    }

    private final InteractionChannel channel;
    private final WireField wireField;
    private final String code;
    private final String description;

    InteractionCommand(InteractionChannel channel, WireField wireField, String code, String description) {
        this.channel = channel;
        this.wireField = wireField;
        this.code = code;
        this.description = description;
    }

    public InteractionChannel getChannel() {
        return channel;
    }

    public WireField getWireField() {
        return wireField;
    }

    @JsonValue
    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public boolean isDiagnostic() {
        return channel == InteractionChannel.DIAGNOSTIC && wireField == WireField.CAPABILITY_ID;
    }

    public boolean isAgentUplink() {
        return this == AGENT_REGISTER || this == AGENT_HEARTBEAT;
    }

    private static final Map<String, InteractionCommand> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toMap(c -> c.code.toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> a));

    public static Optional<InteractionCommand> ofCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_CODE.get(code.toLowerCase(Locale.ROOT)));
    }

    public static InteractionCommand requireCode(String code) {
        return ofCode(code).orElseThrow(() ->
                new IllegalArgumentException("Unknown interaction command: " + code));
    }

    public static Optional<InteractionCommand> agentAction(String action) {
        return ofCode(action).filter(InteractionCommand::isAgentUplink);
    }

    public static Optional<InteractionCommand> diagnostic(String capabilityId) {
        return ofCode(capabilityId).filter(InteractionCommand::isDiagnostic);
    }
}
