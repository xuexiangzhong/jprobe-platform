# 能力域与 Arthas 映射

本文定义 JProbe 全部 Capability 及其与 Arthas 命令的对应关系，作为自研插件开发的验收清单。

---

## 1. 能力总表

| Capability ID | Arthas 命令 | 模式 | 安全级别 | 实现模块 | 底层技术 |
|---------------|-------------|------|----------|----------|----------|
| `dashboard.snapshot` | dashboard | sync | L0 | jprobe-core/jvm | JMX |
| `dashboard.stream` | dashboard | stream | L0 | jprobe-core/jvm | JMX + 定时采样 |
| `jvm.info` | jvm | sync | L0 | jprobe-core/jvm | JMX |
| `thread.list` | thread | sync | L0 | jprobe-core/jvm | ThreadMXBean |
| `thread.stack` | thread -n | sync | L0 | jprobe-core/jvm | ThreadMXBean |
| `env.sysprop` | sysprop | sync | L0 | jprobe-core/jvm | System.getProperties |
| `env.sysenv` | sysenv | sync | L0 | jprobe-core/jvm | System.getenv |
| `env.vmoption` | vmoption | sync | L0 | jprobe-core/jvm | RuntimeMXBean |
| `class.search` | sc | sync | L0 | jprobe-core/classkit | Instrumentation |
| `class.method` | sm | sync | L0 | jprobe-core/classkit | Reflection + ASM |
| `classloader.tree` | classloader | sync | L0 | jprobe-core/classkit | Instrumentation |
| `class.dump` | dump | sync | L1 | jprobe-core/classkit | Instrumentation |
| `decompile.class` | jad | sync | L0 | jprobe-core/decompile | CFR |
| `method.watch` | watch | stream | L1 | jprobe-core/instrumentation | ByteBuddy |
| `method.trace` | trace | stream | L1 | jprobe-core/instrumentation | ByteBuddy |
| `method.monitor` | monitor | stream | L1 | jprobe-core/instrumentation | ByteBuddy |
| `stack.current` | stack | sync/stream | L1 | jprobe-core/instrumentation | ByteBuddy |
| `timetunnel.record` | tt | stream | L1 | jprobe-core/trace | 自研环形缓冲 |
| `timetunnel.replay` | tt -p | sync | L1 | jprobe-core/trace | 自研 |
| `timetunnel.search` | tt -s | sync | L1 | jprobe-core/trace | 自研 |
| `memory.info` | memory | sync | L0 | jprobe-core/jvm | MemoryMXBean |
| `memory.histo` | — | sync | L1 | jprobe-core/jvm | 自研 histo（参考 jmap） |
| `dump.heap` | heapdump | sync | L2 | jprobe-core/dump | HotSpotDiagnosticMXBean |
| `profiler.start` | profiler start | sync | L1 | jprobe-core/profiler | async-profiler |
| `profiler.stop` | profiler stop | sync | L1 | jprobe-core/profiler | async-profiler |
| `profiler.status` | profiler status | sync | L0 | jprobe-core/profiler | async-profiler |
| `hotswap.compile` | mc | sync | L2 | jprobe-core/hotswap | 内存编译器 |
| `hotswap.redefine` | redefine | sync | L2 | jprobe-core/hotswap | Instrumentation |
| `hotswap.retransform` | retransform | sync | L2 | jprobe-core/hotswap | Instrumentation |
| `static.get` | getstatic | sync | L1 | jprobe-core/jvm | Reflection |
| `ognl.eval` | ognl | sync | L2 | jprobe-core/util | 沙箱表达式引擎 |
| `logger.list` | logger | sync | L0 | jprobe-core/logger | Logback/Log4j2 API |
| `logger.setLevel` | logger | sync | L1 | jprobe-core/logger | Logback/Log4j2 API |
| `mbean.info` | mbean | sync | L0 | jprobe-core/jvm | JMX |
| `vmtool.getInstances` | vmtool | sync | L2 | jprobe-core/jvm | Instrumentation + Heap |

---

## 2. 能力域分组

### A. JVM 观测（L0，Phase 1）

