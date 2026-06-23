<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { fetchInstances, invokeCapability, type InstanceInfo } from '@/api'

const props = defineProps<{
  instanceId: string
  active: boolean
}>()

const emit = defineEmits<{
  navigate: [tab: string]
}>()

/** 轻量快照：5s 一次，仅 JMX L0 + 无栈线程状态计数 */
const SNAPSHOT_INTERVAL_MS = 5000
/** 热点线程：30s 一次，light 模式仅 Top3 浅栈 */
const TOP_THREADS_INTERVAL_MS = 30_000
/** 死锁检测：60s 一次，避免 findDeadlockedThreads 频繁阻塞 */
const DEADLOCK_INTERVAL_MS = 60_000
/** 快照无 memoryPools 时，回退 memory.info（60s 内最多一次） */
const MEMORY_POOLS_FALLBACK_INTERVAL_MS = 60_000
const HISTORY_MAX = 72

interface MemoryPoolSummary {
  name: string
  type: string
  used: number
  max: number
  committed: number
  usagePercent: number
}

interface DashboardSnapshot {
  timestamp: number
  uptimeMs: number
  cpu: {
    processLoad: number
    systemLoad: number
    systemLoadAverage: number
    availableProcessors: number
  }
  memory: {
    heapUsed: number
    heapMax: number
    heapCommitted: number
    nonHeapUsed: number
    heapUsagePercent: number
  }
  memoryPools: MemoryPoolSummary[]
  threads: {
    count: number
    peak: number
    daemon: number
    deadlockedCount: number
    states: Record<string, number>
  }
  classes: {
    loaded: number
    totalLoaded: number
  }
  gc: Array<{ name: string; collectionCount: number; collectionTimeMs: number }>
}

interface MemoryInfoPool {
  name: string
  type: string
  usage: { used: number; max: number; committed: number }
}

interface TopThread {
  id: number
  name: string
  state: string
  cpuTimeNs: number
  stackTrace?: string[]
}

interface GcDelta {
  name: string
  countDelta: number
  timeDeltaMs: number
  isFullGc: boolean
}

interface HealthAlert {
  level: 'error' | 'warning'
  message: string
  tab?: string
}

const fallbackMemoryPools = ref<MemoryPoolSummary[]>([])
const memoryPoolsSource = ref<'snapshot' | 'memory.info' | 'none'>('none')
const instanceMeta = ref<InstanceInfo | null>(null)
const latest = ref<DashboardSnapshot | null>(null)
const history = ref<DashboardSnapshot[]>([])
const topThreads = ref<TopThread[]>([])
const deadlocked = ref(false)
const deadlockCount = ref(0)
const polling = ref(false)
const snapshotError = ref<string | null>(null)
const metaExpandedKeys = ref<string[]>([])

const uptimeText = computed(() => formatUptime(latest.value?.uptimeMs))
const chartRef = ref<HTMLElement>()
const gcChartRef = ref<HTMLElement>()
let chart: echarts.ECharts | null = null
let gcChart: echarts.ECharts | null = null
let pollTimer: ReturnType<typeof setTimeout> | null = null
let pollStopped = false
let lastTopThreadsAt = 0
let lastDeadlockAt = 0
let lastMemoryPoolsFallbackAt = 0

const probeReady = computed(() => instanceMeta.value?.status === 'attached')

const displayMemoryPools = computed(() => {
  if (latest.value?.memoryPools?.length) return latest.value.memoryPools
  return fallbackMemoryPools.value
})

const heapUsagePercentValue = computed(() =>
  latest.value ? resolveHeapUsagePercent(latest.value.memory) : -1,
)

const heapUsageHint = computed(() => {
  const mem = latest.value?.memory
  if (!mem) return ''
  if (mem.heapMax > 0) return ''
  if (mem.heapCommitted > 0) return '（基于 committed，未设置 -Xmx）'
  return ''
})

const gcDeltas = computed(() => computeGcDeltas(latest.value, history.value))

const oldGenPool = computed(() => findOldGenPool(displayMemoryPools.value))

const blockedCount = computed(() => latest.value?.threads.states?.BLOCKED ?? 0)
const waitingCount = computed(
  () =>
    (latest.value?.threads.states?.WAITING ?? 0) +
    (latest.value?.threads.states?.TIMED_WAITING ?? 0),
)

