<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { fetchAuditLogs, type AuditLogEntry } from '@/api'

const logs = ref<AuditLogEntry[]>([])
const loading = ref(false)

async function loadLogs() {
  loading.value = true
  try {
    logs.value = await fetchAuditLogs(200)
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载审计日志失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadLogs)

const columns = [
  { title: '时间', dataIndex: 'createdAt', key: 'createdAt', width: 200 },
  { title: '实例', dataIndex: 'instanceId', key: 'instanceId', ellipsis: true },
  { title: 'Capability', dataIndex: 'capabilityId', key: 'capabilityId', width: 160 },
  { title: '操作者', dataIndex: 'operator', key: 'operator', width: 120 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 100 },
]
</script>

<template>
  <a-space direction="vertical" :size="24" style="width: 100%">
    <a-space>
      <h3 style="margin: 0">审计日志</h3>
      <a-button :loading="loading" @click="loadLogs">
        <template #icon><ReloadOutlined /></template>
        刷新
      </a-button>
    </a-space>

    <a-table
      row-key="id"
      :loading="loading"
      :data-source="logs"
      :columns="columns"
      :pagination="{ pageSize: 50 }"
    />
  </a-space>
</template>
