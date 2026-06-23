# 部署指南

## 1. 部署拓扑

### 1.1 最小化（开发 / 单机排查）

**无需 Redis、PostgreSQL**。仅需 Server + Agent + Console：

```
┌─────────────────────────────────────────┐
│  dev-machine                             │
│  ├── jprobe-server    (port 8080)       │
│  ├── jprobe-console   (npm run dev :3000)│
│  ├── jprobe-agent     (连 Server WSS)    │
│  └── business-app     (被 Agent Attach)  │
└─────────────────────────────────────────┘
```

Server 内置 H2 内存库保存审计日志；实例与 Agent 连接信息在 Server **内存**中。

### 1.2 生产（小规模）

```
                    ┌──────────────┐
                    │   Nginx      │
                    │  静态 + 反代  │
                    └──────┬───────┘
                           │
                    ┌──────▼───────┐
                    │ jprobe-server│  ← 可单实例；多实例需 WSS 粘滞
                    │  H2 文件库   │     （同一 Agent 固定连同一 Server）
                    └──────┬───────┘
                           │ WSS
        ┌──────────────────┼──────────────────┐
        ▼                  ▼                  ▼
  app-server-01      app-server-02      app-server-N
  (jprobe-agent)     (jprobe-agent)     (jprobe-agent)
```

Heap dump 等大文件落在 **Agent 本机目录**，通过 Server 下载 API 拉取（Phase 3）。

---

## 2. 组件要求

| 组件 | 部署位置 | 资源建议 |
|------|----------|----------|
| jprobe-server | 1 台起 | 2C4G |
| jprobe-console | Nginx 静态或 dev server | 轻量 |
| jprobe-agent | **每台业务机器** 1 个 | 256M |
| jprobe-probe | 随 Attach 注入目标 JVM | 堆外 ~50M |

---

## 3. 业务应用接入

### 3.1 Host Agent 模式（推荐）

业务 **无需** 改启动命令：

```bash
# 每台机器
java -jar jprobe-agent.jar --server jprobe-server:8080

# 业务照常
java -jar order-service.jar
```

### 3.2 javaagent 直连（单进程）

```bash
java -javaagent:jprobe-agent.jar=server=127.0.0.1:8080,app=order-service \
  -jar order-service.jar
```

### 3.3 Kubernetes

DaemonSet 部署 Host Agent；业务 Pod 无需注入 agent（由 Host Agent Attach）。

---

## 4. Server 配置项

```yaml
# application.yml（当前默认值）
server:
  port: 8080

spring:
  datasource:
    url: jdbc:h2:mem:jprobe;DB_CLOSE_DELAY=-1   # 生产可改为 jdbc:h2:file:./data/jprobe
  autoconfigure:
    exclude:
      - org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration

jprobe:
  server:
    websocket:
      agent-path: /ws/agent
      heartbeat-interval-ms: 30000
```

---

## 5. 网络

| 端口 | 方向 | 说明 |
|------|------|------|
| 8080 | Console / Agent → Server | HTTP + WebSocket |
| — | Agent ↔ Probe | 本地 IPC |

---

## 6. 高可用说明

- **单 Server**：最简单，适合排查平台与中小规模实例  
- **多 Server**：Agent 与 Server 之间需 **粘性连接**（同一 Agent 始终连同一 Server 实例），因为路由表在内存中  
- **审计持久化**：将 H2 改为 `jdbc:h2:file:...` 或后续按需接入外部 DB（非当前必需）

---

## 7. 与 APM 共存

双 Agent 上线前在预发做兼容性测试；JDK 17+ 可能需要：

```bash
--add-opens java.base/java.lang=ALL-UNNAMED
--add-opens java.base/java.util=ALL-UNNAMED
```
