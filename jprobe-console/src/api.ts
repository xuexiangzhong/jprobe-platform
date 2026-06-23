import { apiUrl } from '@/apiBase'
import { http } from '@/utils/http'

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

export interface AgentSummary {
  agentId: string
  hostname?: string
  ip?: string
  os?: string
  agentVersion?: string
  instanceCount: number
  attachedCount: number
}

/** @deprecated 列表页请使用 AgentSummary + fetchAgentInstances */
export interface AgentInfo extends AgentSummary {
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

export { apiBaseUrl, apiUrl, consoleWsUrl, wsBaseUrl } from '@/apiBase'

function apiToken(): string {
  return import.meta.env.VITE_JPROBE_TOKEN ?? ''
}

export async function fetchInstances(): Promise<InstanceInfo[]> {
  const { data } = await http.get<{ instances: InstanceInfo[] }>('/api/v1/instances')
  return data.instances ?? []
}

export async function fetchAgentSummaries(): Promise<AgentSummary[]> {
  const { data } = await http.get<{ agents: AgentSummary[] }>('/api/v1/agents')
  return data.agents ?? []
}

export async function fetchAgentInstances(agentId: string): Promise<InstanceInfo[]> {
  const { data } = await http.get<{ instances: InstanceInfo[] }>(
    `/api/v1/agents/${encodeURIComponent(agentId)}/instances`,
  )
  return data.instances ?? []
}

/** @deprecated 请使用 fetchAgentSummaries */
export async function fetchAgents(): Promise<AgentInfo[]> {
  return fetchAgentSummaries() as Promise<AgentInfo[]>
}

export async function fetchAuditLogs(limit = 100): Promise<AuditLogEntry[]> {
  const { data } = await http.get<{ logs: AuditLogEntry[] }>('/api/v1/audit/logs', {
    params: { limit },
  })
  return data.logs ?? []
}

export async function invokeCapability<T>(
  instanceId: string,
  capabilityId: string,
  params?: Record<string, unknown>,
  timeoutMs = 30_000,
): Promise<CapabilityResponse<T>> {
  const { data } = await http.post<CapabilityResponse<T>>(
    `/api/v1/instances/${instanceId}/capabilities/${capabilityId}/invoke`,
    { params: params ?? {}, timeoutMs },
    { timeout: timeoutMs + 5_000 },
  )
  return data
}

export function wsTokenQuery(): string {
  const token = apiToken()
  return token ? `?token=${encodeURIComponent(token)}` : ''
}

export function heapDumpDownloadUrl(instanceId: string, dumpId: string): string {
  return `${apiUrl(`/api/v1/instances/${encodeURIComponent(instanceId)}/dumps/${encodeURIComponent(dumpId)}`)}${wsTokenQuery()}`
}

export async function downloadHeapDumpFile(instanceId: string, dumpId: string, fileName: string) {
  const res = await http.get(heapDumpDownloadUrl(instanceId, dumpId), {
    responseType: 'blob',
    baseURL: '',
  })
  const blob = res.data as Blob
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
