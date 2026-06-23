<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { invokeCapability } from '@/api'

const props = defineProps<{
  instanceId: string
}>()

interface MonitorRow {
  className: string
  methodName: string
  total: number
  success: number
  failed: number
  avgCostMs: number
  minCostMs: number
  maxCostMs: number
}

const classPattern = ref('com.jprobe.*')
const methodPattern = ref('*')
const sessionId = ref<string | null>(null)
const monitoring = ref(false)
const loading = ref(false)
const rows = ref<MonitorRow[]>([])
let timer: ReturnType<typeof setInterval> | null = null

async function startMonitor() {
  loading.value = true
  try {
    const res = await invokeCapability<{ sessionId: string }>(props.instanceId, 'method.monitor', {
      action: 'start',
      classPattern: classPattern.value,
      methodPattern: methodPattern.value,
    })
    if (res.status !== 'ok' || !res.data?.sessionId) {
      throw new Error(res.errorMessage ?? 'method.monitor start failed')
    }
    sessionId.value = res.data.sessionId
    monitoring.value = true
    rows.value = []
    startPolling()
    message.success('Monitor 已启动')
  } catch (e) {
    message.error(e instanceof Error ? e.message : '启动失败')
  } finally {
    loading.value = false
  }
}

async function pollMonitor() {
  if (!sessionId.value) return
  const res = await invokeCapability<{ rows: MonitorRow[] }>(props.instanceId, 'method.monitor', {
    action: 'poll',
    sessionId: sessionId.value,
    reset: true,
  })
  if (res.status === 'ok' && res.data?.rows) {
    rows.value = res.data.rows.filter((row) => row.total > 0)
  }
}

function startPolling() {
  stopPolling()
  pollMonitor()
  timer = setInterval(() => {
    pollMonitor().catch(() => undefined)
  }, 5000)
}

function stopPolling() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

async function stopMonitor() {
  if (!sessionId.value) return
  loading.value = true
  try {
    stopPolling()
    await invokeCapability(props.instanceId, 'method.monitor', {
      action: 'stop',
      sessionId: sessionId.value,
    })
    monitoring.value = false
    message.success('Monitor 已停止')
  } catch (e) {
    message.error(e instanceof Error ? e.message : '停止失败')
  } finally {
    loading.value = false
  }
}

onBeforeUnmount(() => {
  stopPolling()
})

onMounted(() => {
  if (monitoring.value) {
    startPolling()
  }
})

const columns = [
  { title: '类', dataIndex: 'className', key: 'className', ellipsis: true },
  { title: '方法', dataIndex: 'methodName', key: 'methodName', width: 140 },
  { title: '调用', dataIndex: 'total', key: 'total', width: 80 },
  { title: '成功', dataIndex: 'success', key: 'success', width: 80 },
  { title: '失败', dataIndex: 'failed', key: 'failed', width: 80 },
  { title: '平均(ms)', key: 'avgCostMs', width: 100 },
  { title: '最大(ms)', dataIndex: 'maxCostMs', key: 'maxCostMs', width: 100 },
]
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      type="info"
      show-icon
      message="method.monitor"
      description="统计指定类/方法的调用次数与耗时（对标 Arthas monitor），每 5 秒刷新。"
    />

    <a-card title="Monitor 配置" size="small">
      <a-space wrap>
        <a-input
          v-model:value="classPattern"
          placeholder="类匹配，如 com.example.*"
          style="width: 280px"
          :disabled="monitoring"
        />
        <a-input
          v-model:value="methodPattern"
          placeholder="方法匹配，如 *"
          style="width: 160px"
          :disabled="monitoring"
        />
        <a-button type="primary" :loading="loading" :disabled="monitoring" @click="startMonitor">
          启动
        </a-button>
        <a-button danger :loading="loading" :disabled="!monitoring" @click="stopMonitor">
          停止
        </a-button>
      </a-space>
    </a-card>

    <a-card title="统计结果（5s 窗口）" size="small" :loading="loading && rows.length === 0">
      <a-table
        row-key="rowKey"
        size="small"
        :columns="columns"
        :data-source="rows.map((r) => ({ ...r, rowKey: `${r.className}#${r.methodName}` }))"
        :pagination="{ pageSize: 20 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'avgCostMs'">
            {{ (record as MonitorRow).avgCostMs.toFixed(2) }}
          </template>
        </template>
      </a-table>
    </a-card>
  </a-space>
</template>
