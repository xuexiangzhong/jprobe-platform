<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeftOutlined, ReloadOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { invokeCapability, downloadBase64File } from '@/api'
import DashboardPanel from '@/components/DashboardPanel.vue'
import ThreadPanel from '@/components/ThreadPanel.vue'
import MemoryPanel from '@/components/MemoryPanel.vue'
import ProfilerPanel from '@/components/ProfilerPanel.vue'
import WatchPanel from '@/components/WatchPanel.vue'
import MonitorPanel from '@/components/MonitorPanel.vue'
import TracePanel from '@/components/TracePanel.vue'

interface JvmInfo {
  jvmName: string
  jvmVersion: string
  pid: number
  uptimeMs: number
  heap: Record<string, number>
  nonHeap: Record<string, number>
  loadedClassCount: number
  osName: string
  availableProcessors: number
  processCpuLoad?: number
  systemCpuLoad?: number
}

interface ClassItem {
  name: string
  classLoader: string
}

interface ClassLoaderNode {
  name: string
  hash?: string
  parent: string | null
}

interface MethodInfo {
  name: string
  returnType: string
  parameterTypes: string[]
  modifiers: string
}

interface LoggerInfo {
  name: string
  level: string
}

const route = useRoute()
const instanceId = computed(() => route.params.instanceId as string)

const jvmInfo = ref<JvmInfo | null>(null)
const classPattern = ref('java.lang.*')
const classes = ref<ClassItem[]>([])
const classLoaders = ref<ClassLoaderNode[]>([])
const loggers = ref<LoggerInfo[]>([])
const loggerFramework = ref('')

const envPattern = ref('')
const sysProps = ref<Record<string, string>>({})
const sysEnv = ref<Record<string, string>>({})
const vmOptions = ref<string[]>([])

const selectedClass = ref('')
const methods = ref<MethodInfo[]>([])
const decompileSource = ref('')
const decompileVisible = ref(false)

const loading = ref(false)
const activeTab = ref('dashboard')
const envSubTab = ref('sysprop')

const dashboardPanelRef = ref<InstanceType<typeof DashboardPanel>>()
const threadPanelRef = ref<InstanceType<typeof ThreadPanel>>()
const memoryPanelRef = ref<InstanceType<typeof MemoryPanel>>()
const profilerPanelRef = ref<InstanceType<typeof ProfilerPanel>>()

async function loadJvm() {
  const res = await invokeCapability<JvmInfo>(instanceId.value, 'jvm.info')
  if (res.status === 'ok' && res.data) {
    jvmInfo.value = res.data
  } else {
    throw new Error(res.errorMessage ?? 'jvm.info failed')
  }
}

async function loadClasses() {
  const res = await invokeCapability<{ classes: ClassItem[] }>(
    instanceId.value,
    'class.search',
    { pattern: classPattern.value, limit: 50 },
  )
  if (res.status === 'ok' && res.data) {
    classes.value = res.data.classes
  } else {
    throw new Error(res.errorMessage ?? 'class.search failed')
  }
}

async function setLoggerLevel(loggerName: string, level: string) {
  try {
    await invokeCapability(instanceId.value, 'logger.setLevel', { loggerName, level })
    message.success(`${loggerName} → ${level}`)
    await loadLoggers()
  } catch (e) {
    message.error(e instanceof Error ? e.message : '设置失败')
  }
}

async function loadLoggers() {
  const res = await invokeCapability<{ loggers: LoggerInfo[]; framework: string }>(
    instanceId.value,
    'logger.list',
  )
  if (res.status === 'ok' && res.data) {
    loggers.value = res.data.loggers
    loggerFramework.value = res.data.framework
  } else {
    throw new Error(res.errorMessage ?? 'logger.list failed')
  }
}

async function loadClassLoaders() {
  const res = await invokeCapability<{ nodes: ClassLoaderNode[] }>(
    instanceId.value,
    'classloader.tree',
  )
  if (res.status === 'ok' && res.data) {
    classLoaders.value = res.data.nodes
  } else {
    throw new Error(res.errorMessage ?? 'classloader.tree failed')
  }
}

async function loadSysProps() {
  const res = await invokeCapability<{ properties: Record<string, string> }>(
    instanceId.value,
    'env.sysprop',
    { pattern: envPattern.value || undefined },
  )
  if (res.status === 'ok' && res.data) {
    sysProps.value = res.data.properties
  } else {
    throw new Error(res.errorMessage ?? 'env.sysprop failed')
  }
}

