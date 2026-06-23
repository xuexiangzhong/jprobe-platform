<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { message } from 'ant-design-vue'
import { invokeCapability } from '@/api'

const props = defineProps<{
  instanceId: string
}>()

const classPattern = ref('com.jprobe.*')
const methodPattern = ref('*')
const maxDepth = ref(8)
const traceSessionId = ref<string | null>(null)
const tracing = ref(false)
const loading = ref(false)
const traces = ref<TraceRecord[]>([])
const sinceSequence = ref(0)

interface TraceRecord {
  sequence: number
  timestamp: number
  frames: string[]
  costMs?: number
  throwable?: string
}

let pollTimer: ReturnType<typeof setInterval> | null = null

async function pollTraces() {
  if (!traceSessionId.value) return
  try {
    const res = await invokeCapability<{
      traces: TraceRecord[]
      latestSequence: number
      active: boolean
    }>(props.instanceId, 'method.trace', {
      action: 'poll',
      sessionId: traceSessionId.value,
      sinceSequence: sinceSequence.value,
    })
    if (res.status === 'ok' && res.data?.traces?.length) {
      traces.value = [...res.data.traces.reverse(), ...traces.value].slice(0, 100)
      sinceSequence.value = res.data.latestSequence
    }
  } catch {
    // ignore poll errors
  }
}

async function startTrace() {
  loading.value = true
  traces.value = []
  sinceSequence.value = 0
  try {
    const res = await invokeCapability<{ sessionId: string }>(
      props.instanceId,
      'method.trace',
      {
        action: 'start',
        classPattern: classPattern.value,
        methodPattern: methodPattern.value,
        maxDepth: maxDepth.value,
      },
    )
    if (res.status !== 'ok' || !res.data?.sessionId) {
      throw new Error(res.errorMessage ?? 'method.trace start failed')
    }
    traceSessionId.value = res.data.sessionId
    tracing.value = true
    pollTimer = setInterval(pollTraces, 1000)
    message.success(`Trace 已启动: ${res.data.sessionId}`)
  } catch (e) {
    message.error(e instanceof Error ? e.message : '启动失败')
  } finally {
    loading.value = false
  }
}

async function stopTrace() {
  if (!traceSessionId.value) return
  loading.value = true
  try {
    if (pollTimer) {
      clearInterval(pollTimer)
      pollTimer = null
    }
    await invokeCapability(props.instanceId, 'method.trace', {
      action: 'stop',
      sessionId: traceSessionId.value,
    })
    await pollTraces()
    tracing.value = false
    message.success('Trace 已停止')
  } catch (e) {
    message.error(e instanceof Error ? e.message : '停止失败')
  } finally {
    loading.value = false
  }
}

onBeforeUnmount(() => {
  if (pollTimer) clearInterval(pollTimer)
  if (traceSessionId.value) {
    invokeCapability(props.instanceId, 'method.trace', {
      action: 'stop',
      sessionId: traceSessionId.value,
    }).catch(() => {})
  }
})

function formatFrames(frames: string[]) {
  return frames.map((frame, index) => `${'  '.repeat(index)}└─ ${frame}`).join('\n')
}
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      type="info"
      show-icon
      message="method.trace"
      description="在目标类内记录方法调用树，适合分析慢调用链路。"
    />

    <a-card title="Trace 配置" size="small">
      <a-space wrap>
        <a-input
          v-model:value="classPattern"
          placeholder="类匹配，如 com.example.*"
          style="width: 280px"
          :disabled="tracing"
        />
        <a-input
          v-model:value="methodPattern"
          placeholder="入口方法，如 handle*"
          style="width: 180px"
          :disabled="tracing"
        />
        <a-input-number
          v-model:value="maxDepth"
          :min="1"
          :max="32"
          placeholder="maxDepth"
          style="width: 100px"
          :disabled="tracing"
        />
        <a-button type="primary" :loading="loading" :disabled="tracing" @click="startTrace">
          开始 Trace
        </a-button>
        <a-button danger :loading="loading" :disabled="!tracing" @click="stopTrace">
          停止
        </a-button>
      </a-space>
      <a-typography-text v-if="traceSessionId" type="secondary" style="display: block; margin-top: 8px">
        Session: {{ traceSessionId }}
      </a-typography-text>
    </a-card>

    <a-card :title="`调用树 (${traces.length})`" size="small">
      <a-list :data-source="traces" size="small">
        <template #renderItem="{ item }">
          <a-list-item>
            <a-space direction="vertical" style="width: 100%">
              <a-typography-text type="secondary">
                #{{ item.sequence }} · {{ item.costMs != null ? `${item.costMs}ms` : '-' }}
                <span v-if="item.throwable"> · {{ item.throwable }}</span>
              </a-typography-text>
              <pre class="trace-tree">{{ formatFrames(item.frames ?? []) }}</pre>
            </a-space>
          </a-list-item>
        </template>
      </a-list>
    </a-card>
  </a-space>
</template>

<style scoped>
.trace-tree {
  margin: 0;
  font-size: 12px;
  line-height: 1.5;
  background: #fafafa;
  padding: 8px;
  border-radius: 4px;
  overflow-x: auto;
}
</style>
