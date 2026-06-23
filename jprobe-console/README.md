# JProbe Console

JProbe Web 控制台，独立 SPA，通过 REST API 与 `jprobe-server` 通信。

## 技术栈

- Vue 3 + TypeScript + Vite
- Ant Design Vue + 侧栏 Layout（类 Vben 结构）
- Pinia + Axios
- Vue Router

后续规划（见 [troubleshooting-focus.md](../docs/architecture/troubleshooting-focus.md)）：

- **ECharts**：Dashboard 堆/CPU/GC 趋势（`dashboard.stream`）
- **死锁 / 热点线程 UI**：`thread.deadlock`、`thread.top`
- **speedscope**：profiler 火焰图

## 开发

```bash
cd jprobe-console
npm install
cp .env.example .env.local   # 按需修改 VITE_JPROBE_API_BASE_URL
npm run dev
# 访问 http://localhost:3000
# API / WebSocket 直连 jprobe-server（默认 http://localhost:9092）
```

环境变量（`.env.local`）：

| 变量 | 说明 |
|------|------|
| `VITE_JPROBE_API_BASE_URL` | Server HTTP 根地址，如 `http://localhost:9092` |
| `VITE_JPROBE_TOKEN` | 与 `jprobe.server.api-token` 一致（可选） |

开发时 Network 中应能看到对 `9092` 的 HTTP / WS 请求。

## 构建

```bash
npm run build
# 产物在 dist/，可部署到 Nginx 或拷贝到 jprobe-server/src/main/resources/static/
```

## 页面规划

见 [architecture/modules.md](../docs/architecture/modules.md) 第 6 节。