```
dashboard.*  jvm.*  thread.*  env.*  memory.info  mbean.info  logger.list
```

**页面**：JVM 仪表盘、线程分析、环境变量

### B. 类与字节码（L0~L1，Phase 2）

```
class.*  classloader.*  decompile.*  class.dump
```

**页面**：类浏览器、反编译查看器

### C. 运行时追踪（L1，Phase 3）

```
method.watch  method.trace  method.monitor  stack.current
timetunnel.*
```

**页面**：方法追踪配置、实时日志流、调用树、时光隧道

### D. 性能剖析（L1，Phase 4）

```
profiler.*  dashboard.stream（JFR 增强）
```

**页面**：火焰图（speedscope）、CPU 热点

### E. 内存诊断（L1~L2，Phase 4）

```
memory.histo  dump.heap
```

**页面**：内存分布、在线 heap 分析

### F. 热修复（L2，Phase 4）

```
hotswap.*  ognl.eval  static.get  vmtool.*
```

**页面**：热部署向导（需审批）、表达式执行（默认关闭）

---

## 3. 自研 vs 复用边界

| 组件 | 策略 |
|------|------|
| Capability 插件框架 | **自研** |
| WebSocket 协议 & 路由 | **自研** |
| 控制面 / 控制台 | **自研** |
| 时光隧道（tt） | **自研**（参考 Arthas 语义，独立实现） |
| 在线 Debug 断点快照 | **自研**（Bistoury 增强能力，可选 Phase 5） |
| ByteBuddy 增强逻辑 | **自研封装**，Advice 模板可参考社区实践 |
| 反编译 | **复用 CFR**，自研 Service 封装 |
| CPU 火焰图 | **复用 async-profiler**，自研启停与结果解析 |
| JVM 基础指标 | **复用 JMX/JFR API**，自研聚合与推送 |

---

## 4. 插件实现清单（jprobe-probe）

每个 Capability 对应一个 `CapabilityPlugin` 实现类：

```
com.jprobe.probe.plugin
├── jvm/
│   ├── DashboardSnapshotPlugin.java
│   ├── DashboardStreamPlugin.java
│   ├── JvmInfoPlugin.java
│   └── MemoryInfoPlugin.java
├── thread/
│   ├── ThreadListPlugin.java
│   └── ThreadStackPlugin.java
├── env/
│   ├── SyspropPlugin.java
│   ├── SysenvPlugin.java
│   └── VmoptionPlugin.java
├── classkit/
│   ├── ClassSearchPlugin.java
│   ├── ClassMethodPlugin.java
│   ├── ClassLoaderTreePlugin.java
│   └── ClassDumpPlugin.java
├── decompile/
│   └── DecompileClassPlugin.java
├── trace/
│   ├── MethodWatchPlugin.java
│   ├── MethodTracePlugin.java
│   ├── MethodMonitorPlugin.java
│   ├── StackCurrentPlugin.java
│   ├── TimetunnelRecordPlugin.java
│   ├── TimetunnelReplayPlugin.java
│   └── TimetunnelSearchPlugin.java
├── memory/
│   ├── MemoryHistoPlugin.java
│   └── HeapDumpPlugin.java
├── profiler/
│   ├── ProfilerStartPlugin.java
│   ├── ProfilerStopPlugin.java
│   └── ProfilerStatusPlugin.java
├── hotswap/
│   ├── HotswapCompilePlugin.java
│   ├── HotswapRedefinePlugin.java
│   └── HotswapRetransformPlugin.java
├── logger/
│   ├── LoggerListPlugin.java
│   └── LoggerSetLevelPlugin.java
└── advanced/
    ├── StaticGetPlugin.java
    ├── OgnlEvalPlugin.java
    ├── MbeanInfoPlugin.java
    └── VmtoolGetInstancesPlugin.java
```

---

## 5. 验收标准

每个 Capability 需满足：

1. 可通过 Web 控制台页面触发（非 Web Terminal）
2. 请求/响应符合 [protocol.md](protocol.md) 信封格式
3. 操作记录写入审计日志
4. 流式能力支持 `complete` 事件和会话取消
5. L1/L2 能力受 RBAC 控制
