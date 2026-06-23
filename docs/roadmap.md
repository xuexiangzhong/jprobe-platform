# 实施路线图

## 产品定位

JProbe 是面向 **生产故障排查** 的 Java 在线诊断平台，核心场景：

| 场景 | 典型症状 | 排查目标 |
|------|----------|----------|
| **死锁 / 线程阻塞** | 接口超时、线程池打满、`BLOCKED`/`WAITING` 激增 | 定位死锁环、锁持有者、阻塞栈 |
| **内存异常** | OOM、Full GC 频繁、堆持续增长 | 看堆/GC/对象分布，必要时拉 heap dump |
| **CPU 异常** | 负载飙高、响应变慢 | 看进程 CPU、热点线程、采样火焰图 |

> **架构约束**：不使用 Redis、PostgreSQL。实例路由与 Agent 会话存 **内存**；审计日志用 **H2**（可换文件库）。大文件（heap dump）落 **本地磁盘**，不做 OSS 依赖。

---

## 当前进度（截至 Phase 2 基础）

### 已完成

| 类别 | 能力 / 功能 |
|------|-------------|
| 平台 | Host Agent 自动发现 + Attach、WebSocket 注册/心跳、Capability RPC |
| 存储 | `AgentRegistry` 内存、`AuditLog` H2、`GET /api/v1/audit/logs` |
| Console | 实例列表、诊断页（JVM / 线程 / 内存池 / 环境 / Logger / 类搜索 / 反编译 / 审计） |
| 只读诊断 | `jvm.info`、`thread.list`、`memory.info`、`class.*`、`decompile.class`、`env.*`、`logger.list` |

### 与核心场景的关键差距

详见 [troubleshooting-focus.md](architecture/troubleshooting-focus.md)。

| 优先级 | 缺口 | 对应 Arthas |
|--------|------|-------------|
| **P0** | 死锁检测 + 锁信息 | `thread -b` |
| **P0** | 实时 Dashboard（CPU/内存/GC/线程数） | `dashboard` |
| **P0** | CPU 热点线程 | `thread -n` |
| **P1** | 对象直方图 | `memory` / jmap histo |
| **P1** | 进程 CPU 利用率 | dashboard 进程 CPU 行 |
| **P1** | 单线程完整栈 | `thread id` |
| **P2** | CPU 采样火焰图 | `profiler` |
| **P2** | Heap Dump | `heapdump` |
| **P3** | watch/trace（辅助定位慢调用） | `watch` / `trace` |

---

## Phase 1 — 平台骨架 ✅

**目标**：Agent 注册、实例列表、基础只读诊断。

| 任务 | 状态 |
|------|------|
| Envelope 与 Capability SPI | ✅ |
| Host Agent + Probe IPC + Attach | ✅ |
| Server WSS + 内存实例表 + H2 审计 | ✅ |
| Console 实例列表 + 基础诊断页 | ✅ |

**验收**：Web 选实例 → 查看 JVM / 线程 / 类搜索。✅ 已通过

---

## Phase 2 — 死锁 / 内存 / CPU 排查（当前阶段）

**目标**：三大核心场景可在 Web 完成「发现 → 定位 → 取证」闭环。

### 2A 死锁与线程（P0）

| 任务 | 模块 | 产出 |
|------|------|------|
| `thread.deadlock` | jprobe-core + probe | `ThreadMXBean.findDeadlockedThreads()`，输出死锁环与栈 |
| 增强 `thread.list` | jprobe-core | 锁持有者、锁名称、`BLOCKED` 过滤 |
| `thread.stack` | jprobe-core + probe | 指定 threadId 完整栈 |
| `thread.top` | jprobe-core + probe | CPU 占用最高的 N 个线程（对标 `thread -n`） |
| Console 线程页 | jprobe-console | 死锁告警卡片、阻塞线程高亮、一键查栈 |

**验收**：模拟死锁 → Console 展示死锁环与涉及线程栈。

### 2B 内存异常（P0~P1）

| 任务 | 模块 | 产出 |
|------|------|------|
| `dashboard.snapshot` | jprobe-core | 堆/GC/类加载快照（含各内存池） |
| `dashboard.stream` | jprobe-core + server + console | 5s 采样推送堆/GC/线程数趋势 |
| `memory.histo` | jprobe-core + probe | 对象实例数与占用 Top N |
| Console 内存页 | jprobe-console | 内存池表格 + GC 次数/耗时 + histo 表 + 趋势图（ECharts） |

**验收**：内存泄漏 Demo → histo 显示某类实例数异常；Dashboard 可见堆曲线上升。

### 2C CPU 异常（P0~P2）

| 任务 | 模块 | 产出 |
|------|------|------|
| 扩展 `jvm.info` / dashboard | jprobe-core | `processCpuLoad`、`systemCpuLoad`（`com.sun.management`） |
| `dashboard.stream` | 同上 | CPU 利用率时序 |
| `profiler.start/stop` | jprobe-core/profiler | async-profiler CPU 采样，结果 JSON/折叠栈 |
| Console CPU 页 | jprobe-console | CPU 仪表盘 + 热点线程表 + 火焰图（speedscope 或表格栈） |

**验收**：CPU 空转 Demo → Dashboard CPU 升高；profiler 输出热点方法。

---

## Phase 3 — 深度取证与辅助追踪

| 任务 | 说明 | 优先级 |
|------|------|--------|
| `dump.heap` | HotSpotDiagnosticMXBean，文件落 Agent 本机，Console 提供下载 | P2 |
| `method.watch` / `trace` | ByteBuddy，辅助定位慢路径与异常参数 | P3 |
| `stack.current` | 当前调用栈 | P3 |
| Console WSS 订阅框架 | 统一流式会话（dashboard / watch） | P1（dashboard 前置） |

**验收**：OOM 前拉 heap dump；watch 某方法可见入参/返回值流。

---

## Phase 4 — 扩展能力（按需）

| 任务 | 说明 |
|------|------|
| `logger.setLevel` | 临时开 DEBUG，辅助排查 |
| `timetunnel.*` | 方法调用录制回放 |
| `hotswap.*` / `ognl.eval` | 高危，默认关闭 |
| RBAC | 多用户场景再引入 |

---

## 明确不做 / 降级

| 项 | 原因 |
|----|------|
| Redis 路由表 | 单 Server 或粘性 LB + 内存注册表足够；多 Server 可用 sticky session |
| PostgreSQL | H2 文件库满足审计；元数据量小 |
| ApplicationCenterAdapter / CMDB | 非排查核心；实例列表来自 Agent 上报即可 |
| MinIO/OSS | heap dump 先落本机路径，需要时再扩展 |
| 在线 Debug（Bistoury 式） | 复杂度高，非当前目标 |

---

## 里程碑

```
M1 ✅  实例管理 + 基础只读诊断
M2 🔄  死锁检测 + Dashboard + CPU/内存趋势 + histo
M3     heap dump + profiler 火焰图 + watch/trace
M4     扩展能力 + RBAC（可选）
```
