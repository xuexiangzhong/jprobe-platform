import { consoleWsUrl, wsTokenQuery } from '@/api'
import { InteractionCommand } from '@/interactionCommands'

export type WatchStreamMessage =
  | { type: typeof InteractionCommand.CONSOLE_CONNECTED; consoleSessionId: string }
  | { type: typeof InteractionCommand.CONSOLE_SUBSCRIBED; watchSessionId: string }
  | { type: typeof InteractionCommand.CONSOLE_UNSUBSCRIBED; watchSessionId: string }
  | { type: typeof InteractionCommand.CONSOLE_WATCH_EVENT; watchSessionId: string; event: WatchEventPayload }
  | { type: typeof InteractionCommand.CONSOLE_WATCH_COMPLETE; watchSessionId: string }
  | { type: typeof InteractionCommand.CONSOLE_WS_PONG }
  | { type: typeof InteractionCommand.CONSOLE_ERROR; message: string }

export interface WatchEventPayload {
  sequence: number
  timestamp: number
  className: string
  methodName: string
  costMs?: number
  params?: string[]
  returnObj?: string | null
  throwable?: string
}

type MessageHandler = (message: WatchStreamMessage) => void

export class WatchStreamClient {
  private ws: WebSocket | null = null
  private handler: MessageHandler | null = null
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null

  connect(onMessage: MessageHandler) {
    this.handler = onMessage
    this.openSocket()
  }

  private openSocket() {
    const url = `${consoleWsUrl()}${wsTokenQuery()}`
    this.ws = new WebSocket(url)

    this.ws.onmessage = (evt) => {
      try {
        const message = JSON.parse(evt.data as string) as WatchStreamMessage
        this.handler?.(message)
      } catch {
        // ignore malformed messages
      }
    }

    this.ws.onclose = () => {
      this.scheduleReconnect()
    }

    this.ws.onerror = () => {
      this.ws?.close()
    }
  }

  private scheduleReconnect() {
    if (this.reconnectTimer) return
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null
      if (this.handler) {
        this.openSocket()
      }
    }, 3000)
  }

  subscribe(instanceId: string, watchSessionId: string) {
    this.send({
      action: InteractionCommand.CONSOLE_SUBSCRIBE,
      instanceId,
      watchSessionId,
    })
  }

  unsubscribe(watchSessionId: string) {
    this.send({ action: InteractionCommand.CONSOLE_UNSUBSCRIBE, watchSessionId })
  }

  private send(payload: Record<string, string>) {
    if (this.ws?.readyState === WebSocket.OPEN) {
      this.ws.send(JSON.stringify(payload))
    } else if (this.ws) {
      this.ws.addEventListener('open', () => this.ws?.send(JSON.stringify(payload)), { once: true })
    }
  }

  close() {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
      this.reconnectTimer = null
    }
    this.handler = null
    this.ws?.close()
    this.ws = null
  }
}
