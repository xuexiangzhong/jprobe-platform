<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { invokeCapability } from '@/api'

const props = defineProps<{
  instanceId: string
}>()

interface ProfilerStatus {
  running: boolean
  engine: string
  event: string
  durationMs: number
  asyncProfilerAvailable: boolean
}

interface ProfilerResult {
  running: boolean
  engine: string
  format: string
  durationMs: number
  data: string
}

const status = ref<ProfilerStatus | null>(null)
const result = ref<ProfilerResult | null>(null)
const event = ref('cpu')
const format = ref('collapsed')
const loading = ref(false)

async function refreshStatus() {
  const res = await invokeCapability<ProfilerStatus>(props.instanceId, 'profiler.status')
  if (res.status === 'ok' && res.data) {
    status.value = res.data
  }
}

async function startProfiler() {
  loading.value = true
  result.value = null
  try {
    const res = await invokeCapability<ProfilerStatus>(
      props.instanceId,
      'profiler.start',
      { event: event.value, interval: '10ms' },
    )
    if (res.status === 'ok' && res.data) {
      status.value = res.data
      message.success(`采样已开始（${res.data.engine}）`)
    } else {
      throw new Error(res.errorMessage ?? 'profiler.start failed')
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '启动失败')
  } finally {
    loading.value = false
  }
}

async function stopProfiler() {
  loading.value = true
  try {
    const res = await invokeCapability<ProfilerResult>(
      props.instanceId,
      'profiler.stop',
      { format: format.value },
      120_000,
    )
    if (res.status === 'ok' && res.data) {
      result.value = res.data
      status.value = { ...res.data, running: false, asyncProfilerAvailable: status.value?.asyncProfilerAvailable ?? false, event: event.value }
      message.success(`采样完成，耗时 ${(res.data.durationMs / 1000).toFixed(1)}s`)
    } else {
      throw new Error(res.errorMessage ?? 'profiler.stop failed')
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '停止失败')
  } finally {
    loading.value = false
    await refreshStatus()
  }
}

function parseTopStacks(data: string, limit = 20) {
  return data
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
    .slice(0, limit)
    .map((line) => {
      const space = line.lastIndexOf(' ')
      if (space <= 0) return { stack: line, samples: 0 }
      return {
        stack: line.substring(0, space),
        samples: Number(line.substring(space + 1)) || 0,
      }
    })
}

onMounted(refreshStatus)

defineExpose({ refreshStatus })
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      type="info"
      show-icon
      message="CPU 火焰图 / 热点方法采样"
      description="优先使用 async-profiler；不可用时自动降级为 ThreadMXBean 栈采样。"
    />

    <a-descriptions v-if="status" bordered :column="2" size="small">
      <a-descriptions-item label="状态">
        <a-tag :color="status.running ? 'processing' : 'default'">
          {{ status.running ? '采样中' : '空闲' }}
        </a-tag>
      </a-descriptions-item>
      <a-descriptions-item label="引擎">{{ status.engine }}</a-descriptions-item>
      <a-descriptions-item label="事件">{{ status.event }}</a-descriptions-item>
      <a-descriptions-item label="已运行">
        {{ status.running ? `${(status.durationMs / 1000).toFixed(1)}s` : '-' }}
      </a-descriptions-item>
      <a-descriptions-item label="async-profiler" :span="2">
        {{ status.asyncProfilerAvailable ? '可用' : '不可用（将使用栈采样）' }}
      </a-descriptions-item>
    </a-descriptions>

    <a-card title="控制" size="small">
      <a-space wrap>
        <a-select v-model:value="event" style="width: 120px" :disabled="status?.running">
          <a-select-option value="cpu">cpu</a-select-option>
          <a-select-option value="wall">wall</a-select-option>
          <a-select-option value="alloc">alloc</a-select-option>
        </a-select>
        <a-select v-model:value="format" style="width: 140px">
          <a-select-option value="collapsed">collapsed</a-select-option>
          <a-select-option value="flamegraph">flamegraph</a-select-option>
        </a-select>
        <a-button type="primary" :loading="loading" :disabled="status?.running" @click="startProfiler">
          开始采样
        </a-button>
        <a-button danger :loading="loading" :disabled="!status?.running" @click="stopProfiler">
          停止并导出
        </a-button>
        <a-button @click="refreshStatus">刷新状态</a-button>
      </a-space>
    </a-card>

    <a-card v-if="result" title="采样结果" size="small">
      <a-typography-text type="secondary" style="display: block; margin-bottom: 8px">
        引擎: {{ result.engine }} | 格式: {{ result.format }} | 时长: {{ (result.durationMs / 1000).toFixed(1) }}s
      </a-typography-text>

      <a-table
        v-if="result.format === 'collapsed'"
        size="small"
        row-key="stack"
        :pagination="{ pageSize: 15 }"
        :data-source="parseTopStacks(result.data)"
        :columns="[
          { title: '采样数', dataIndex: 'samples', key: 'samples', width: 100 },
          { title: '调用栈', dataIndex: 'stack', key: 'stack', ellipsis: true },
        ]"
        style="margin-bottom: 12px"
      />

      <pre class="profiler-output">{{ result.data }}</pre>
    </a-card>
  </a-space>
</template>

<style scoped>
.profiler-output {
  margin: 0;
  max-height: 360px;
  overflow: auto;
  font-size: 11px;
  background: #fafafa;
  padding: 12px;
  border-radius: 4px;
}
</style>