const healthAlerts = computed((): HealthAlert[] => {
  const alerts: HealthAlert[] = []
  const status = instanceMeta.value?.status

  if (status === 'attach_failed' || status === 'unsupported_jvm') {
    alerts.push({ level: 'error', message: statusLabel(status) })
    return alerts
  }
  if (status === 'discovered') {
    alerts.push({ level: 'warning', message: 'Probe 尚未 Attach，无法采集 JVM 指标' })
    return alerts
  }
  if (!probeReady.value) return alerts
  if (snapshotError.value) {
    alerts.push({ level: 'error', message: `JVM 快照采集失败：${snapshotError.value}` })
    return alerts
  }
  if (!latest.value) return alerts

  const heap = heapUsagePercentValue.value
  if (heap > 0.9) {
    alerts.push({ level: 'error', message: `堆内存使用率 ${formatPercent(heap)}`, tab: 'memory' })
  } else if (heap > 0.8) {
    alerts.push({ level: 'warning', message: `堆内存使用率偏高 ${formatPercent(heap)}`, tab: 'memory' })
  }

  const oldGen = oldGenPool.value
  if (oldGen && oldGen.usagePercent > 0.85) {
    alerts.push({
      level: 'error',
      message: `${oldGen.name} 使用率 ${formatPercent(oldGen.usagePercent)}`,
      tab: 'memory',
    })
  }

  const metaspace = displayMemoryPools.value.find((p) =>
    p.name.toLowerCase().includes('metaspace'),
  )
  if (metaspace && metaspace.usagePercent > 0.85) {
    alerts.push({
      level: 'warning',
      message: `Metaspace 使用率 ${formatPercent(metaspace.usagePercent)}`,
      tab: 'memory',
    })
  }

  const cpu = latest.value.cpu.processLoad
  if (cpu > 0.85) {
    alerts.push({ level: 'warning', message: `进程 CPU ${formatPercent(cpu)}`, tab: 'profiler' })
  }

  const threadCount = latest.value.threads.count
  const threadPeak = latest.value.threads.peak
  if (threadPeak > 0 && threadCount / threadPeak > 0.9) {
    alerts.push({
      level: 'warning',
      message: `线程数 ${threadCount} 接近峰值 ${threadPeak}`,
      tab: 'threads',
    })
  }

  const blocked = blockedCount.value
  if (threadCount > 0 && blocked / threadCount > 0.3) {
    alerts.push({
      level: 'error',
      message: `BLOCKED 线程 ${blocked} 个（占 ${((blocked / threadCount) * 100).toFixed(0)}%）`,
      tab: 'threads',
    })
  } else if (blocked > 10) {
    alerts.push({ level: 'warning', message: `BLOCKED 线程 ${blocked} 个`, tab: 'threads' })
  }

  if (deadlocked.value) {
    alerts.push({
      level: 'error',
      message: `检测到死锁（${deadlockCount.value} 个线程）`,
      tab: 'threads',
    })
  }

  for (const delta of gcDeltas.value) {
    if (delta.isFullGc && delta.countDelta > 0) {
      alerts.push({
        level: delta.countDelta >= 2 ? 'error' : 'warning',
        message: `${delta.name} ${delta.countDelta} 次 / ${delta.timeDeltaMs}ms（近 ${SNAPSHOT_INTERVAL_MS / 1000}s）`,
        tab: 'memory',
      })
    }
  }

  const youngGcBurst = gcDeltas.value
    .filter((d) => !d.isFullGc)
    .reduce((sum, d) => sum + d.countDelta, 0)
  if (youngGcBurst >= 5) {
    alerts.push({
      level: 'warning',
      message: `Young GC 频繁：近 ${SNAPSHOT_INTERVAL_MS / 1000}s 内 ${youngGcBurst} 次`,
      tab: 'memory',
    })
  }

  return alerts
})

const overallStatus = computed(() => {
  if (healthAlerts.value.some((a) => a.level === 'error')) {
    return { level: 'error' as const, text: `${healthAlerts.value.length} 项需关注` }
  }
  if (healthAlerts.value.length > 0) {
    return { level: 'warning' as const, text: `${healthAlerts.value.length} 项提示` }
  }
  if (probeReady.value && latest.value) {
    return { level: 'success' as const, text: 'JVM 指标正常' }
  }
  return { level: 'info' as const, text: '等待数据…' }
})

