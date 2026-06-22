# 模块设计

## 1. 模块总览

```
jprobe-platform/
├── jprobe-protocol/      # 协议层：消息模型、常量、编解码
├── jprobe-core/          # 内核层：Capability 框架、增强引擎、工具封装
├── jprobe-agent/         # 运行时：宿主机 Agent + 进程内 Probe
├── jprobe-server/        # 控制面：API、路由、审计、存储
└── jprobe-console/       # 前端：Web SPA
```

依赖关系：

```
jprobe-console  ──(HTTP/WSS)──▶  jprobe-server
                                      │
                                      ▼
                               jprobe-protocol
                                      ▲
                    ┌─────────────────┴─────────────────┐
                    │                                   │
              jprobe-agent                          jprobe-core
                    │                                   ▲
                    └────────── jprobe-probe.jar ────────┘
                              （agent 内嵌 probe）
```

---

## 2. jprobe-protocol

**职责**：定义 Console、Server、Agent、Probe 之间统一的 WebSocket 消息格式。

| 包 | 内容 |
|----|------|
| `message` | `Envelope`、`Request`、`Response`、`Event`、`Error` |
| `capability` | Capability ID 常量、请求/响应 DTO |
| `codec` | JSON 序列化/反序列化（Jackson） |
| `constant` | 消息类型、错误码、协议版本 |

**设计原则**：

- 所有消息使用统一信封 `Envelope`，便于路由和版本演进
- Capability ID 采用 `domain.action` 命名，如 `thread.list`、`method.watch`
- 流式事件与一次性响应共用信封，通过 `type` 字段区分

---

## 3. jprobe-core

**职责**：探针侧可复用的内核，被 `jprobe-probe` 依赖，**不依赖网络层**。

### 3.1 子包结构

```
com.jprobe.core
├── capability/          # Capability 插件 SPI
│   ├── CapabilityPlugin.java
│   ├── CapabilityContext.java
│   ├── CapabilityRegistry.java
│   └── CapabilityResult.java
├── instrumentation/     # ByteBuddy 封装
│   ├── InstrumentationService.java
│   ├── AdviceRegistry.java
│   └── ClassMatcherBuilder.java
├── jvm/                 # JMX / JFR 封装
│   ├── ThreadService.java
│   ├── MemoryService.java
│   ├── JfrStreamingService.java
│   └── VmInfoService.java
├── classkit/            # 类搜索、ClassLoader 分析
│   ├── ClassSearchService.java
│   └── ClassLoaderService.java
├── decompile/           # CFR 封装
│   └── DecompileService.java
├── profiler/            # async-profiler 封装
│   └── ProfilerService.java
├── hotswap/             # redefine / retransform
│   └── HotswapService.java
├── dump/                # heapdump
│   └── HeapDumpService.java
└── util/                # 类加载隔离、安全沙箱
    ├── IsolatedClassLoader.java
    └── ExpressionSandbox.java
```

### 3.2 Capability 插件 SPI

```java
public interface CapabilityPlugin {
    /** 如 "thread.list" */
    String id();

    /** 一次性执行 */
    CapabilityResult execute(CapabilityRequest request, CapabilityContext ctx);

    /** 流式能力（watch/trace 等），默认不支持 */
    default Stream<CapabilityEvent> stream(CapabilityRequest request, CapabilityContext ctx) {
        throw new UnsupportedOperationException(id());
    }

    /** 是否支持流式 */
    default boolean supportsStreaming() { return false; }

    /** 安全级别 L0/L1/L2 */
    default SecurityLevel securityLevel() { return SecurityLevel.L0_READ_ONLY; }
}
```

每个 Arthas 能力域对应一个或多个 Plugin 实现，注册到 `CapabilityRegistry`。

### 3.3 复用的开源库

| 库 | 用途 | 封装位置 |
|----|------|----------|
| ByteBuddy | watch/trace/monitor 字节码增强 | `instrumentation/` |
| CFR | jad 反编译 | `decompile/` |
| async-profiler | CPU/alloc 火焰图 | `profiler/` |
| JDK JFR API | dashboard、持续剖析 | `jvm/JfrStreamingService` |

---

## 4. jprobe-agent

**职责**：部署在业务机器上的宿主机守护进程，管理与本机 JVM 的 Attach 和通信。

### 4.1 两个运行时组件

| 组件 | 产物 | 部署方式 |
|------|------|----------|
| **Host Agent** | `jprobe-agent.jar` | 每台机器常驻进程 |
| **In-Process Probe** | `jprobe-probe.jar` | `-javaagent` 或 Attach 注入目标 JVM |

### 4.2 Host Agent 子模块

