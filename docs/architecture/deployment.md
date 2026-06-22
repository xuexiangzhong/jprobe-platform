# 部署指南

## 1. 部署拓扑

### 1.1 最小化（开发/体验）

单机部署全部组件：

```
┌─────────────────────────────────────────┐
│  dev-machine                             │
│  ├── jprobe-server    (port 8080/8443)  │
│  ├── jprobe-console   (Nginx :80)       │
│  ├── Redis            (:6379)           │
│  ├── PostgreSQL       (:5432)           │
│  ├── jprobe-agent                       │
│  └── demo-app + jprobe-probe.jar        │
└─────────────────────────────────────────┘
```

### 1.2 生产推荐

```
                    ┌──────────────┐
                    │   Nginx LB   │
                    │  (WSS 粘滞)  │
                    └──────┬───────┘
           ┌───────────────┼───────────────┐
           ▼               ▼               ▼
    ┌────────────┐  ┌────────────┐  ┌────────────┐
    │ Server-1   │  │ Server-2   │  │ Server-N   │
    └─────┬──────┘  └─────┬──────┘  └─────┬──────┘
          │               │               │
          └───────────────┼───────────────┘
                          │
              ┌───────────┼───────────┐
              ▼           ▼           ▼
           Redis      PostgreSQL    MinIO/OSS
                          │
        ┌─────────────────┼─────────────────┐
        ▼                 ▼                 ▼
  app-server-01     app-server-02     app-server-N
  (jprobe-agent)    (jprobe-agent)    (jprobe-agent)
        │                 │                 │
   business JVM      business JVM      business JVM
```

---

## 2. 组件部署要求

| 组件 | 部署位置 | 实例数 | 资源建议 |
|------|----------|--------|----------|
| jprobe-server | 独立集群 | ≥2（高可用） | 2C4G 起 |
| jprobe-console | CDN / Nginx 静态 | ≥1 | 轻量 |
| Redis | 独立 / 云托管 | 主从或集群 | 1G 内存起 |
| PostgreSQL | 独立 / 云托管 | 主从 | 按审计量 |
| MinIO/OSS | 对象存储 | — | 按 dump 量 |
| jprobe-agent | **每台业务机器** | 1/机 | 256M 内存 |
| jprobe-probe.jar | 目标 JVM | 1/进程 | 堆外 ~50M |

---

## 3. 业务应用接入

### 3.1 启动时挂载（推荐）

```bash
java \
  -javaagent:/opt/jprobe/jprobe-probe.jar \
  -Djprobe.server.url=wss://jprobe.example.com/ws/agent \
  -Djprobe.app.name=order-service \
  -jar order-service.jar
```

### 3.2 动态 Attach

Host Agent 发现本机 JVM 后自动 Attach，或通过控制台手动触发：

```bash
# Host Agent 配置
jprobe.agent.server-url=wss://jprobe.example.com/ws/agent
jprobe.agent.auto-attach=true
jprobe.agent.app-name=order-service
```

### 3.3 Kubernetes

```yaml
# DaemonSet 部署 Host Agent（每节点一个）
apiVersion: apps/v1
kind: DaemonSet
metadata:
  name: jprobe-agent
spec:
  template:
    spec:
      containers:
        - name: jprobe-agent
          image: jprobe/agent:1.0.0
          securityContext:
            privileged: true   # Attach 需要
          env:
            - name: JPROBE_SERVER_URL
              value: "wss://jprobe.example.com/ws/agent"
```

业务 Pod 通过 `JAVA_TOOL_OPTIONS` 注入 probe：

```yaml
env:
  - name: JAVA_TOOL_OPTIONS
    value: "-javaagent:/opt/jprobe/jprobe-probe.jar"
```

---

## 4. Server 配置项

```yaml
# application.yml
jprobe:
  server:
  websocket:
    agent-path: /ws/agent
    tunnel-path: /ws/tunnel
    console-path: /ws/console
    heartbeat-interval-ms: 30000
  redis:
    url: redis://localhost:6379
  storage:
    type: minio
    endpoint: http://minio:9000
    bucket: jprobe-dumps
  auth:
    type: oauth2  # 或 ldap / internal
  audit:
    retention-days: 90
```

---

## 5. 网络与安全

| 端口 | 方向 | 说明 |
|------|------|------|
| 443 | Console → Server | HTTPS + WSS |
| 443 | Agent → Server | WSS 出站 |
| — | Agent ↔ Probe | 本地 IPC（不暴露公网） |

- Agent 与 Server 之间建议 **mTLS**
- 生产环境 L2 能力默认关闭，按角色开放
- heapdump 文件存储加密，下载链接限时有效

---

## 6. 高可用要点

1. **Server 集群**：无状态，Agent 路由表存 Redis
2. **WSS 粘滞**：Nginx `ip_hash` 或基于 `sessionId` 的一致性哈希
3. **Agent 重连**：断线指数退避重连，实例状态最终一致
4. **Probe 升级**：滚动升级 Agent 包，Server 校验版本兼容性后分批推送

---

## 7. 与 APM 共存

若业务已挂载 SkyWalking / OTel Agent：

- 探针独立 jar，经 `--add-opens` 等参数解决 JDK 模块访问
- 上线前在预发环境做 **双 Agent 兼容性测试**
- 增强类数量设上限，避免与 APM 增强链冲突

```bash
# JDK 17+ 常见补充参数
--add-opens java.base/java.lang=ALL-UNNAMED
--add-opens java.base/java.util=ALL-UNNAMED
```