const systemLoadText = computed(() => {
  const cpu = latest.value?.cpu
  if (!cpu) return 'N/A'
  const avg = cpu.systemLoadAverage
  if (avg >= 0) {
    return `${avg.toFixed(2)} / ${cpu.availableProcessors} 核`
  }
  return formatPercent(cpu.systemLoad)
})

const gcDeltaSummary = computed(() => {
  const deltas = gcDeltas.value
  if (!deltas.length) return 'N/A'
  const young = deltas.filter((d) => !d.isFullGc)
  const full = deltas.filter((d) => d.isFullGc)
  const yCount = young.reduce((s, d) => s + d.countDelta, 0)
  const yTime = young.reduce((s, d) => s + d.timeDeltaMs, 0)
  const fCount = full.reduce((s, d) => s + d.countDelta, 0)
  const fTime = full.reduce((s, d) => s + d.timeDeltaMs, 0)
  return `Y: ${yCount}/${yTime}ms · F: ${fCount}/${fTime}ms`
})

function statusLabel(status: string) {
  switch (status) {
    case 'attached':
      return 'Probe 已接入'
    case 'discovered':
      return '已发现，等待 Attach'
    case 'attach_failed':
      return 'Attach 失败'
    case 'unsupported_jvm':
      return 'JVM 版本不支持'
    default:
      return status
  }
}

function statusColor(status: string) {
  switch (status) {
    case 'attached':
      return 'green'
    case 'discovered':
      return 'blue'
    case 'attach_failed':
      return 'red'
    case 'unsupported_jvm':
      return 'orange'
    default:
      return 'default'
  }
}

function formatPercent(v?: number) {
  if (v == null || Number.isNaN(v) || v < 0) return 'N/A'
  return `${(v * 100).toFixed(1)}%`
}

function resolveHeapUsagePercent(memory: DashboardSnapshot['memory']): number {
  if (memory.heapUsagePercent != null && memory.heapUsagePercent >= 0) {
    return memory.heapUsagePercent
  }
  if (memory.heapMax > 0) {
    return memory.heapUsed / memory.heapMax
  }
  if (memory.heapCommitted > 0) {
    return memory.heapUsed / memory.heapCommitted
  }
  return -1
}

function poolUsagePercent(usage: { used: number; max: number; committed: number }): number {
  if (usage.max > 0) return usage.used / usage.max
  if (usage.committed > 0) return usage.used / usage.committed
  return -1
}

function isCodeCachePool(name: string) {
  const lower = name.toLowerCase()
  return lower.includes('code cache') || lower.includes('codeheap')
}

