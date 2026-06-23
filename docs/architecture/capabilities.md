# 能力域与 Arthas 映射

本文定义 JProbe Capability 及与 Arthas 的对应关系。

> **实现优先级**以 [troubleshooting-focus.md](troubleshooting-focus.md) 为准：死锁 → 内存 → CPU。  
> 状态说明：✅ 已实现 | 🔄 部分 | ❌ 未实现

---

## 0. 核心排查能力（优先实现）

| Capability ID | Arthas | 场景 | 状态 |
|---------------|--------|------|------|
| `thread.deadlock` | `thread -b` | 死锁 | ✅ |
| `thread.stack` | `thread <id>` | 死锁 / 阻塞 | ✅ |
| `thread.top` | `thread -n` | CPU | ✅ |
| `thread.list` | `thread` | 死锁 | ✅ |
| `stack.current` | `stack` | 辅助 | ✅ |
| `dashboard.snapshot` | `dashboard` | 内存 / CPU | ✅ |
| `dashboard.stream` | `dashboard` | 内存 / CPU | ✅（Console 仍轮询 snapshot） |
| `memory.info` | `memory` | 内存 | ✅ |
| `memory.histo` | jmap -histo | 内存 | ✅ |
| `dump.heap` | `heapdump` | 内存 | ✅ L1 + 流式下载 API |
| `class.dump` | `dump` | 辅助 | ✅ |
| `method.monitor` | `monitor` | 辅助 | ✅ |
| `jvm.info` | `jvm` | 通用 | ✅ |
| `profiler.start/stop` | `profiler` | CPU | ✅ |

---

## 1. 能力总表

| Capability ID | Arthas 命令 | 模式 | 安全级别 | 状态 | 底层技术 |
|---------------|-------------|------|----------|------|----------|
| `dashboard.snapshot` | dashboard | sync | L0 | ❌ | JMX |
| `dashboard.stream` | dashboard | stream | L0 | ❌ | JMX 定时采样 |
| `jvm.info` | jvm | sync | L0 | ✅ | JMX |
| `thread.list` | thread | sync | L0 | ✅ | ThreadMXBean |
| `thread.stack` | thread `<id>` | sync | L0 | ❌ | ThreadMXBean |
| `thread.deadlock` | thread -b | sync | L0 | ❌ | ThreadMXBean |
| `thread.top` | thread -n | sync | L0 | ❌ | ThreadMXBean CPU time |
| `env.sysprop` | sysprop | sync | L0 | ✅ | System.getProperties |
| `env.sysenv` | sysenv | sync | L0 | ✅ | System.getenv |
| `env.vmoption` | vmoption | sync | L0 | ✅ | RuntimeMXBean |
| `class.search` | sc | sync | L0 | ✅ | Instrumentation |
| `class.method` | sm | sync | L0 | ✅ | Reflection |
| `classloader.tree` | classloader | sync | L0 | ✅ | Instrumentation |
| `class.dump` | dump | sync | L1 | ❌ | Instrumentation |
| `decompile.class` | jad | sync | L0 | ✅ | CFR |
| `method.watch` | watch | stream | L1 | ❌ | ByteBuddy |
| `method.trace` | trace | stream | L1 | ❌ | ByteBuddy |
| `method.monitor` | monitor | stream | L1 | ❌ | ByteBuddy |
| `stack.current` | stack | sync/stream | L1 | ❌ | ByteBuddy |
| `timetunnel.record` | tt | stream | L1 | ❌ | 自研 |
| `timetunnel.replay` | tt -p | sync | L1 | ❌ | 自研 |
| `timetunnel.search` | tt -s | sync | L1 | ❌ | 自研 |
| `memory.info` | memory | sync | L0 | ✅ | MemoryMXBean |
| `memory.histo` | — | sync | L1 | ❌ | Instrumentation / 堆遍历 |
| `dump.heap` | heapdump | sync | L2 | ❌ | HotSpotDiagnosticMXBean |
| `profiler.start` | profiler start | sync | L1 | ❌ | async-profiler |
| `profiler.stop` | profiler stop | sync | L1 | ❌ | async-profiler |
| `profiler.status` | profiler status | sync | L0 | ❌ | async-profiler |
| `hotswap.compile` | mc | sync | L2 | ❌ | 内存编译器 |
| `hotswap.redefine` | redefine | sync | L2 | ❌ | Instrumentation |
| `hotswap.retransform` | retransform | sync | L2 | ❌ | Instrumentation |
| `static.get` | getstatic | sync | L1 | ❌ | Reflection |
| `ognl.eval` | ognl | sync | L2 | ❌ | 沙箱表达式 |
| `logger.list` | logger | sync | L0 | ✅ | Logback/Log4j2 |
| `logger.setLevel` | logger | sync | L1 | ❌ | Logback/Log4j2 |
| `mbean.info` | mbean | sync | L0 | ❌ | JMX |
| `vmtool.getInstances` | vmtool | sync | L2 | ❌ | Instrumentation |

---

## 2. 能力域分组（按排查场景）

### A. 死锁 / 线程（Phase 2 重点）

```
thread.deadlock  thread.stack  thread.top  thread.list
```

**页面**：线程 Tab + 死锁告警 + 热点线程

### B. 内存异常（Phase 2 重点）

```
dashboard.*  memory.info  memory.histo  dump.heap
```

**页面**：Dashboard 趋势 + 内存池 + histo 表

### C. CPU 异常（Phase 2 重点）

```
dashboard.*  jvm.info(processCpu)  thread.top  profiler.*
```

**页面**：CPU 仪表盘 + 火焰图

### D. 辅助诊断（已实现部分）

```
env.*  class.*  decompile.*  logger.list  jvm.info
```

### E. 动态追踪（Phase 3，按需）

```
method.watch  method.trace  timetunnel.*
```

### F. 高危 / 扩展（Phase 4+，默认不做）

```
hotswap.*  ognl.eval  dump.heap(L2 审批可选)
```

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
