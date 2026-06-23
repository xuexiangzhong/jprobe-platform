export interface InstanceInfo {
  instanceId: string
  pid: number
  mainClass: string
  jvmVersion: string
  startTime: number
  probeVersion: string
  status: string
  appName?: string
  jpsName?: string
  statusMessage?: string
  hostname?: string
  agentId?: string
}

export interface AgentInfo {
  agentId: string
  hostname?: string
  ip?: string
  os?: string
  agentVersion?: string
  instanceCount: number
  attachedCount: number
  instances: InstanceInfo[]
}

export interface CapabilityResponse<T = unknown> {
  capabilityId: string
  status: string
  data?: T
  errorCode?: string
  errorMessage?: string
}

export interface AuditLogEntry {
  id: number
  instanceId: string
  capabilityId: string
  operator: string
  status: string
  createdAt: string
}

function apiToken(): string {
  return import.meta.env.VITE_JPROBE_TOKEN ?? ''
}

function authHeaders(): Record<string, string> {
  const token = apiToken()
  if (!token) return {}
  return {
    Authorization: `Bearer ${token}`,
    'X-JProbe-Token': token,
  }
}

async function readApiError(res: Response): Promise<string> {
  try {
    const json = await res.json()
    if (typeof json.message === 'string' && json.message) {
      return json.message
    }
    if (typeof json.error === 'string' && json.error) {
      return json.error
    }
  } catch {
    // ignore parse errors
  }
  return `HTTP ${res.status}`
}

export async function fetchInstances(): Promise<InstanceInfo[]> {
  const res = await fetch('/api/v1/instances', { headers: authHeaders() })
  if (!res.ok) {
    throw new Error(await readApiError(res))
  }
  const json = await res.json()
  return json.instances ?? []
}

export async function fetchAgents(): Promise<AgentInfo[]> {
  const res = await fetch('/api/v1/agents', { headers: authHeaders() })
  if (!res.ok) {
    throw new Error(await readApiError(res))
  }
  const json = await res.json()
  return json.agents ?? []
}

export async function fetchAuditLogs(limit = 100): Promise<AuditLogEntry[]> {
  const res = await fetch(`/api/v1/audit/logs?limit=${limit}`, { headers: authHeaders() })
  if (!res.ok) {
    throw new Error(`HTTP ${res.status}`)
  }
  const json = await res.json()
  return json.logs ?? []
}

export async function invokeCapability<T>(
  instanceId: string,
  capabilityId: string,
  params?: Record<string, unknown>,
  timeoutMs = 30_000,
): Promise<CapabilityResponse<T>> {
  const res = await fetch(
    `/api/v1/instances/${instanceId}/capabilities/${capabilityId}/invoke`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...authHeaders(),
      },
      body: JSON.stringify({ params: params ?? {}, timeoutMs }),
    },
  )
  if (!res.ok) {
    const err = await res.json()
    throw new Error(err.message ?? `HTTP ${res.status}`)
  }
  return res.json()
}

export function wsTokenQuery(): string {
  const token = apiToken()
  return token ? `?token=${encodeURIComponent(token)}` : ''
}

export function heapDumpDownloadUrl(instanceId: string, dumpId: string): string {
  return `/api/v1/instances/${encodeURIComponent(instanceId)}/dumps/${encodeURIComponent(dumpId)}${wsTokenQuery()}`
}

export async function downloadHeapDumpFile(instanceId: string, dumpId: string, fileName: string) {
  const res = await fetch(heapDumpDownloadUrl(instanceId, dumpId), { headers: authHeaders() })
  if (!res.ok) {
    throw new Error(await readApiError(res))
  }
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

export function downloadBase64File(base64: string, fileName: string) {
  const binary = atob(base64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i)
  }
  const blob = new Blob([bytes], { type: 'application/octet-stream' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}
