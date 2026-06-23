<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { fetchAgents, type AgentInfo, type InstanceInfo } from '@/api'

const agents = ref<AgentInfo[]>([])
const loading = ref(false)
const expandedRowKeys = ref<string[]>([])
let timer: ReturnType<typeof setInterval> | undefined

const totalInstances = computed(() =>
  agents.value.reduce((sum, agent) => sum + agent.instanceCount, 0),
)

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

function statusLabel(status: string) {
  switch (status) {
    case 'attached':
      return '已接入'
    case 'discovered':
      return '已发现'
    case 'attach_failed':
      return 'Attach 失败'
    case 'unsupported_jvm':
      return 'JVM 不支持'
    default:
      return status
  }
}

async function load() {
  loading.value = true
  try {
    const data = await fetchAgents()
    agents.value = data
    expandedRowKeys.value = data.map((agent) => agent.agentId)
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(load, 10_000)
})

onUnmounted(() => {
  if (timer) {
    clearInterval(timer)
  }
})

const agentColumns = [
  { title: 'Agent ID', dataIndex: 'agentId', key: 'agentId', ellipsis: true },
  { title: '主机名', dataIndex: 'hostname', key: 'hostname', width: 140 },
  { title: 'IP', dataIndex: 'ip', key: 'ip', width: 130 },
  { title: '操作系统', dataIndex: 'os', key: 'os', ellipsis: true },
  { title: 'Agent 版本', dataIndex: 'agentVersion', key: 'agentVersion', width: 120 },
  { title: 'JVM 实例', key: 'instanceCount', width: 110 },
  { title: '已接入', key: 'attachedCount', width: 90 },
]

const instanceColumns = [
  { title: 'JPS 名称', dataIndex: 'jpsName', key: 'jpsName', ellipsis: true },
  { title: '应用', dataIndex: 'appName', key: 'appName', width: 120 },
  { title: 'PID', dataIndex: 'pid', key: 'pid', width: 90 },
  { title: '主类/命令', dataIndex: 'mainClass', key: 'mainClass', ellipsis: true },
  { title: 'JVM', dataIndex: 'jvmVersion', key: 'jvmVersion', width: 90 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 120 },
  { title: '操作', key: 'action', width: 100 },
]
</script>

<template>
  <a-card title="Agent 与实例">
    <template #extra>
      <a-space>
        <a-typography-text type="secondary">
          {{ agents.length }} 个 Agent，{{ totalInstances }} 个 JVM 实例
        </a-typography-text>
        <a-button :loading="loading" @click="load">
          <template #icon><ReloadOutlined /></template>
          刷新
        </a-button>
      </a-space>
    </template>

    <a-space direction="vertical" style="width: 100%" :size="16">
      <a-typography-text type="secondary">
        按 Host Agent 分组展示；展开后可查看该 Agent 监控到的 JVM 进程，已接入实例可进行诊断
      </a-typography-text>

      <a-typography-text v-if="agents.length === 0 && !loading" type="secondary">
        暂无在线 Agent。请确认 Host Agent 已连接控制面，且 Console 代理端口与 jprobe-server 一致（默认 9092，可通过 VITE_JPROBE_SERVER_PORT 配置）。
      </a-typography-text>

      <a-table
        row-key="agentId"
        :loading="loading"
        :data-source="agents"
        :columns="agentColumns"
        :pagination="false"
        :expanded-row-keys="expandedRowKeys"
        @update:expanded-row-keys="(keys: string[]) => (expandedRowKeys = keys)"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'hostname'">
            {{ record.hostname || '-' }}
          </template>
          <template v-else-if="column.key === 'ip'">
            {{ record.ip || '-' }}
          </template>
          <template v-else-if="column.key === 'os'">
            {{ record.os || '-' }}
          </template>
          <template v-else-if="column.key === 'agentVersion'">
            {{ record.agentVersion || '-' }}
          </template>
          <template v-else-if="column.key === 'instanceCount'">
            {{ record.instanceCount }}
          </template>
          <template v-else-if="column.key === 'attachedCount'">
            <a-tag :color="record.attachedCount > 0 ? 'green' : 'default'">
              {{ record.attachedCount }}
            </a-tag>
          </template>
        </template>

        <template #expandedRowRender="{ record: agent }">
          <a-table
            v-if="agent.instances.length > 0"
            row-key="instanceId"
            size="small"
            :columns="instanceColumns"
            :data-source="agent.instances"
            :pagination="false"
          >
            <template #bodyCell="{ column, record: instance }">
              <template v-if="column.key === 'appName'">
                {{ (instance as InstanceInfo).appName || '-' }}
              </template>
              <template v-else-if="column.key === 'jpsName'">
                <a-typography-text
                  :ellipsis="{ tooltip: (instance as InstanceInfo).jpsName || '-' }"
                  style="max-width: 360px"
                >
                  {{ (instance as InstanceInfo).jpsName || '-' }}
                </a-typography-text>
              </template>
              <template v-else-if="column.key === 'status'">
                <a-space direction="vertical" :size="0">
                  <a-tooltip v-if="(instance as InstanceInfo).statusMessage" :title="(instance as InstanceInfo).statusMessage">
                    <a-tag :color="statusColor((instance as InstanceInfo).status)">
                      {{ statusLabel((instance as InstanceInfo).status) }}
                    </a-tag>
                  </a-tooltip>
                  <a-tag v-else :color="statusColor((instance as InstanceInfo).status)">
                    {{ statusLabel((instance as InstanceInfo).status) }}
                  </a-tag>
                  <a-typography-text
                    v-if="(instance as InstanceInfo).statusMessage"
                    type="secondary"
                    :ellipsis="{ tooltip: (instance as InstanceInfo).statusMessage }"
                    style="max-width: 280px; font-size: 12px"
                  >
                    {{ (instance as InstanceInfo).statusMessage }}
                  </a-typography-text>
                </a-space>
              </template>
              <template v-else-if="column.key === 'action'">
                <router-link
                  v-if="(instance as InstanceInfo).status === 'attached'"
                  :to="`/instances/${(instance as InstanceInfo).instanceId}`"
                >
                  诊断
                </router-link>
                <a-typography-text v-else type="secondary">不可诊断</a-typography-text>
              </template>
            </template>
          </a-table>
          <a-typography-text v-else type="secondary">
            暂无 JVM 实例
          </a-typography-text>
        </template>
      </a-table>
    </a-space>
  </a-card>
</template>
