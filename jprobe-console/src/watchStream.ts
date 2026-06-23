import { wsTokenQuery } from '@/api'

export type WatchStreamMessage =
  | { type: 'connected'; consoleSessionId: string }
  | { type: 'subscribed'; watchSessionId: string }
  | { type: 'unsubscribed'; watchSessionId: string }
  | { type: 'watch.event'; watchSessionId: string; event: WatchEventPayload }
  | { type: 'watch.complete'; watchSessionId: string }
  | { type: 'pong' }
  | { type: 'error'; message: string }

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
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const url = `${protocol}//${window.location.host}/ws/console${wsTokenQuery()}`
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
    this.send({ action: 'subscribe', instanceId, watchSessionId })
  }

  unsubscribe(watchSessionId: string) {
    this.send({ action: 'unsubscribe', watchSessionId })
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