function formatMb(bytes?: number) {
  if (bytes == null || bytes < 0) return 'N/A'
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function formatUptime(ms?: number) {
  if (ms == null || ms < 0) return 'N/A'
  const sec = Math.floor(ms / 1000)
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = sec % 60
  if (h > 0) return `${h}h ${m}m`
  if (m > 0) return `${m}m ${s}s`
  return `${s}s`
}

function formatTime(ts: number) {
  return new Date(ts).toLocaleTimeString()
}

function findOldGenPool(pools?: MemoryPoolSummary[]) {
  if (!pools?.length) return null
  return (
    pools.find((p) => {
      const n = p.name.toLowerCase()
      return n.includes('old') || n.includes('tenured')
    }) ?? null
  )
}

function isFullGcName(name: string) {
  const lower = name.toLowerCase()
  return (
    lower.includes('old') ||
    lower.includes('marksweep') ||
    lower.includes('full') ||
    lower.includes('mixed')
  )
}

function computeGcDeltas(current: DashboardSnapshot | null, hist: DashboardSnapshot[]): GcDelta[] {
  if (!current || hist.length < 2) return []
  const prev = hist[hist.length - 2]
  const prevMap = new Map(prev.gc.map((g) => [g.name, g]))
  return current.gc.map((g) => {
    const p = prevMap.get(g.name)
    return {
      name: g.name,
      countDelta: p ? Math.max(0, g.collectionCount - p.collectionCount) : 0,
      timeDeltaMs: p ? Math.max(0, g.collectionTimeMs - p.collectionTimeMs) : 0,
      isFullGc: isFullGcName(g.name),
    }
  })
}

function topStackFrame(thread: TopThread) {
  return thread.stackTrace?.[0] ?? '-'
}

async function fetchInstanceMeta() {
  const instances = await fetchInstances()
  instanceMeta.value = instances.find((i) => i.instanceId === props.instanceId) ?? null
}

async function fetchSnapshot() {
  if (!probeReady.value) {
    snapshotError.value = null
    return
  }
  const res = await invokeCapability<DashboardSnapshot>(props.instanceId, 'dashboard.snapshot')
  if (res.status !== 'ok' || !res.data) {
    throw new Error(res.errorMessage ?? 'dashboard.snapshot failed')
  }
  snapshotError.value = null
  const snapshot = normalizeSnapshot(res.data)
  latest.value = snapshot
  if (snapshot.memoryPools.length) {
    memoryPoolsSource.value = 'snapshot'
  }
  history.value = [...history.value, snapshot].slice(-HISTORY_MAX)
  await updateCharts()
  await fetchMemoryPoolsFallbackIfNeeded()
}

function normalizeSnapshot(raw: DashboardSnapshot): DashboardSnapshot {
  const memory = raw.memory ?? {
    heapUsed: 0,
    heapMax: -1,
    heapCommitted: 0,
    nonHeapUsed: 0,
    heapUsagePercent: -1,
  }
  memory.heapUsagePercent = resolveHeapUsagePercent(memory)
  return {
    ...raw,
    memory,
    memoryPools: raw.memoryPools ?? [],
    threads: {
      ...raw.threads,
      states: raw.threads?.states ?? {},
    },
    classes: raw.classes ?? { loaded: 0, totalLoaded: 0 },
    gc: raw.gc ?? [],
  }
}

async function fetchMemoryPoolsFallbackIfNeeded() {
  if (!probeReady.value || latest.value?.memoryPools?.length) {
    if (latest.value?.memoryPools?.length) {
      memoryPoolsSource.value = 'snapshot'
    }
    return
  }
  const now = Date.now()
  if (now - lastMemoryPoolsFallbackAt < MEMORY_POOLS_FALLBACK_INTERVAL_MS) return
  lastMemoryPoolsFallbackAt = now
  try {
    const res = await invokeCapability<{ pools: MemoryInfoPool[] }>(
      props.instanceId,
      'memory.info',
    )
    if (res.status === 'ok' && res.data?.pools?.length) {
      fallbackMemoryPools.value = res.data.pools
        .filter((p) => !isCodeCachePool(p.name))
        .map((p) => ({
          name: p.name,
          type: p.type,
          used: p.usage.used,
          max: p.usage.max,
          committed: p.usage.committed,
          usagePercent: poolUsagePercent(p.usage),
        }))
      memoryPoolsSource.value = 'memory.info'
    }
  } catch {
    memoryPoolsSource.value = 'none'
  }
}

async function fetchTopThreadsIfDue(now: number) {
  if (!probeReady.value || now - lastTopThreadsAt < TOP_THREADS_INTERVAL_MS) return
  lastTopThreadsAt = now
  try {
    const res = await invokeCapability<{ threads: TopThread[] }>(props.instanceId, 'thread.top', {
      limit: 3,
      light: true,
    })
    if (res.status === 'ok' && res.data?.threads) {
      topThreads.value = res.data.threads
    }
  } catch {
    // 非关键路径，静默失败
  }
}

async function fetchDeadlockIfDue(now: number) {
  if (!probeReady.value || now - lastDeadlockAt < DEADLOCK_INTERVAL_MS) return
  lastDeadlockAt = now
  try {
    const res = await invokeCapability<{ deadlocked: boolean; count: number }>(
      props.instanceId,
      'thread.deadlock',
    )
    if (res.status === 'ok' && res.data) {
      deadlocked.value = res.data.deadlocked
      deadlockCount.value = res.data.count ?? 0
    }
  } catch {
    // 非关键路径，静默失败
  }
}

async function refresh() {
  if (polling.value) return
  polling.value = true
  const now = Date.now()
  try {
    await fetchInstanceMeta()
    if (probeReady.value) {
      await fetchSnapshot()
      // 低频诊断能力：串行执行，避免与快照并行加压
      await fetchTopThreadsIfDue(now)
      await fetchDeadlockIfDue(now)
    }
  } catch (e) {
    snapshotError.value = e instanceof Error ? e.message : 'dashboard.snapshot failed'
  } finally {
    polling.value = false
  }
}

async function pollLoop() {
  if (pollStopped) return
  await refresh()
  if (!pollStopped) {
    pollTimer = setTimeout(pollLoop, SNAPSHOT_INTERVAL_MS)
  }
}

function startPolling() {
  stopPolling()
  pollStopped = false
  lastTopThreadsAt = 0
  lastDeadlockAt = 0
  void pollLoop()
}

function stopPolling() {
  pollStopped = true
  if (pollTimer) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

function disposeCharts() {
  chart?.dispose()
  gcChart?.dispose()
  chart = null
  gcChart = null
}

function ensureCharts() {
  if (chartRef.value && !chart) {
    chart = echarts.init(chartRef.value)
  }
  if (gcChartRef.value && !gcChart) {
    gcChart = echarts.init(gcChartRef.value)
  }
}

async function updateCharts() {
  await nextTick()
  ensureCharts()
  updateMainChart()
  updateGcChart()
  chart?.resize()
  gcChart?.resize()
}

function updateMainChart() {
  if (!chart) return
  if (history.value.length === 0) {
    chart.setOption({
      title: {
        text: '等待首次采样…',
        left: 'center',
        top: 'middle',
        textStyle: { color: '#999', fontSize: 13, fontWeight: 'normal' },
      },
      xAxis: { show: false },
      yAxis: { show: false },
      series: [],
    })
    return
  }
  const labels = history.value.map((s) => formatTime(s.timestamp))
  chart.setOption(
    {
      title: { show: false },
      tooltip: { trigger: 'axis' },
      legend: { data: ['进程 CPU %', '堆使用率 %', 'BLOCKED 线程'] },
      grid: { left: 48, right: 48, top: 40, bottom: 32 },
      xAxis: { type: 'category', data: labels },
      yAxis: [
        { type: 'value', name: 'CPU/堆 %', max: 100 },
        { type: 'value', name: 'BLOCKED', minInterval: 1 },
      ],
      series: [
        {
          name: '进程 CPU %',
          type: 'line',
          smooth: true,
          data: history.value.map((s) =>
            s.cpu.processLoad >= 0 ? +(s.cpu.processLoad * 100).toFixed(1) : null,
          ),
        },
        {
          name: '堆使用率 %',
          type: 'line',
          smooth: true,
        data: history.value.map((s) => {
          const pct = resolveHeapUsagePercent(s.memory)
          return pct >= 0 ? +(pct * 100).toFixed(1) : null
        }),
        },
        {
          name: 'BLOCKED 线程',
          type: 'line',
          smooth: true,
          yAxisIndex: 1,
          data: history.value.map((s) => s.threads.states?.BLOCKED ?? 0),
        },
      ],
    },
    { notMerge: false },
  )
}

function updateGcChart() {
  if (!gcChart) return
  if (history.value.length < 2) {
    gcChart.setOption({
      title: {
        text: '等待第二个采样点…',
        left: 'center',
        top: 'middle',
        textStyle: { color: '#999', fontSize: 13, fontWeight: 'normal' },
      },
      xAxis: { show: false },
      yAxis: { show: false },
      series: [],
    })
    return
  }
  const labels = history.value.slice(1).map((s) => formatTime(s.timestamp))
  const gcTimeDeltas: number[] = []
  for (let i = 1; i < history.value.length; i++) {
    const curr = history.value[i]
    const prev = history.value[i - 1]
    let delta = 0
    for (const g of curr.gc) {
      const p = prev.gc.find((x) => x.name === g.name)
      if (p) delta += Math.max(0, g.collectionTimeMs - p.collectionTimeMs)
    }
    gcTimeDeltas.push(delta)
  }
  gcChart.setOption(
    {
      title: { show: false },
      tooltip: { trigger: 'axis' },
      grid: { left: 48, right: 24, top: 24, bottom: 32 },
      xAxis: { type: 'category', data: labels },
      yAxis: { type: 'value', name: 'GC 耗时 ms/周期', min: 0 },
      series: [
        {
          name: 'GC 耗时增量',
          type: 'bar',
          data: gcTimeDeltas,
          itemStyle: { color: '#faad14' },
        },
      ],
    },
    { notMerge: false },
  )
}

function onNavigate(tab: string) {
  emit('navigate', tab)
}

watch(
  () => probeReady.value,
  async (ready) => {
    if (!ready) return
    await nextTick()
    ensureCharts()
    await updateCharts()
  },
)

watch(
  () => [props.instanceId, props.active],
  () => {
    history.value = []
    latest.value = null
    instanceMeta.value = null
    topThreads.value = []
    deadlocked.value = false
    deadlockCount.value = 0
    fallbackMemoryPools.value = []
    memoryPoolsSource.value = 'none'
    lastMemoryPoolsFallbackAt = 0
    snapshotError.value = null
    disposeCharts()
    if (props.active) {
      startPolling()
    } else {
      stopPolling()
    }
  },
)

onMounted(async () => {
  await nextTick()
  ensureCharts()
  if (props.active) startPolling()
})

onBeforeUnmount(() => {
  stopPolling()
  disposeCharts()
})

defineExpose({ refresh })
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      :type="overallStatus.level === 'info' ? 'info' : overallStatus.level"
      show-icon
      :message="`综合状态：${overallStatus.text}`"
      :description="instanceMeta?.statusMessage ?? snapshotError ?? undefined"
    />

    <a-card v-if="healthAlerts.length" size="small" title="健康告警">
      <a-list size="small" :data-source="healthAlerts">
        <template #renderItem="{ item }">
          <a-list-item>
            <a-space>
              <a-tag :color="item.level === 'error' ? 'red' : 'orange'">
                {{ item.level === 'error' ? '严重' : '警告' }}
              </a-tag>
              <span>{{ item.message }}</span>
              <a-button v-if="item.tab" type="link" size="small" @click="onNavigate(item.tab)">
                去排查 →
              </a-button>
            </a-space>
          </a-list-item>
        </template>
      </a-list>
    </a-card>

    <a-row v-if="probeReady && latest" :gutter="[16, 16]">
      <a-col :xs="24" :sm="12" :md="8" :lg="6">
        <a-card size="small" title="CPU">
          <a-statistic title="进程" :value="formatPercent(latest.cpu.processLoad)" />
          <a-typography-text type="secondary">系统负载 {{ systemLoadText }}</a-typography-text>
        </a-card>
      </a-col>
      <a-col :xs="24" :sm="12" :md="8" :lg="6">
        <a-card size="small" title="堆内存">
          <a-statistic title="使用率" :value="formatPercent(heapUsagePercentValue)" />
          <a-typography-text type="secondary">
            {{ formatMb(latest.memory.heapUsed) }} /
            {{ latest.memory.heapMax > 0 ? formatMb(latest.memory.heapMax) : formatMb(latest.memory.heapCommitted) + ' committed' }}
            {{ heapUsageHint }}
          </a-typography-text>
          <div v-if="oldGenPool" style="margin-top: 4px">
            <a-typography-text
              :type="oldGenPool.usagePercent > 0.85 ? 'danger' : 'secondary'"
              style="font-size: 12px"
            >
              {{ oldGenPool.name }} {{ formatPercent(oldGenPool.usagePercent) }}
            </a-typography-text>
          </div>
        </a-card>
      </a-col>
      <a-col :xs="24" :sm="12" :md="8" :lg="6">
        <a-card size="small" title="线程">
          <a-statistic
            title="总数 / Peak"
            :value="`${latest.threads.count} / ${latest.threads.peak}`"
          />
          <a-typography-text type="secondary">
            R:{{ latest.threads.states?.RUNNABLE ?? 0 }}
            B:{{ blockedCount }}
            W:{{ waitingCount }}
          </a-typography-text>
        </a-card>
      </a-col>
      <a-col :xs="24" :sm="12" :md="8" :lg="6">
        <a-card size="small" title="GC（近 5s Δ）">
          <a-statistic title="Young / Full" :value="gcDeltaSummary" />
          <a-typography-text type="secondary">
            非堆 {{ formatMb(latest.memory.nonHeapUsed) }} · 类
            {{ latest.classes?.loaded ?? '-' }}
          </a-typography-text>
        </a-card>
      </a-col>
    </a-row>

    <a-row v-if="probeReady" :gutter="16">
      <a-col :span="16">
        <a-card title="JVM 趋势（5s · 轻量快照）" size="small" :body-style="{ padding: '12px' }">
          <div ref="chartRef" style="height: 280px; width: 100%" />
        </a-card>
      </a-col>
      <a-col :span="8">
        <a-card title="GC 耗时增量" size="small" :body-style="{ padding: '12px' }">
          <div ref="gcChartRef" style="height: 280px; width: 100%" />
        </a-card>
      </a-col>
    </a-row>

    <a-row v-if="probeReady && latest" :gutter="16">
      <a-col :span="12">
        <a-card title="热点线程 Top 3（30s 刷新 · 浅栈）" size="small">
          <a-list v-if="topThreads.length" size="small" :data-source="topThreads">
            <template #renderItem="{ item, index }">
              <a-list-item>
                <a-list-item-meta
                  :title="`${index + 1}. ${item.name} [${item.state}]`"
                  :description="topStackFrame(item)"
                />
              </a-list-item>
            </template>
          </a-list>
          <a-typography-text v-else type="secondary">等待首次采集…</a-typography-text>
        </a-card>
      </a-col>
      <a-col :span="12">
        <a-card title="内存池摘要" size="small">
          <template #extra>
            <a-typography-text v-if="memoryPoolsSource === 'memory.info'" type="secondary" style="font-size: 12px">
              来自 memory.info
            </a-typography-text>
          </template>
          <a-list v-if="displayMemoryPools.length" size="small" :data-source="displayMemoryPools">
            <template #renderItem="{ item }">
              <a-list-item>
                <a-space>
                  <span>{{ item.name }}</span>
                  <a-tag>{{ formatPercent(item.usagePercent) }}</a-tag>
                  <a-typography-text type="secondary">{{ formatMb(item.used) }}</a-typography-text>
                </a-space>
              </a-list-item>
            </template>
          </a-list>
          <a-typography-text v-else type="secondary">
            暂无内存池数据，正在尝试通过 memory.info 拉取…
          </a-typography-text>
        </a-card>
      </a-col>
    </a-row>

    <a-collapse v-model:active-key="metaExpandedKeys">
      <a-collapse-panel key="meta" header="实例元数据（Host Agent 上报）">
        <a-descriptions v-if="instanceMeta" bordered :column="2" size="small">
          <a-descriptions-item label="Probe 状态">
            <a-tag :color="statusColor(instanceMeta.status)">
              {{ statusLabel(instanceMeta.status) }}
            </a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="应用名">{{ instanceMeta.appName ?? '-' }}</a-descriptions-item>
          <a-descriptions-item label="PID">{{ instanceMeta.pid }}</a-descriptions-item>
          <a-descriptions-item label="JVM">{{ instanceMeta.jvmVersion }}</a-descriptions-item>
          <a-descriptions-item label="Probe 版本">{{ instanceMeta.probeVersion ?? '-' }}</a-descriptions-item>
          <a-descriptions-item label="Host Agent">{{ instanceMeta.agentId ?? '-' }}</a-descriptions-item>
          <a-descriptions-item label="主机">{{ instanceMeta.hostname ?? '-' }}</a-descriptions-item>
          <a-descriptions-item label="运行时长">{{ uptimeText }}</a-descriptions-item>
          <a-descriptions-item label="主类 / 命令" :span="2">
            {{ instanceMeta.mainClass }}
          </a-descriptions-item>
        </a-descriptions>
        <a-typography-text v-else type="secondary">加载实例元数据中…</a-typography-text>
      </a-collapse-panel>
    </a-collapse>

    <a-typography-text v-if="!probeReady && instanceMeta" type="secondary">
      Probe 未接入时无法采集 JVM 指标。请检查 Host Agent 日志或实例列表中的 Attach 状态。
    </a-typography-text>

    <a-typography-text type="secondary" style="font-size: 12px">
      采集策略：快照 5s（JMX L0）· 热点线程 30s（Top3 浅栈）· 死锁 60s · 离开页面自动停止
    </a-typography-text>
  </a-space>
</template>
