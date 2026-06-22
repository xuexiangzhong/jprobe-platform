# JProbe Platform

面向生产环境的 **Java 应用在线诊断平台**。功能对标 Arthas 全集，采用 **Web 控制台 + 控制面 + 宿主机 Agent + 进程内探针** 四层架构，通信协议统一使用 **WebSocket**。

> 架构参考业界成熟方案（Bistoury / ARMS 产品形态），模块以自研为主，底层能力复用成熟开源库（ByteBuddy、CFR、async-profiler、JFR 等）。

## 模块

| 模块 | 说明 |
|------|------|
| `jprobe-protocol` | WebSocket 消息协议定义（JSON Schema / Java 模型） |
| `jprobe-core` | 探针内核：Capability 插件框架、字节码增强、JMX/JFR 封装 |
| `jprobe-agent` | 宿主机守护进程 + 进程内 Probe（javaagent） |
| `jprobe-server` | 控制面：实例注册、会话路由、权限审计、任务编排 |
| `jprobe-console` | Web 前端（SPA） |

## 文档

- [架构总览](docs/architecture/overview.md)
- [模块设计](docs/architecture/modules.md)
- [WebSocket 协议](docs/architecture/protocol.md)
- [能力域与 Arthas 映射](docs/architecture/capabilities.md)
- [部署指南](docs/architecture/deployment.md)
- [实施路线图](docs/roadmap.md)

## 技术栈

- **语言**：Java 17+（Server / Agent），TypeScript（Console）
- **通信**：WebSocket（Agent ↔ Server，Console ↔ Server）
- **路由**：Redis（多实例 Agent 路由表）
- **存储**：PostgreSQL（元数据/审计），MinIO/OSS（dump/火焰图）
- **字节码**：ByteBuddy Advice
- **剖析**：JFR Event Streaming + async-profiler
- **反编译**：CFR

## 快速开始

```bash
# 1. 构建
mvn clean package -DskipTests

# 2. 启动控制面
java -jar jprobe-server/target/jprobe-server-1.0.0-SNAPSHOT.jar

# 3. 启动 Host Agent（自动发现本机 Java 应用，无需改业务启动命令）
java -jar jprobe-agent/target/jprobe-agent-1.0.0-SNAPSHOT.jar --server 127.0.0.1:8080

# 业务应用照常启动即可
java -jar your-app.jar

# 可选：javaagent 直连模式（单进程接入）
java -javaagent:jprobe-agent/target/jprobe-agent-1.0.0-SNAPSHOT.jar=server=127.0.0.1:8080,app=demo-app -jar your-app.jar

# 4. 启动 Web 控制台
cd jprobe-console && npm install && npm run dev
# 访问 http://localhost:3000
```

### Phase 1 已实现

- Agent WebSocket 注册与心跳
- 实例列表 REST API：`GET /api/v1/instances`
- Capability 调用：`POST /api/v1/instances/{id}/capabilities/{capId}/invoke`
- 只读诊断：`jvm.info`、`thread.list`、`class.search`
- 操作审计（H2 内存库）
- Console 实例列表 + JVM/线程/类搜索页面

## 许可证

Apache License 2.0
