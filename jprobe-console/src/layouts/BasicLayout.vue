<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ClusterOutlined,
  FileTextOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
} from '@ant-design/icons-vue'
import { useAppStore } from '@/stores/app'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()

const menuItems = [
  { key: '/instances', icon: ClusterOutlined, label: 'Agent 管理', path: '/instances' },
  { key: '/audit', icon: FileTextOutlined, label: '审计日志', path: '/audit' },
]

const selectedKeys = computed(() => {
  if (route.path.startsWith('/instances')) return ['/instances']
  if (route.path.startsWith('/audit')) return ['/audit']
  return [route.path]
})

const pageTitle = computed(() => {
  if (route.path.startsWith('/instances/')) return '实例诊断'
  if (route.path === '/instances') return 'Agent 管理'
  if (route.path === '/audit') return '审计日志'
  return 'JProbe Console'
})

function navigate(path: string) {
  router.push(path)
}
</script>

<template>
  <a-layout class="basic-layout">
    <a-layout-sider
      v-model:collapsed="appStore.collapsed"
      collapsible
      :width="220"
      :collapsed-width="64"
      theme="dark"
      class="layout-sider"
    >
      <div class="logo">
        <span v-if="!appStore.collapsed">JProbe</span>
        <span v-else>JP</span>
      </div>
      <a-menu theme="dark" mode="inline" :selected-keys="selectedKeys">
        <a-menu-item v-for="item in menuItems" :key="item.key" @click="navigate(item.path)">
          <component :is="item.icon" />
          <span>{{ item.label }}</span>
        </a-menu-item>
      </a-menu>
    </a-layout-sider>

    <a-layout>
      <a-layout-header class="layout-header">
        <a-space>
          <a-button type="text" class="trigger" @click="appStore.toggleCollapsed()">
            <MenuUnfoldOutlined v-if="appStore.collapsed" />
            <MenuFoldOutlined v-else />
          </a-button>
          <a-typography-title :level="4" class="page-title">
            {{ pageTitle }}
          </a-typography-title>
        </a-space>
        <a-typography-text type="secondary" class="server-url">
          {{ appStore.serverBaseUrl }}
        </a-typography-text>
      </a-layout-header>

      <a-layout-content class="layout-content">
        <router-view />
      </a-layout-content>
    </a-layout>
  </a-layout>
</template>

<style scoped>
.basic-layout {
  min-height: 100vh;
}

.layout-sider {
  overflow: auto;
  height: 100vh;
  position: sticky;
  top: 0;
  left: 0;
}

.logo {
  height: 48px;
  margin: 16px;
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.08);
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  background: #fff;
  border-bottom: 1px solid #f0f0f0;
}

.trigger {
  font-size: 18px;
}

.page-title {
  margin: 0 !important;
}

.server-url {
  font-size: 12px;
}

.layout-content {
  margin: 16px;
  padding: 16px;
  background: #fff;
  border-radius: 8px;
  min-height: calc(100vh - 96px);
}
</style>
