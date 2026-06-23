# 架构总览

## 1. 设计目标

| 目标 | 说明 |
|------|------|
| **故障排查优先** | 聚焦 **死锁 / 内存异常 / CPU 异常** 三大生产场景（见 [troubleshooting-focus.md](troubleshooting-focus.md)） |
| 平台化 | 所有操作通过 Web 控制台完成，支持多实例 |
| 轻量部署 | **无 Redis、无 PostgreSQL**；实例路由内存化，审计 H2 |
| 低侵入 | Host Agent 自动 Attach 或 `-javaagent`，业务零改造 |
| 可审计 | 每次 Capability 调用写入 H2 审计表 |

> 完整 Arthas 能力对标为长期目标；实现顺序以排查场景优先级为准，见 [roadmap.md](../roadmap.md)。

## 2. 与 Arthas 架构的差异

```
Arthas（不采用）:
  用户 ──CLI/Telnet──▶ JVM 内嵌命令引擎 + HTTP Server

JProbe（采用）:
  用户 ──Web──▶ Control Plane ──WebSocket──▶ Host Agent ──Attach──▶ Probe
                     │                              │
                     ├── 权限/审计/持久化            └── 仅执行 Capability
                     └── 结构化 API，非命令字符串
```

## 3. 四层架构

```
┌─────────────────────────────────────────────────────────────────────┐
│  L1  jprobe-console（Web SPA）                                       │
│      实例管理 | 诊断 Dashboard | 线程/死锁 | 内存/CPU | 审计            │
└───────────────────────────────┬─────────────────────────────────────┘
                                │ HTTPS + WSS（流式 Dashboard 规划中）
┌───────────────────────────────▼─────────────────────────────────────┐
│  L2  jprobe-server（控制面）                                          │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐              │
│  │ REST API │ │ Agent    │ │ Capability│ │ Audit    │              │
│  │ Gateway  │ │ Registry │ │ Orchestrator│ │ (H2)   │              │
│  │          │ │ (内存)   │ │           │ │          │              │
│  └──────────┘ └──────────┘ └──────────┘ └──────────┘              │
└───────────────────────────────┬─────────────────────────────────────┘
                                │ WebSocket（控制连接 + 数据隧道）
┌───────────────────────────────▼─────────────────────────────────────┐
│  L3  jprobe-agent（宿主机守护进程，与业务同机部署）                      │
│      注册心跳 | 接收指令 | Attach 目标 JVM | 流式数据转发               │
└───────────────────────────────┬─────────────────────────────────────┘
                                │ Attach API / 本地 IPC
┌───────────────────────────────▼─────────────────────────────────────┐
│  L4  jprobe-probe（进程内探针，javaagent）                             │
│      Capability 插件 | ByteBuddy 增强 | JMX/JFR | 反编译 | Profiler   │
└─────────────────────────────────────────────────────────────────────┘

        ┌─────────────────────┐
        │  应用中心 / CMDB     │  ← 可选，提供「应用 → 机器 → 实例」拓扑
        └─────────────────────┘
```

## 4. 数据流

### 4.1 一次性查询（如 thread.list）

```
Console ──REST──▶ Server ──WSS RPC──▶ Agent ──IPC──▶ Probe
Console ◀──REST─── Server ◀──WSS────── Agent ◀──IPC─── Probe
```

### 4.2 流式观测（如 method.watch）

```
Console ──WSS 订阅──▶ Server ──WSS 转发──▶ Agent ──IPC──▶ Probe
Console ◀──WSS 事件流──────────────────────────────────────── Probe
        （Server 负责鉴权、审计；流式能力 Phase 2 起逐步接入）
```

### 4.3 大文件（heapdump）

```
Probe 写 Agent 本机目录 ──▶ Server 提供下载 API ──▶ Console 下载
（不依赖对象存储；路径可配置）
```

## 5. 技术选型原则

| 层级 | 自研 | 复用开源 |
|------|------|----------|
| 协议 & 消息模型 | ✅ jprobe-protocol | — |
| Capability 插件框架 | ✅ jprobe-core | — |
| 字节码增强 | 封装层自研 | ByteBuddy |
| 反编译 | 封装层自研 | CFR |
| CPU 火焰图 | 集成层自研 | async-profiler |
| JVM 观测 | 封装层自研 | JMX、`com.sun.management`（CPU） |
| 控制面 | ✅ jprobe-server | Spring Boot、H2 |
| Web UI | ✅ jprobe-console | Vue 3、Ant Design Vue、ECharts（Dashboard 规划中） |

## 6. 安全模型

| 级别 | 能力示例 | 默认策略 |
|------|----------|----------|
| L0 只读 | thread、jvm、sc、jad | 开发人员可用 |
| L1 观测 | watch、trace、monitor | 需申请，自动过期 |
| L2 高危 | redefine、ognl、heapdump | 仅 SRE，需审批，全量审计 |

## 7. 参考的业界方案

本架构综合以下成熟实践，**不照搬其中任一项目的代码结构**：

- **Arthas**：能力语义参考，排查 playbook 对齐
- **JMX / ThreadMXBean**：死锁检测、线程与内存指标