async function loadSysEnv() {
  const res = await invokeCapability<{ env: Record<string, string> }>(
    instanceId.value,
    'env.sysenv',
    { pattern: envPattern.value || undefined },
  )
  if (res.status === 'ok' && res.data) {
    sysEnv.value = res.data.env
  } else {
    throw new Error(res.errorMessage ?? 'env.sysenv failed')
  }
}

async function loadVmOptions() {
  const res = await invokeCapability<{ options: string[] }>(instanceId.value, 'env.vmoption')
  if (res.status === 'ok' && res.data) {
    vmOptions.value = res.data.options
  } else {
    throw new Error(res.errorMessage ?? 'env.vmoption failed')
  }
}

async function loadMethods(className: string) {
  selectedClass.value = className
  const res = await invokeCapability<{ methods: MethodInfo[] }>(
    instanceId.value,
    'class.method',
    { className },
  )
  if (res.status === 'ok' && res.data) {
    methods.value = res.data.methods
    activeTab.value = 'methods'
  } else {
    throw new Error(res.errorMessage ?? 'class.method failed')
  }
}

async function dumpClass(className: string) {
  selectedClass.value = className
  try {
    const res = await invokeCapability<{
      className: string
      sizeBytes: number
      contentBase64: string
    }>(instanceId.value, 'class.dump', { className })
    if (res.status === 'ok' && res.data?.contentBase64) {
      const fileName = className.replace(/\./g, '/') + '.class'
      downloadBase64File(res.data.contentBase64, fileName.split('/').pop() ?? 'class.bin')
      message.success(`已导出 ${className}`)
    } else {
      throw new Error(res.errorMessage ?? 'class.dump failed')
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '导出失败')
  }
}

async function decompileClass(className: string) {
  selectedClass.value = className
  const res = await invokeCapability<{ source: string }>(
    instanceId.value,
    'decompile.class',
    { className },
  )
  if (res.status === 'ok' && res.data) {
    decompileSource.value = res.data.source
    decompileVisible.value = true
  } else {
    throw new Error(res.errorMessage ?? 'decompile.class failed')
  }
}

async function loadActiveEnvSubTab() {
  if (envSubTab.value === 'sysprop') await loadSysProps()
  else if (envSubTab.value === 'sysenv') await loadSysEnv()
  else await loadVmOptions()
}

async function loadActiveTabData() {
  await nextTick()
  const key = activeTab.value
  if (key === 'dashboard' || key === 'watch' || key === 'monitor' || key === 'trace' || key === 'classes' || key === 'methods') {
    return
  }
  if (key === 'threads') {
    await threadPanelRef.value?.refresh()
  } else if (key === 'memory') {
    await memoryPanelRef.value?.refresh()
  } else if (key === 'profiler') {
    await profilerPanelRef.value?.refreshStatus()
  } else if (key === 'jvm') {
    await loadJvm()
  } else if (key === 'env') {
    await loadActiveEnvSubTab()
  } else if (key === 'loggers') {
    await loadLoggers()
  } else if (key === 'classloader') {
    await loadClassLoaders()
  }
}

async function refreshCurrentTab() {
  loading.value = true
  try {
    const key = activeTab.value
    if (key === 'dashboard') {
      await nextTick()
      await dashboardPanelRef.value?.refresh()
    } else {
      await loadActiveTabData()
    }
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  } finally {
    loading.value = false
  }
}

async function onTabChange(_key: string | number) {
  try {
    await loadActiveTabData()
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  }
}

async function onDashboardNavigate(tab: string) {
  activeTab.value = tab
  try {
    await loadActiveTabData()
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  }
}

async function onEnvSubTabChange(key: string | number) {
  envSubTab.value = String(key)
  if (activeTab.value !== 'env') return
  try {
    if (key === 'sysprop') await loadSysProps()
    else if (key === 'sysenv') await loadSysEnv()
    else await loadVmOptions()
  } catch (e) {
    message.error(e instanceof Error ? e.message : '加载失败')
  }
}

