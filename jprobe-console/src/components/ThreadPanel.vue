<script setup lang="ts">
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import { invokeCapability } from '@/api'

const props = defineProps<{
  instanceId: string
}>()

interface ThreadInfo {
  id: number
  name: string
  state: string
  blockedCount: number
  waitedCount: number
  lockName?: string | null
  lockOwnerName?: string | null
  cpuTimeNs?: number
  stackTrace?: string[]
}

interface DeadlockResult {
  deadlocked: boolean
  count: number
  threads: ThreadInfo[]
}

const threads = ref<ThreadInfo[]>([])
const topThreads = ref<ThreadInfo[]>([])
const deadlock = ref<DeadlockResult | null>(null)
const stateFilter = ref('')
const loading = ref(false)

async function loadThreads() {
  const params: Record<string, unknown> = { includeStackTrace: false }
  if (stateFilter.value) params.state = stateFilter.value
  const res = await invokeCapability<{ threads: ThreadInfo[] }>(
    props.instanceId,
    'thread.list',
    params,
  )
  if (res.status === 'ok' && res.data) {
    threads.value = res.data.threads
  } else {
    throw new Error(res.errorMessage ?? 'thread.list failed')
  }
}

async function loadDeadlock() {
  const res = await invokeCapability<DeadlockResult>(props.instanceId, 'thread.deadlock')
  if (res.status === 'ok' && res.data) {
    deadlock.value = res.data
  } else {
    throw new Error(res.errorMessage ?? 'thread.deadlock failed')
  }
}

async function loadTopThreads() {
  const res = await invokeCapability<{ threads: ThreadInfo[] }>(
    props.instanceId,
    'thread.top',
    { limit: 5 },
  )
  if (res.status === 'ok' && res.data) {
    topThreads.value = res.data.threads
  } else {
    throw new Error(res.errorMessage ?? 'thread.top failed')
  }
}

async function refresh() {
  loading.value = true
  try {
    await Promise.all([loadThreads(), loadDeadlock(), loadTopThreads()])
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  } finally {
    loading.value = false
  }
}

const currentStack = ref<string[]>([])
const stackLoading = ref(false)

async function loadCurrentStack(threadId?: number) {
  stackLoading.value = true
  try {
    const params: Record<string, unknown> = { maxDepth: 64 }
    if (threadId != null) params.threadId = threadId
    const res = await invokeCapability<{ stackTrace?: string[] }>(
      props.instanceId,
      'stack.current',
      params,
    )
    if (res.status === 'ok' && res.data) {
      currentStack.value = res.data.stackTrace ?? []
    } else {
      throw new Error(res.errorMessage ?? 'stack.current failed')
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载栈失败')
  } finally {
    stackLoading.value = false
  }
}

async function onExpand(expanded: boolean, record: ThreadInfo) {
  if (!expanded || record.stackTrace) return
  try {
    const res = await invokeCapability<{ thread: ThreadInfo }>(
      props.instanceId,
      'thread.stack',
      { threadId: record.id, maxStackDepth: 32 },
    )
    const stack = res.data?.thread.stackTrace
    if (stack) {
      threads.value = threads.value.map((t) =>
        t.id === record.id ? { ...t, stackTrace: stack } : t,
      )
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载栈失败')
  }
}

function formatCpuTime(ns?: number) {
  if (ns == null) return '-'
  return `${(ns / 1_000_000).toFixed(1)} ms`
}

function stateColor(state: string) {
  if (state === 'BLOCKED') return 'error'
  if (state === 'WAITING' || state === 'TIMED_WAITING') return 'warning'
  if (state === 'RUNNABLE') return 'processing'
  return 'default'
}

defineExpose({ refresh })

const threadColumns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 72 },
  { title: '名称', dataIndex: 'name', key: 'name', ellipsis: true },
  { title: '状态', dataIndex: 'state', key: 'state', width: 130 },
  { title: '锁', dataIndex: 'lockName', key: 'lockName', ellipsis: true },
  { title: '锁持有者', dataIndex: 'lockOwnerName', key: 'lockOwnerName', width: 120 },
  { title: '阻塞', dataIndex: 'blockedCount', key: 'blockedCount', width: 72 },
]

const topColumns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 72 },
  { title: '名称', dataIndex: 'name', key: 'name' },
  { title: 'CPU 时间', key: 'cpu', width: 100 },
  { title: '状态', dataIndex: 'state', key: 'state', width: 100 },
]
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      v-if="deadlock?.deadlocked"
      type="error"
      show-icon
      message="检测到死锁"
      :description="`共 ${deadlock.count} 个线程参与死锁，见下方详情`"
    />
    <a-alert v-else-if="deadlock" type="success" show-icon message="当前未检测到死锁" />

    <a-card v-if="deadlock?.deadlocked" title="死锁线程" size="small">
      <div v-for="t in deadlock.threads" :key="t.id" style="margin-bottom: 16px">
        <a-tag color="red">{{ t.name }} (#{{ t.id }})</a-tag>
        <a-tag>{{ t.state }}</a-tag>
        <pre class="stack">{{ (t.stackTrace ?? []).join('\n') }}</pre>
      </div>
    </a-card>

    <a-card title="当前调用栈（stack）" size="small">
      <a-space style="margin-bottom: 12px">
        <a-button :loading="stackLoading" @click="loadCurrentStack()">刷新当前线程栈</a-button>
      </a-space>
      <pre class="stack">{{ currentStack.length ? currentStack.join('\n') : '点击按钮获取 Probe 侧当前线程栈' }}</pre>
    </a-card>

    <a-card title="CPU 热点线程 Top 5" size="small">
      <a-table
        row-key="id"
        size="small"
        :loading="loading"
        :data-source="topThreads"
        :columns="topColumns"
        :pagination="false"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'cpu'">
            {{ formatCpuTime(record.cpuTimeNs) }}
          </template>
        </template>
      </a-table>
    </a-card>

    <a-card title="线程列表" size="small">
      <a-space style="margin-bottom: 12px">
        <a-select
          v-model:value="stateFilter"
          allow-clear
          placeholder="按状态筛选"
          style="width: 160px"
          :options="[
            { value: 'BLOCKED', label: 'BLOCKED' },
            { value: 'WAITING', label: 'WAITING' },
            { value: 'RUNNABLE', label: 'RUNNABLE' },
          ]"
        />
        <a-button :loading="loading" @click="refresh">刷新</a-button>
      </a-space>
      <a-table
        row-key="id"
        size="small"
        :loading="loading"
        :data-source="threads"
        :columns="threadColumns"
        :pagination="{ pageSize: 20 }"
        @expand="onExpand"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'state'">
            <a-tag :color="stateColor(record.state)">{{ record.state }}</a-tag>
          </template>
        </template>
        <template #expandedRowRender="{ record }">
          <pre class="stack">{{ (record.stackTrace ?? []).join('\n') || '展开加载栈...' }}</pre>
        </template>
      </a-table>
    </a-card>
  </a-space>
</template>

<style scoped>
.stack {
  margin: 8px 0 0;
  font-size: 12px;
  white-space: pre-wrap;
  background: #fafafa;
  padding: 8px;
  border-radius: 4px;
}
</style>
