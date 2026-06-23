<script setup lang="ts">
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import { invokeCapability, downloadBase64File, downloadHeapDumpFile } from '@/api'

const props = defineProps<{
  instanceId: string
}>()

interface HeapDumpInfo {
  dumpId: string
  fileName: string
  path: string
  sizeBytes: number
  live: boolean
  downloadable: boolean
  createdAt: string
}

interface HistoEntry {
  rank: number
  instances: number
  bytes: number
  className: string
}

interface MemoryInfo {
  heap: { used: number; max: number }
  nonHeap: { used: number; committed: number }
  pools: { name: string; type: string; usage: { used: number; committed: number; max: number } }[]
}

const memoryInfo = ref<MemoryInfo | null>(null)
const histoEntries = ref<HistoEntry[]>([])
const histoSupported = ref(true)
const histoMessage = ref('')
const loading = ref(false)
const dumpLoading = ref(false)
const lastDump = ref<HeapDumpInfo | null>(null)

function formatBytes(bytes: number) {
  if (bytes < 0) return 'N/A'
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

async function refresh() {
  loading.value = true
  try {
    const [memRes, histoRes] = await Promise.all([
      invokeCapability<MemoryInfo>(props.instanceId, 'memory.info'),
      invokeCapability<{ entries: HistoEntry[]; supported: boolean; message?: string }>(
        props.instanceId,
        'memory.histo',
        { limit: 50 },
      ),
    ])
    if (memRes.status === 'ok' && memRes.data) {
      memoryInfo.value = memRes.data
    }
    if (histoRes.status === 'ok' && histoRes.data) {
      histoEntries.value = histoRes.data.entries
      histoSupported.value = histoRes.data.supported !== false
      histoMessage.value = histoRes.data.message ?? ''
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  } finally {
    loading.value = false
  }
}

async function createHeapDump() {
  dumpLoading.value = true
  try {
    const res = await invokeCapability<HeapDumpInfo>(
      props.instanceId,
      'dump.heap',
      { live: true },
      300_000,
    )
    if (res.status === 'ok' && res.data) {
      lastDump.value = res.data
      message.success(`Heap Dump 已生成 (${formatBytes(res.data.sizeBytes)})`)
    } else {
      throw new Error(res.errorMessage ?? 'dump.heap failed')
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '生成失败')
  } finally {
    dumpLoading.value = false
  }
}

async function downloadHeapDump() {
  if (!lastDump.value) return
  dumpLoading.value = true
  try {
    if (lastDump.value.sizeBytes <= 32 * 1024 * 1024) {
      const res = await invokeCapability<{
        supported: boolean
        contentBase64?: string
        fileName?: string
        message?: string
      }>(
        props.instanceId,
        'dump.heap.download',
        { dumpId: lastDump.value.dumpId },
        300_000,
      )
      if (res.status === 'ok' && res.data?.supported && res.data.contentBase64) {
        downloadBase64File(res.data.contentBase64, res.data.fileName ?? 'heap.hprof')
        message.success('下载已开始')
        return
      }
    }
    await downloadHeapDumpFile(
      props.instanceId,
      lastDump.value.dumpId,
      lastDump.value.fileName ?? 'heap.hprof',
    )
    message.success('下载已开始')
  } catch (e) {
    message.error(e instanceof Error ? e.message : '下载失败')
  } finally {
    dumpLoading.value = false
  }
}

defineExpose({ refresh })

const poolColumns = [
  { title: '名称', dataIndex: 'name', key: 'name' },
  { title: '类型', dataIndex: 'type', key: 'type', width: 100 },
  { title: 'Used', key: 'used', width: 100 },
  { title: 'Max', key: 'max', width: 100 },
]

const histoColumns = [
  { title: '#', dataIndex: 'rank', key: 'rank', width: 56 },
  { title: '实例数', dataIndex: 'instances', key: 'instances', width: 100 },
  { title: '字节', key: 'bytes', width: 120 },
  { title: '类名', dataIndex: 'className', key: 'className', ellipsis: true },
]
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-card title="内存池" :loading="loading && !memoryInfo" size="small">
      <template v-if="memoryInfo">
        <a-descriptions bordered :column="2" size="small" style="margin-bottom: 12px">
          <a-descriptions-item label="堆 Used">
            {{ formatBytes(memoryInfo.heap.used) }}
          </a-descriptions-item>
          <a-descriptions-item label="堆 Max">
            {{ formatBytes(memoryInfo.heap.max) }}
          </a-descriptions-item>
        </a-descriptions>
        <a-table
          row-key="name"
          size="small"
          :data-source="memoryInfo.pools"
          :columns="poolColumns"
          :pagination="false"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'used'">
              {{ formatBytes(record.usage.used) }}
            </template>
            <template v-else-if="column.key === 'max'">
              {{ formatBytes(record.usage.max) }}
            </template>
          </template>
        </a-table>
      </template>
    </a-card>

    <a-card title="Heap Dump（OOM 取证）" size="small">
      <a-space direction="vertical" style="width: 100%">
        <a-space wrap>
          <a-button type="primary" :loading="dumpLoading" @click="createHeapDump">
            生成 Heap Dump
          </a-button>
          <a-button :disabled="!lastDump" :loading="dumpLoading" @click="downloadHeapDump">
            下载
          </a-button>
        </a-space>
        <a-descriptions v-if="lastDump" bordered :column="1" size="small">
          <a-descriptions-item label="Dump ID">{{ lastDump.dumpId }}</a-descriptions-item>
          <a-descriptions-item label="大小">{{ formatBytes(lastDump.sizeBytes) }}</a-descriptions-item>
          <a-descriptions-item label="路径">{{ lastDump.path }}</a-descriptions-item>
        </a-descriptions>
        <a-typography-text type="secondary">
          小文件（≤32MB）走内联下载；大文件通过流式 API 分块下载。主机路径：{{ lastDump?.path ?? '-' }}
        </a-typography-text>
      </a-space>
    </a-card>

    <a-card title="对象直方图 Top 50" :loading="loading" size="small">
      <a-alert
        v-if="!histoSupported"
        type="warning"
        show-icon
        :message="histoMessage || '当前 JVM 不支持 gcClassHistogram'"
        style="margin-bottom: 12px"
      />
      <a-table
        row-key="rank"
        size="small"
        :data-source="histoEntries"
        :columns="histoColumns"
        :pagination="{ pageSize: 25 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'bytes'">
            {{ formatBytes(record.bytes) }}
          </template>
        </template>
      </a-table>
    </a-card>
  </a-space>
</template>
