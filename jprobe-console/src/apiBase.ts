function trimTrailingSlash(url: string): string {
  return url.replace(/\/+$/, '')
}

/**
 * jprobe-server HTTP 根地址，默认 http://localhost:9092。
 * 通过环境变量 VITE_JPROBE_API_BASE_URL 配置，例如 http://127.0.0.1:9092
 */
export function apiBaseUrl(): string {
  const configured = import.meta.env.VITE_JPROBE_API_BASE_URL?.trim()
  if (configured) {
    return trimTrailingSlash(configured)
  }
  const port = import.meta.env.VITE_JPROBE_SERVER_PORT || '9092'
  return `http://localhost:${port}`
}

export function apiUrl(path: string): string {
  const normalized = path.startsWith('/') ? path : `/${path}`
  return `${apiBaseUrl()}${normalized}`
}

export function wsBaseUrl(): string {
  const base = apiBaseUrl()
  if (base.startsWith('https://')) {
    return `wss://${base.slice('https://'.length)}`
  }
  if (base.startsWith('http://')) {
    return `ws://${base.slice('http://'.length)}`
  }
  return base.replace(/^http/, 'ws')
}

export function consoleWsUrl(): string {
  return `${wsBaseUrl()}/ws/console`
}
