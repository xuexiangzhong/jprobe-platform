# WebSocket 协议规范

**版本**：`1.0`  
**传输**：WebSocket（JSON 文本帧）  
**字符编码**：UTF-8

---

## 1. 连接类型

系统存在三类 WebSocket 连接：

| 连接 | 端点 | 发起方 | 用途 |
|------|------|--------|------|
| **Agent 控制连接** | `wss://{server}/ws/agent` | Host Agent | 注册、心跳、接收指令 |
| **Agent 隧道连接** | `wss://{server}/ws/tunnel` | Host Agent | 转发 Console 会话数据 |
| **Console 连接** | `wss://{server}/ws/console` | Web 前端 | 接收流式事件、实时推送 |

REST API（`https://{server}/api/**`）用于非实时的 CRUD 和一次性 Capability 调用。

---

## 2. 统一消息信封（Envelope）

所有 WebSocket 消息均使用以下 JSON 结构：

```json
{
  "version": "1.0",
  "type": "request | response | event | error | ack | ping | pong",
  "id": "uuid",
  "correlationId": "uuid",
  "timestamp": 1719043200000,
  "source": "console | server | agent | probe",
  "target": "console | server | agent | probe",
  "route": {
    "agentId": "agent-abc123",
    "instanceId": "inst-xyz789",
    "sessionId": "sess-001"
  },
  "payload": { }
}
```

### 字段说明

| 字段 | 必填 | 说明 |
|------|------|------|
| `version` | 是 | 协议版本，当前 `1.0` |
| `type` | 是 | 消息类型 |
| `id` | 是 | 本消息唯一 ID（UUID） |
| `correlationId` | 否 | 关联的请求 ID（response/event 指向 request） |
| `timestamp` | 是 | 毫秒时间戳 |
| `source` / `target` | 是 | 消息来源与目标 |
| `route` | 否 | 路由信息，跨组件转发时必填 |
| `payload` | 是 | 业务载荷，结构因 type 而异 |

---

## 3. 消息类型

### 3.1 request（Capability 调用请求）

```json
{
  "version": "1.0",
  "type": "request",
  "id": "req-001",
  "timestamp": 1719043200000,
  "source": "server",
  "target": "probe",
  "route": {
    "agentId": "agent-abc123",
    "instanceId": "inst-xyz789",
    "sessionId": "sess-001"
  },
  "payload": {
    "capabilityId": "thread.list",
    "mode": "sync",
    "params": {
      "blockTime": 0,
      "sampleInterval": 0
    },
    "timeoutMs": 30000
  }
}
```

| payload 字段 | 说明 |
|--------------|------|
| `capabilityId` | 能力 ID，见 [capabilities.md](capabilities.md) |
| `mode` | `sync` 一次性 / `stream` 流式 |
| `params` | 能力参数，各 Capability 自定义 |
| `timeoutMs` | 超时（sync 模式） |

### 3.2 response（一次性响应）

```json
{
  "version": "1.0",
  "type": "response",
  "id": "res-001",
  "correlationId": "req-001",
  "timestamp": 1719043201000,
  "source": "probe",
  "target": "server",
  "route": { "sessionId": "sess-001" },
  "payload": {
    "capabilityId": "thread.list",
    "status": "ok",
    "data": {
      "threads": [
        {
          "id": 1,
          "name": "main",
          "state": "RUNNABLE",
          "cpuPercent": 12.5,
          "stackTrace": ["..."]
        }
      ]
    }
  }
}
```

### 3.3 event（流式事件）

用于 watch、trace、monitor、dashboard 等持续推送：

```json
{
  "version": "1.0",
  "type": "event",
  "id": "evt-001",
  "correlationId": "req-001",
  "timestamp": 1719043202000,
  "source": "probe",
  "target": "console",
  "route": { "sessionId": "sess-001" },
  "payload": {
    "capabilityId": "method.watch",
    "eventType": "data",
    "sequence": 42,
    "data": {
      "className": "com.example.OrderService",
      "methodName": "createOrder",
      "params": ["{...}"],
      "returnObj": null,
      "costMs": 15,
      "throwable": null
    }
  }
}
```

| eventType | 说明 |
|-----------|------|
| `data` | 正常数据 |
| `complete` | 流结束 |
| `heartbeat` | 流心跳（无数据时保活） |

### 3.4 error

```json
{
  "version": "1.0",
  "type": "error",
  "id": "err-001",
  "correlationId": "req-001",
  "timestamp": 1719043201000,
  "source": "probe",
  "target": "server",
  "payload": {
    "code": "CAPABILITY_TIMEOUT",
    "message": "thread.list timed out after 30000ms",
    "details": { }
  }
}
```

### 3.5 ack / ping / pong

- **ack**：收到 request 后立即回复，表示 Probe 已接收并开始处理
- **ping / pong**：连接保活，间隔 30s

---

## 4. Agent 注册流程

### 4.1 控制连接握手

Agent 连接 `wss://{server}/ws/agent` 后发送注册消息：

