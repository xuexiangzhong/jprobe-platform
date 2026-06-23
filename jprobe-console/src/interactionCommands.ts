/**
 * 与 Java 端 {@code com.jprobe.protocol.command.InteractionCommand} 对齐。
 * 便于 Console 查阅全部 Server / Agent / Console 交互指令。
 */
export const InteractionCommand = {
  // Agent 上行
  AGENT_REGISTER: 'register',
  AGENT_HEARTBEAT: 'heartbeat',

  // 传输层
  TRANSPORT_PING: 'ping',
  TRANSPORT_PONG: 'pong',

  // Console WebSocket 上行
  CONSOLE_SUBSCRIBE: 'subscribe',
  CONSOLE_UNSUBSCRIBE: 'unsubscribe',
  CONSOLE_WS_PING: 'ping',

  // Console WebSocket 下行
  CONSOLE_CONNECTED: 'connected',
  CONSOLE_SUBSCRIBED: 'subscribed',
  CONSOLE_UNSUBSCRIBED: 'unsubscribed',
  CONSOLE_WATCH_EVENT: 'watch.event',
  CONSOLE_WATCH_COMPLETE: 'watch.complete',
  CONSOLE_WS_PONG: 'pong',
  CONSOLE_ERROR: 'error',

  // 诊断能力（Server REST / Agent 本地均可执行）
  JVM_INFO: 'jvm.info',
  THREAD_LIST: 'thread.list',
  THREAD_STACK: 'thread.stack',
  THREAD_DEADLOCK: 'thread.deadlock',
  METHOD_WATCH: 'method.watch',
  MEMORY_INFO: 'memory.info',
  DUMP_HEAP: 'dump.heap',
} as const

export type InteractionCommandCode =
  (typeof InteractionCommand)[keyof typeof InteractionCommand]

/** Server REST 路径（Console → Server → Agent） */
export const RestCommand = {
  LIST_AGENTS: 'GET /api/v1/agents',
  LIST_INSTANCES: 'GET /api/v1/instances',
  INVOKE_CAPABILITY: 'POST /api/v1/instances/{instanceId}/capabilities/{capabilityId}/invoke',
  AUDIT_LOGS: 'GET /api/v1/audit/logs',
} as const
