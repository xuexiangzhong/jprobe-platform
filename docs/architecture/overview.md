# 架构总览

## 1. 设计目标

| 目标 | 说明 |
|------|------|
| 功能完整 | 覆盖 Arthas 全部诊断能力（见 [capabilities.md](capabilities.md)） |
| 平台化 | 所有操作通过 Web 控制台完成，支持多应用、多实例 |
| 自研为主 | 平台层（协议、控制面、插件框架、UI）自研；底层复用成熟库 |
| 生产可用 | RBAC、操作审计、限流、危险命令管控 |
| 低侵入 | `-javaagent` 或动态 Attach，业务零改造 |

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
│      实例管理 | JVM 面板 | 线程 | 追踪 | 反编译 | 火焰图 | 审计        │
└───────────────────────────────┬─────────────────────────────────────┘
                                │ HTTPS + WSS
┌───────────────────────────────▼─────────────────────────────────────┐
│  L2  jprobe-server（控制面）                                          │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐ │
│  │ API      │ │ Session  │ │ Router   │ │ Audit    │ │ Storage  │ │
│  │ Gateway  │ │ Manager  │ │ (Redis)  │ │ Log      │ │ (PG+OSS) │ │
│  └──────────┘ └──────────┘ └──────────┘ └──────────┘ └──────────┘ │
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
         （Server 负责鉴权、落库、限流）
```

### 4.3 大文件（heapdump / .jfr）

```
Probe 写本地临时文件 ──分片上传 WSS──▶ Agent ──▶ Server ──▶ OSS
Console ◀──下载链接── Server
```

## 5. 技术选型原则

| 层级 | 自研 | 复用开源 |
|------|------|----------|
| 协议 & 消息模型 | ✅ jprobe-protocol | — |
| Capability 插件框架 | ✅ jprobe-core | — |
| 字节码增强 | 封装层自研 | ByteBuddy |
| 反编译 | 封装层自研 | CFR |
| CPU 火焰图 | 集成层自研 | async-profiler |
| JVM 观测 | 封装层自研 | JMX、JFR API |
| 控制面 | ✅ jprobe-server | Spring Boot、Redis、PostgreSQL |
| Web UI | ✅ jprobe-console | React、Monaco、speedscope、ECharts |

## 6. 安全模型

| 级别 | 能力示例 | 默认策略 |
|------|----------|----------|
| L0 只读 | thread、jvm、sc、jad | 开发人员可用 |
| L1 观测 | watch、trace、monitor | 需申请，自动过期 |
| L2 高危 | redefine、ognl、heapdump | 仅 SRE，需审批，全量审计 |

## 7. 参考的业界方案

本架构综合以下成熟实践，**不照搬其中任一项目的代码结构**：

- **Bistoury**：UI + Proxy + Agent 分层、应用中心
- **ARMS**：白屏化诊断、OTel 兼容思路、企业级鉴权审计
- **Arthas Tunnel**：WebSocket 隧道、Redis 集群路由
- **Glowroot Central**：Collector + Agent 分离、Web 结构化展示
- **JFR / JMC**：低开销持续剖析
