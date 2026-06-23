# JProbe Platform

面向生产环境的 **Java 应用在线诊断平台**，聚焦 **死锁、内存异常、CPU 异常** 三大排查场景。采用 **Web 控制台 + 控制面 + Host Agent + 进程内 Probe** 四层架构，通信协议统一使用 **WebSocket**。

> 能力语义参考 Arthas；平台层自研，底层复用 JMX、CFR、async-profiler 等成熟库。

## 模块

| 模块 | 说明 |
|------|------|
| `jprobe-protocol` | WebSocket 消息协议（JSON / Java 模型） |
| `jprobe-core` | Capability 插件框架、JMX 诊断封装（Java 8 字节码） |
| `jprobe-probe` | 进程内 Probe（Java 8 字节码，Attach 到目标 JVM 8–21） |
| `jprobe-agent` | Host Agent（Java 8+ 可运行，对标 arthas-boot：发现、Attach、IPC 转发） |
| `jprobe-server` | 控制面：实例注册、Capability 编排、H2 审计 |
| `jprobe-console` | Web 前端（Vue 3） |

## 文档

| 文档 | 说明 |
|------|------|
| [核心排查能力（必读）](docs/architecture/troubleshooting-focus.md) | 死锁 / 内存 / CPU：现状与待办 |
| [实施路线图](docs/roadmap.md) | 分期计划与明确不做项 |
| [架构总览](docs/architecture/overview.md) | 四层模型、数据流 |
| [能力域映射](docs/architecture/capabilities.md) | Capability 清单与实现状态 |
| [模块设计](docs/architecture/modules.md) | 包结构 |
| [部署指南](docs/architecture/deployment.md) | 单机 / 生产拓扑（无 Redis/PG） |

## 技术栈

- **语言**：Java 17+（Server），Java 8+（Host Agent / Probe，对标 Arthas boot），TypeScript + Vue 3（Console）
- **通信**：WebSocket（Agent ↔ Server）；Console 当前以 REST 为主，Dashboard 流式 WSS 规划中
- **存储**：Server **内存**实例表 + **H2** 审计（无 Redis / PostgreSQL）
- **诊断**：JMX / ThreadMXBean、CFR（反编译）、async-profiler（规划中）

## 快速开始

```bash
# 1. 构建
mvn clean package -DskipTests

# 2. 启停
./scripts/jprobe.sh start-fg   # 前台：关终端/Ctrl+C 会优雅停止（本地开发推荐）
./scripts/jprobe.sh start      # 后台：关终端后仍在运行，需 stop
./scripts/jprobe.sh stop

# DemoApp 为 test 目录下的手动验证程序，不会随 server/agent 自动启动

# 或手动启动：
# java -jar jprobe-server/target/jprobe-server-1.0.0-SNAPSHOT.jar
# java -jar jprobe-agent/target/jprobe-agent-1.0.0-SNAPSHOT.jar --server 127.0.0.1:9092

# 可选：显式指定 Probe jar 路径
# java -jar jprobe-agent/target/jprobe-agent-1.0.0-SNAPSHOT.jar \
#   --server 127.0.0.1:9092 \
#   --probe-jar jprobe-agent/target/jprobe-probe-1.0.0-SNAPSHOT.jar

# 业务应用照常启动（JDK 8 / 11 / 17 / 21 均可）
java -jar your-app.jar

# 4. Web 控制台
cd jprobe-console && npm install && npm run dev
# http://localhost:3000
```

## 实现进度

### 已完成

- Host Agent 自动发现 + Attach（JDK 8–21 目标 JVM）、WebSocket 注册/心跳
- `GET /api/v1/instances`、`POST .../capabilities/{id}/invoke`、`GET /api/v1/audit/logs`
- Capability：`jvm.info`、`thread.*`、`stack.current`、`dashboard.*`、`memory.*`、`dump.heap`（含流式下载）、`profiler.*`、`class.*`（含 `class.dump`）、`method.watch/trace/monitor`、`env.*`、`logger.*`
- Console：Agent 分组列表、诊断工作台（含 Monitor Tab）、审计页

### 下一步（Phase 2 剩余 / Phase 3）

| 优先级 | 能力 | 场景 |
|--------|------|------|
| P3 | Console WSS | 替代 Dashboard 轮询 |
| `method.watch` | 慢调用 | ✅ start/stop/poll | ✅ WSS 实时 | — |

详见 [troubleshooting-focus.md](docs/architecture/troubleshooting-focus.md)。

## 许可证

Apache License 2.0