```json
{
  "version": "1.0",
  "type": "request",
  "id": "reg-001",
  "timestamp": 1719043200000,
  "source": "agent",
  "target": "server",
  "payload": {
    "action": "register",
    "agentId": "agent-abc123",
    "host": {
      "hostname": "app-server-01",
      "ip": "10.0.1.100",
      "os": "linux",
      "agentVersion": "1.0.0"
    },
    "instances": [
      {
        "instanceId": "inst-xyz789",
        "pid": 12345,
        "mainClass": "com.example.Application",
        "jvmVersion": "17.0.2",
        "startTime": 1719040000000,
        "probeVersion": "1.0.0",
        "status": "attached"
      }
    ]
  }
}
```

Server 响应：

```json
{
  "type": "response",
  "correlationId": "reg-001",
  "payload": {
    "status": "ok",
    "agentId": "agent-abc123",
    "heartbeatIntervalMs": 30000
  }
}
```

### 4.2 心跳

Agent 每 30s 发送 ping；实例列表变化时随心跳上报 diff。

### 4.3 隧道连接

Console 会话建立时，Server 通知 Agent 打开隧道：

```
Server → Agent (control): { action: "openTunnel", sessionId, instanceId }
Agent → Server (tunnel):  建立 wss://{server}/ws/tunnel?sessionId=xxx
后续该 session 的所有 request/event 经隧道连接转发
```

---

## 5. Capability ID 命名规范

格式：`{domain}.{action}`

| domain | 说明 | 示例 |
|--------|------|------|
| `jvm` | JVM 信息 | `jvm.info`, `jvm.memory` |
| `thread` | 线程 | `thread.list`, `thread.stack` |
| `class` | 类搜索 | `class.search`, `class.method` |
| `classloader` | 类加载器 | `classloader.tree` |
| `decompile` | 反编译 | `decompile.class` |
| `method` | 方法追踪 | `method.watch`, `method.trace`, `method.monitor` |
| `stack` | 调用栈 | `stack.current` |
| `timetunnel` | 时光隧道 | `timetunnel.record`, `timetunnel.replay` |
| `memory` | 内存 | `memory.info`, `memory.histo` |
| `dump` | Dump | `dump.heap` |
| `profiler` | 性能剖析 | `profiler.start`, `profiler.stop` |
| `hotswap` | 热替换 | `hotswap.redefine` |
| `env` | 环境 | `env.sysprop`, `env.sysenv`, `env.vmoption` |
| `logger` | 日志 | `logger.list`, `logger.setLevel` |
| `ognl` | 表达式 | `ognl.eval` |
| `dashboard` | 仪表盘 | `dashboard.snapshot`, `dashboard.stream` |

完整列表见 [capabilities.md](capabilities.md)。

---

## 6. 错误码

| 代码 | HTTP 映射 | 说明 |
|------|-----------|------|
| `AGENT_OFFLINE` | 503 | Agent 未连接 |
| `INSTANCE_NOT_FOUND` | 404 | 实例不存在 |
| `CAPABILITY_NOT_FOUND` | 400 | 未知 Capability |
| `CAPABILITY_DENIED` | 403 | 权限不足 |
| `CAPABILITY_TIMEOUT` | 504 | 执行超时 |
| `CAPABILITY_FAILED` | 500 | Probe 执行失败 |
| `STREAM_CLOSED` | 409 | 流式会话已关闭 |
| `PROTOCOL_VERSION_MISMATCH` | 400 | 协议版本不兼容 |
| `RATE_LIMITED` | 429 | 限流 |

---

## 7. 大文件传输

heapdump / .jfr / profiler 结果不走 WebSocket 主通道，采用分片上传：

```
1. Probe 生成文件，返回 { fileId, size, checksum }
2. Agent 分片读取，经 WSS 发送 type=file_chunk 消息
3. Server 写入 OSS，完成后返回 downloadUrl 给 Console
```

`file_chunk` payload：

```json
{
  "fileId": "file-001",
  "chunkIndex": 0,
  "totalChunks": 100,
  "data": "base64...",
  "checksum": "sha256..."
}
```

---

## 8. 协议演进

- 通过 `version` 字段协商；Server 支持 `1.0` 起至少两个 minor 版本
- 新增 Capability 不改变信封结构，仅扩展 `capabilityId` 和 `params`
- 破坏性变更升 major 版本，Server 拒绝不兼容的 Agent 注册并提示升级

---

## 9. 与 REST API 的关系

| 场景 | 协议 |
|------|------|
| 实例列表、审计查询、用户管理 | REST |
| 一次性 Capability（sync） | REST 触发，结果经 REST 返回；内部仍走 WSS 到 Probe |
| 流式 Capability（stream） | Console WSS 订阅 |
| Agent 注册、心跳 | WSS 控制连接 |

REST 入口示例：

```
POST /api/v1/instances/{instanceId}/capabilities/{capabilityId}/invoke
GET  /api/v1/instances
GET  /api/v1/audit/logs
WS   /ws/console?token=xxx
```
