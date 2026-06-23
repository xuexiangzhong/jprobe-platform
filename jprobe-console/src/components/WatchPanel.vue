<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { invokeCapability } from '@/api'
import { WatchStreamClient, type WatchEventPayload } from '@/watchStream'

const props = defineProps<{
  instanceId: string
}>()

const classPattern = ref('com.jprobe.*')
const methodPattern = ref('*')
const minCostMs = ref(0)
const watchSessionId = ref<string | null>(null)
const watching = ref(false)
const loading = ref(false)
const events = ref<WatchEventPayload[]>([])

const streamClient = new WatchStreamClient()

function handleStreamMessage(msg: { type: string; event?: WatchEventPayload; watchSessionId?: string }) {
  if (msg.type === 'watch.event' && msg.event) {
    events.value = [msg.event, ...events.value].slice(0, 200)
  } else if (msg.type === 'watch.complete') {
    watching.value = false
    message.info('Watch 会话已结束')
  } else if (msg.type === 'error' && 'message' in msg) {
    message.error(String((msg as { message: string }).message))
  }
}

async function startWatch() {
  loading.value = true
  events.value = []
  try {
    const res = await invokeCapability<{ sessionId: string; status: string }>(
      props.instanceId,
      'method.watch',
      {
        action: 'start',
        classPattern: classPattern.value,
        methodPattern: methodPattern.value,
        includeParams: true,
        includeReturn: true,
        includeCost: true,
        minCostMs: minCostMs.value,
      },
    )
    if (res.status !== 'ok' || !res.data?.sessionId) {
      throw new Error(res.errorMessage ?? 'method.watch start failed')
    }
    watchSessionId.value = res.data.sessionId
    watching.value = true
    streamClient.subscribe(props.instanceId, res.data.sessionId)
    message.success(`Watch 已启动: ${res.data.sessionId}`)
  } catch (e) {
    message.error(e instanceof Error ? e.message : '启动失败')
  } finally {
    loading.value = false
  }
}

async function stopWatch() {
  if (!watchSessionId.value) return
  loading.value = true
  try {
    if (watchSessionId.value) {
      streamClient.unsubscribe(watchSessionId.value)
    }
    await invokeCapability(props.instanceId, 'method.watch', {
      action: 'stop',
      sessionId: watchSessionId.value,
    })
    watching.value = false
    message.success('Watch 已停止')
  } catch (e) {
    message.error(e instanceof Error ? e.message : '停止失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  streamClient.connect(handleStreamMessage)
})

onBeforeUnmount(() => {
  if (watchSessionId.value) {
    streamClient.unsubscribe(watchSessionId.value)
    invokeCapability(props.instanceId, 'method.watch', {
      action: 'stop',
      sessionId: watchSessionId.value,
    }).catch(() => {})
  }
  streamClient.close()
})

const columns = [
  { title: 'Seq', dataIndex: 'sequence', key: 'sequence', width: 72 },
  { title: '类', dataIndex: 'className', key: 'className', ellipsis: true },
  { title: '方法', dataIndex: 'methodName', key: 'methodName', width: 140 },
  { title: '耗时', key: 'costMs', width: 80 },
  { title: '参数', key: 'params', ellipsis: true },
  { title: '返回值', key: 'returnObj', ellipsis: true },
]
</script>

<template>
  <a-space direction="vertical" :size="16" style="width: 100%">
    <a-alert
      type="info"
      show-icon
      message="method.watch"
      description="ByteBuddy 增强目标方法，经 WSS 实时推送入参、返回值与耗时。"
    />

    <a-card title="Watch 配置" size="small">
      <a-space wrap>
        <a-input
          v-model:value="classPattern"
          placeholder="类匹配，如 com.example.*"
          style="width: 280px"
          :disabled="watching"
        />
        <a-input
          v-model:value="methodPattern"
          placeholder="方法匹配，如 create*"
          style="width: 180px"
          :disabled="watching"
        />
        <a-input-number
          v-model:value="minCostMs"
          :min="0"
          placeholder="minCostMs"
          style="width: 120px"
          :disabled="watching"
        />
        <a-button type="primary" :loading="loading" :disabled="watching" @click="startWatch">
          开始 Watch
        </a-button>
        <a-button danger :loading="loading" :disabled="!watching" @click="stopWatch">
          停止
        </a-button>
      </a-space>
      <a-typography-text v-if="watchSessionId" type="secondary" style="display: block; margin-top: 8px">
        Session: {{ watchSessionId }}
      </a-typography-text>
    </a-card>

    <a-card :title="`Watch 事件 (${events.length})`" size="small">
      <a-table
        row-key="sequence"
        size="small"
        :data-source="events"
        :columns="columns"
        :pagination="{ pageSize: 20 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'costMs'">
            {{ record.costMs != null ? `${record.costMs}ms` : '-' }}
          </template>
          <template v-else-if="column.key === 'params'">
            {{ (record.params ?? []).join(', ') }}
          </template>
          <template v-else-if="column.key === 'returnObj'">
            {{ record.throwable ?? record.returnObj ?? '-' }}
          </template>
        </template>
      </a-table>
    </a-card>
  </a-space>
</template>