function formatBytes(bytes: number) {
  if (bytes < 0) return 'N/A'
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function formatPercent(v?: number) {
  if (v == null || v < 0) return 'N/A'
  return `${(v * 100).toFixed(1)}%`
}

function kvRows(map: Record<string, string>) {
  return Object.entries(map).map(([key, value]) => ({ key, value }))
}

watch(instanceId, () => {
  loggers.value = []
  classLoaders.value = []
  classes.value = []
  methods.value = []
  jvmInfo.value = null
  sysProps.value = {}
  sysEnv.value = {}
  vmOptions.value = []
  activeTab.value = 'dashboard'
  envSubTab.value = 'sysprop'
})

const classColumns = [
  { title: '类名', dataIndex: 'name', key: 'name' },
  { title: 'ClassLoader', dataIndex: 'classLoader', key: 'classLoader', ellipsis: true },
  { title: '操作', key: 'actions', width: 240 },
]

const loaderColumns = [
  { title: '名称', dataIndex: 'name', key: 'name' },
  { title: 'Hash', dataIndex: 'hash', key: 'hash', width: 100 },
  { title: 'Parent', dataIndex: 'parent', key: 'parent', ellipsis: true },
]

const loggerColumns = [
  { title: 'Logger', dataIndex: 'name', key: 'name' },
  { title: 'Level', dataIndex: 'level', key: 'level', width: 120 },
  { title: '操作', key: 'actions', width: 220 },
]

const kvColumns = [
  { title: 'Key', dataIndex: 'key', key: 'key', width: '40%' },
  { title: 'Value', dataIndex: 'value', key: 'value', ellipsis: true },
]

const methodColumns = [
  { title: '修饰符', dataIndex: 'modifiers', key: 'modifiers', width: 120 },
  { title: '返回类型', dataIndex: 'returnType', key: 'returnType', width: 200 },
  { title: '方法名', dataIndex: 'name', key: 'name', width: 160 },
  { title: '参数', key: 'params' },
]
</script>

<template>
  <a-space direction="vertical" :size="24" style="width: 100%">
    <a-breadcrumb>
      <a-breadcrumb-item>
        <router-link to="/instances">Agent 管理</router-link>
      </a-breadcrumb-item>
      <a-breadcrumb-item>{{ instanceId.slice(0, 12) }}...</a-breadcrumb-item>
    </a-breadcrumb>

    <a-space>
      <router-link to="/instances">
        <a-button>
          <template #icon><ArrowLeftOutlined /></template>
          返回
        </a-button>
      </router-link>
      <a-button :loading="loading" @click="refreshCurrentTab">
        <template #icon><ReloadOutlined /></template>
        刷新
      </a-button>
    </a-space>

    <a-tabs v-model:active-key="activeTab" destroy-inactive-tab-pane @change="onTabChange">
      <a-tab-pane key="dashboard" tab="Dashboard">
        <DashboardPanel
          ref="dashboardPanelRef"
          :instance-id="instanceId"
          :active="activeTab === 'dashboard'"
          @navigate="onDashboardNavigate"
        />
      </a-tab-pane>

      <a-tab-pane key="threads" tab="线程 / 死锁">
        <ThreadPanel ref="threadPanelRef" :instance-id="instanceId" />
      </a-tab-pane>

      <a-tab-pane key="memory" tab="内存">
        <MemoryPanel ref="memoryPanelRef" :instance-id="instanceId" />
      </a-tab-pane>

      <a-tab-pane key="profiler" tab="CPU 剖析">
        <ProfilerPanel ref="profilerPanelRef" :instance-id="instanceId" />
      </a-tab-pane>

      <a-tab-pane key="watch" tab="Watch">
        <WatchPanel :instance-id="instanceId" />
      </a-tab-pane>

      <a-tab-pane key="monitor" tab="Monitor">
        <MonitorPanel :instance-id="instanceId" />
      </a-tab-pane>

      <a-tab-pane key="trace" tab="Trace">
        <TracePanel :instance-id="instanceId" />
      </a-tab-pane>

      <a-tab-pane key="jvm" tab="JVM 信息">
        <a-card :loading="loading">
          <a-descriptions v-if="jvmInfo" bordered :column="2" size="small">
            <a-descriptions-item label="JVM">{{ jvmInfo.jvmName }}</a-descriptions-item>
            <a-descriptions-item label="版本">{{ jvmInfo.jvmVersion }}</a-descriptions-item>
            <a-descriptions-item label="PID">{{ jvmInfo.pid }}</a-descriptions-item>
            <a-descriptions-item label="运行时长">
              {{ (jvmInfo.uptimeMs / 1000).toFixed(0) }}s
            </a-descriptions-item>
            <a-descriptions-item label="进程 CPU">
              {{ formatPercent(jvmInfo.processCpuLoad) }}
            </a-descriptions-item>
            <a-descriptions-item label="系统 CPU">
              {{ formatPercent(jvmInfo.systemCpuLoad) }}
            </a-descriptions-item>
            <a-descriptions-item label="堆内存">
              {{ formatBytes(jvmInfo.heap.used) }} / {{ formatBytes(jvmInfo.heap.max) }}
            </a-descriptions-item>
            <a-descriptions-item label="非堆内存">
              {{ formatBytes(jvmInfo.nonHeap.used) }}
            </a-descriptions-item>
            <a-descriptions-item label="已加载类">
              {{ jvmInfo.loadedClassCount }}
            </a-descriptions-item>
            <a-descriptions-item label="CPU 核数">
              {{ jvmInfo.availableProcessors }}
            </a-descriptions-item>
            <a-descriptions-item label="操作系统" :span="2">
              {{ jvmInfo.osName }}
            </a-descriptions-item>
          </a-descriptions>
        </a-card>
      </a-tab-pane>

      <a-tab-pane key="env" tab="环境">
        <a-card>
          <a-space style="margin-bottom: 16px">
            <a-input
              v-model:value="envPattern"
              placeholder="过滤关键字"
              style="width: 300px"
              @press-enter="onEnvSubTabChange(envSubTab)"
            />
            <a-button @click="onEnvSubTabChange(envSubTab)">搜索</a-button>
          </a-space>
          <a-tabs v-model:active-key="envSubTab" @change="onEnvSubTabChange">
            <a-tab-pane key="sysprop" tab="System Properties">
              <a-table
                row-key="key"
                :data-source="kvRows(sysProps)"
                :columns="kvColumns"
                :pagination="{ pageSize: 30 }"
                size="small"
              />
            </a-tab-pane>
            <a-tab-pane key="sysenv" tab="Environment">
              <a-table
                row-key="key"
                :data-source="kvRows(sysEnv)"
                :columns="kvColumns"
                :pagination="{ pageSize: 30 }"
                size="small"
              />
            </a-tab-pane>
            <a-tab-pane key="vmoption" tab="VM Options">
              <a-list bordered :data-source="vmOptions" size="small">
                <template #renderItem="{ item }">
                  <a-list-item>{{ item }}</a-list-item>
                </template>
              </a-list>
            </a-tab-pane>
          </a-tabs>
        </a-card>
      </a-tab-pane>

      <a-tab-pane key="loggers" tab="Logger">
        <a-typography-text v-if="loggerFramework" type="secondary" style="display: block; margin-bottom: 8px">
          框架: {{ loggerFramework }}
        </a-typography-text>
        <a-table row-key="name" :data-source="loggers" :columns="loggerColumns" :pagination="{ pageSize: 30 }">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'actions'">
              <a-space>
                <a-button size="small" @click="setLoggerLevel(record.name, 'DEBUG')">DEBUG</a-button>
                <a-button size="small" @click="setLoggerLevel(record.name, 'INFO')">INFO</a-button>
                <a-button size="small" @click="setLoggerLevel(record.name, 'WARN')">WARN</a-button>
                <a-button size="small" @click="setLoggerLevel(record.name, 'ERROR')">ERROR</a-button>
              </a-space>
            </template>
          </template>
        </a-table>
      </a-tab-pane>

      <a-tab-pane key="classloader" tab="ClassLoader">
        <a-table row-key="name" :data-source="classLoaders" :columns="loaderColumns" :pagination="{ pageSize: 30 }" />
      </a-tab-pane>

      <a-tab-pane key="classes" tab="类搜索">
        <a-space style="margin-bottom: 16px">
          <a-input v-model:value="classPattern" placeholder="如 java.lang.*" style="width: 300px" @press-enter="loadClasses" />
          <a-button @click="loadClasses">搜索</a-button>
        </a-space>
        <a-table row-key="name" :data-source="classes" :columns="classColumns" :pagination="{ pageSize: 20 }">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'actions'">
              <a-space>
                <a-button type="link" size="small" @click="loadMethods(record.name)">方法</a-button>
                <a-button type="link" size="small" @click="decompileClass(record.name)">反编译</a-button>
                <a-button type="link" size="small" @click="dumpClass(record.name)">导出</a-button>
              </a-space>
            </template>
          </template>
        </a-table>
      </a-tab-pane>

      <a-tab-pane key="methods" :tab="selectedClass ? `方法: ${selectedClass}` : '类方法'">
        <a-table row-key="name" :data-source="methods" :columns="methodColumns" :pagination="{ pageSize: 30 }">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'params'">
              {{ record.parameterTypes.join(', ') }}
            </template>
          </template>
        </a-table>
      </a-tab-pane>
    </a-tabs>

    <a-modal v-model:open="decompileVisible" :title="`反编译: ${selectedClass}`" width="80%" :footer="null">
      <pre class="decompile-source">{{ decompileSource }}</pre>
    </a-modal>

    <a-typography-text type="secondary">实例 ID: {{ instanceId }}</a-typography-text>
  </a-space>
</template>

<style scoped>
a {
  color: inherit;
}

.decompile-source {
  margin: 0;
  max-height: 70vh;
  overflow: auto;
  font-size: 12px;
  line-height: 1.5;
  background: #fafafa;
  padding: 12px;
  border-radius: 4px;
}
</style>
