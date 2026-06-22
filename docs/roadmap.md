# 实施路线图

## Phase 1 — 平台骨架（目标 4~6 周）

**目标**：Agent 注册、实例列表、只读诊断可用。

| 任务 | 模块 | 产出 |
|------|------|------|
| 定义 Envelope 与核心消息模型 | jprobe-protocol | Java 模型 + JSON Schema |
| Capability SPI 框架 | jprobe-core | CapabilityPlugin、Registry |
| thread.list / jvm.info / class.search | jprobe-core + probe | 3 个插件 |
| Host Agent WebSocket 客户端 | jprobe-agent | 注册、心跳、指令转发 |
| Probe IPC 服务 | jprobe-agent | LocalChannel |
| Server Agent WSS 端点 + Redis 路由 | jprobe-server | Agent 上线可见 |
| 实例列表 REST API | jprobe-server | GET /api/v1/instances |
| Console 实例列表页 | jprobe-console | 基础 SPA |
| 操作审计 MVP | jprobe-server | 写入 PostgreSQL |

**验收**：Web 页面选择实例 → 查看线程列表和 JVM 信息。

---

## Phase 2 — 观测增强（目标 4~6 周）

| 任务 | 产出 |
|------|------|
| dashboard.stream | 实时 JVM 面板 |
| decompile.class（CFR） | 反编译页面 |
| env.* / memory.info / logger.list | 环境变量、内存、日志页面 |
| classloader.tree / class.method | 类浏览器完善 |
| Console WSS 订阅框架 | 流式数据展示基础 |
| 应用中心适配接口 | ApplicationCenterAdapter |

**验收**：类搜索 → 反编译 → 查看 JVM 实时面板。

---

## Phase 3 — 动态追踪（目标 6~8 周）

| 任务 | 产出 |
|------|------|
| ByteBuddy InstrumentationService | 增强基础设施 |
| method.watch / trace / monitor | 追踪插件 + 实时日志流 UI |
| stack.current | 调用栈 |
| timetunnel.* | 时光隧道录制与回放 |
| StreamSessionManager | 流式会话生命周期管理 |
| L1 权限控制 | RBAC 按角色开放 |

**验收**：Web 配置 watch 条件 → 实时查看方法入参/返回值 → 回放 tt 记录。

---

## Phase 4 — 高级诊断（目标 6~8 周）

| 任务 | 产出 |
|------|------|
| profiler.*（async-profiler） | 火焰图页面（speedscope） |
| memory.histo / dump.heap | 内存分析 + OSS 分片上传 |
| hotswap.* | 热部署（L2 审批流） |
| ognl.eval（沙箱） | 默认关闭，SRE 可申请 |
| 全量审计 + 告警 | 危险操作通知 |
| K8s DaemonSet 部署文档与 Helm Chart | 生产部署 |

**验收**：Arthas 能力总表（capabilities.md）全部 Capability 可在 Web 触发。

---

## Phase 5 — 可选增强

| 任务 | 说明 |
|------|------|
| 在线 Debug 断点快照 | 参考 Bistoury，不阻塞应用 |
| JFR 持续剖析 | dashboard 增强，JDK 11+ |
| CMDB 深度集成 | 替换内置应用中心 |
| OTel 指标导出 | 与现有 APM 体系融合 |

---

## 里程碑

```
M1 (Week 6)   ─ 实例管理 + 只读诊断
M2 (Week 12)  ─ 类浏览 + 反编译 + JVM 面板
M3 (Week 20)  ─ watch/trace/monitor + 时光隧道
M4 (Week 28)  ─ 全量 Capability + 生产部署方案
```

---

## 技术债务与风险登记

| 风险 | 缓解 | 负责阶段 |
|------|------|----------|
| 多 JDK 版本兼容 | CI 矩阵 8/11/17/21 | Phase 1 起 |
| ByteBuddy 与 APM 冲突 | 双 Agent 集成测试 | Phase 3 |
| Bistoury 式在线 Debug 复杂度高 | 放 Phase 5 | — |
| async-profiler native 依赖 | 容器镜像内置 .so | Phase 4 |
| ognl 安全风险 | 沙箱 + 默认禁用 | Phase 4 |