```
com.jprobe.agent
├── bootstrap/           # 启动入口、配置加载
├── transport/           # WebSocket 客户端（连 Server）
│   ├── WsClient.java
│   ├── ControlChannel.java      # 控制连接（注册、心跳）
│   └── TunnelChannel.java       # 数据隧道（转发 Console 会话）
├── registry/            # 本机 JVM 发现与注册
│   └── LocalJvmDiscovery.java
├── attach/              # Attach API 封装
│   └── ProbeAttacher.java
├── dispatcher/          # 将 Server 指令分发给 Probe
│   └── CommandDispatcher.java
└── ipc/                 # Host Agent ↔ Probe 本地通信
    └── LocalChannel.java        # Unix Domain Socket / localhost TCP
```

### 4.3 In-Process Probe 子模块

```
com.jprobe.probe
├── PremainAgent.java            # javaagent 入口
├── AgentMain.java               # attach 入口
├── ProbeContext.java            # 持有 Instrumentation、CapabilityRegistry
├── ipc/ProbeServer.java         # 本地 IPC 服务，接收 Host Agent 指令
└── plugin/                      # 各 Capability 插件实现
    ├── jvm/
    ├── thread/
    ├── classkit/
    ├── trace/
    ├── decompile/
    ├── hotswap/
    └── profiler/
```

### 4.4 Host Agent 与 Probe 为何分离

- **权限隔离**：Attach 需要与目标进程同用户，Host Agent 统一管理
- **生命周期**：业务 JVM 重启后 Host Agent 可自动重新 Attach
- **类加载隔离**：Probe 在目标 JVM 内，使用独立 ClassLoader，避免污染业务

---

## 5. jprobe-server

**职责**：控制面，Console 与 Agent 之间的中枢。

### 5.1 子包结构

```
com.jprobe.server
├── api/                 # REST API（Console 调用）
│   ├── InstanceController.java
│   ├── CapabilityController.java
│   └── AuditController.java
├── ws/                  # WebSocket 端点
│   ├── ConsoleWsHandler.java    # Console 长连接
│   └── AgentWsHandler.java      # Agent 长连接
├── router/              # Agent 路由
│   ├── AgentRegistry.java       # 内存 + Redis 双写
│   └── SessionRouter.java       # 会话 → Agent 映射
├── orchestrator/        # 任务编排
│   ├── CapabilityOrchestrator.java
│   └── StreamSessionManager.java
├── auth/                # 认证鉴权
│   ├── RbacService.java
│   └── CapabilityGuard.java     # 按 SecurityLevel 拦截
├── audit/               # 操作审计
│   └── AuditService.java
├── storage/             # 持久化
│   ├── InstanceRepository.java
│   ├── AuditRepository.java
│   └── FileStorageService.java  # OSS/MinIO
└── appcenter/           # 应用中心适配（可插拔）
    └── ApplicationCenterAdapter.java
```

### 5.2 核心流程：Console 发起 watch

```
1. Console POST /api/capability/invoke  { instanceId, capabilityId, params }
2. Server 鉴权 → 查 Redis 找 Agent 连接 → 生成 sessionId
3. Server 经 Agent WSS 发送 Envelope(Request)
4. Agent 转发给 Probe → Probe 启动 ByteBuddy 增强
5. Probe 产生 Event 流 → Agent → Server → Console WSS 推送
6. Server 异步写入审计日志
```

---

## 6. jprobe-console

**职责**：Web 前端，结构化展示所有诊断能力。

### 6.1 页面模块

| 路由 | 对应 Capability 域 |
|------|---------------------|
| `/apps` | 应用列表（应用中心） |
| `/apps/:id/instances` | 实例列表 |
| `/instances/:id/dashboard` | JVM 仪表盘 |
| `/instances/:id/threads` | 线程分析 |
| `/instances/:id/classes` | 类/方法浏览 |
| `/instances/:id/decompile` | 反编译 |
| `/instances/:id/trace` | watch/trace/monitor |
| `/instances/:id/timetunnel` | 时光隧道 |
| `/instances/:id/memory` | 内存/heapdump |
| `/instances/:id/profiler` | 火焰图 |
| `/instances/:id/hotswap` | 热部署（L2） |
| `/audit` | 操作审计 |

### 6.2 技术栈

- React 18 + TypeScript + Vite
- Ant Design / Arco Design
- Monaco Editor（反编译、OGNL）
- speedscope（火焰图）
- ECharts（JVM 指标图表）

---

## 7. 模块间版本与发布

| 产物 | 发布频率 | 部署位置 |
|------|----------|----------|
| `jprobe-server` | 按平台迭代 | 独立集群 |
| `jprobe-agent` | 按平台迭代 | 每台业务机器 |
| `jprobe-probe.jar` | 与 agent 同版本 | 随 agent 分发或独立挂载 |
| `jprobe-console` | 按 UI 迭代 | Nginx 静态资源 |

**版本对齐规则**：Agent 与 Probe 必须同 major.minor 版本；Server 向后兼容至少 2 个协议版本。
