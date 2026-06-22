export interface InstanceInfo {
  instanceId: string
  pid: number
  mainClass: string
  jvmVersion: string
  startTime: number
  probeVersion: string
  status: string
  appName?: string
  hostname?: string
  agentId?: string
}

export interface CapabilityResponse<T = unknown> {
  capabilityId: string
  status: string
  data?: T
  errorCode?: string
  errorMessage?: string
}

export async function fetchInstances(): Promise<InstanceInfo[]> {
  const res = await fetch('/api/v1/instances')
  const json = await res.json()
  return json.instances ?? []
}

export async function invokeCapability<T>(
  instanceId: string,
  capabilityId: string,
  params?: Record<string, unknown>,
): Promise<CapabilityResponse<T>> {
  const res = await fetch(
    `/api/v1/instances/${instanceId}/capabilities/${capabilityId}/invoke`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ params: params ?? {}, timeoutMs: 30000 }),
    },
  )
  if (!res.ok) {
    const err = await res.json()
    throw new Error(err.message ?? `HTTP ${res.status}`)
  }
  return res.json()
}
