<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { invokeCapability } from '@/api'

const props = defineProps<{
  instanceId: string
  active: boolean
}>()

interface DashboardSnapshot {
  timestamp: number
  cpu: {
    processLoad: number
    systemLoad: number
    systemLoadAverage: number
    availableProcessors: number
  }
  memory: {
    heapUsed: number
    heapMax: number
    nonHeapUsed: number
  }
  threads: {
    count: number
    deadlockedCount: number
  }
}

const latest = ref<DashboardSnapshot | null>(null)
const history = ref<DashboardSnapshot[]>([])
const polling = ref(false)
const chartRef = ref<HTMLElement>()
let chart: echarts.ECharts | null = null
let timer: ReturnType<typeof setInterval> | null = null

const processCpuPercent = computed(() => formatPercent(latest.value?.cpu.processLoad))
const systemCpuPercent = computed(() => formatPercent(latest.value?.cpu.systemLoad))
const heapUsed = computed(() => formatMb(latest.value?.memory.heapUsed))
const threadCount = computed(() => latest.value?.threads.count ?? '-')
const deadlockedCount = computed(() => latest.value?.threads.deadlockedCount ?? 0)

function formatPercent(v?: number) {
  if (v == null || v < 0) return 'N/A'
  return `${(v * 100).toFixed(1)}%`
}

function formatMb(bytes?: number) {
  if (bytes == null || bytes < 0) return 'N/A'
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function formatTime(ts: number) {
  return new Date(ts).toLocaleTimeString()
}

async function fetchSnapshot() {
  const res = await invokeCapability<DashboardSnapshot>(props.instanceId, 'dashboard.snapshot')
  if (res.status !== 'ok' || !res.data) {
    throw new Error(res.errorMessage ?? 'dashboard.snapshot failed')
  }
  latest.value = res.data
  history.value = [...history.value, res.data].slice(-30)
  updateChart()
}

async function refresh() {
  polling.value = true
  try {
    await fetchSnapshot()
  } finally {
    polling.value = false
  }
}

function updateChart() {
  if (!chart || history.value.length === 0) return
  const labels = history.value.map((s) => formatTime(s.timestamp))
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['进程 CPU', '堆内存 MB', '线程数'] },
    grid: { left: 48, right: 24, top: 40, bottom: 32 },
    xAxis: { type: 'category', data: labels },
    yAxis: [
      { type: 'value', name: 'CPU %', max: 100 },
      { type: 'value', name: '堆 MB / 线程' },
    ],
    series: [
      {
        name: '进程 CPU',
        type: 'line',
        smooth: true,
        data: history.value.map((s) =>
          s.cpu.processLoad >= 0 ? +(s.cpu.processLoad * 100).toFixed(1) : null,
        ),
      },
      {
        name: '堆内存 MB',
        type: 'line',
        smooth: true,
        yAxisIndex: 1,
        data: history.value.map((s) => +(s.memory.heapUsed / 1024 / 1024).toFixed(1)),
      },
      {
        name: '线程数',
        type: 'line',
        smooth: true,
        yAxisIndex: 1,
        data: history.value.map((s) => s.threads.count),
      },
    ],
  })
}

function startPolling() {
  stopPolling()
  refresh()
  timer = setInterval(refresh, 5000)
}

function stopPolling() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

watch(
  () => [props.instanceId, props.active],
  () => {
    history.value = []
    latest.value = null
    if (props.active) {
      startPolling()
    } else {
      stopPolling()
    }
  },
)

onMounted(() => {
  if (chartRef.value) {
    chart = echarts.init(chartRef.value)
  }
  if (props.active) {
    startPolling()
  }
})

onBeforeUnmount(() => {
  stopPolling()
  chart?.dispose()
})
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      v-if="deadlockedCount > 0"
      type="error"
      show-icon
      :message="`检测到 ${deadlockedCount} 个死锁线程，请切换到「线程」Tab 查看详情`"
    />

    <a-row :gutter="16">
      <a-col :span="6">
        <a-statistic title="进程 CPU" :value="processCpuPercent" />
      </a-col>
      <a-col :span="6">
        <a-statistic title="系统 CPU" :value="systemCpuPercent" />
      </a-col>
      <a-col :span="6">
        <a-statistic title="堆内存 Used" :value="heapUsed" />
      </a-col>
      <a-col :span="6">
        <a-statistic title="线程数" :value="threadCount" />
      </a-col>
    </a-row>

    <a-card title="实时趋势（5s 刷新）" :loading="polling && !latest">
      <div ref="chartRef" style="height: 320px; width: 100%" />
    </a-card>
  </a-space>
</template>
