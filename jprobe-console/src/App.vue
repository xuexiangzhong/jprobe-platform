<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { ClusterOutlined, FileTextOutlined } from '@ant-design/icons-vue'

const route = useRoute()

const selectedKeys = computed(() => {
  if (route.path.startsWith('/instances')) return ['/instances']
  if (route.path.startsWith('/audit')) return ['/audit']
  return [route.path]
})
</script>

<template>
  <a-layout style="min-height: 100vh">
    <a-layout-header
      style="display: flex; align-items: center; gap: 24px; padding: 0 24px"
    >
      <h4 style="color: #fff; margin: 0; font-size: 18px; white-space: nowrap">
        JProbe Console
      </h4>
      <a-menu
        theme="dark"
        mode="horizontal"
        :selected-keys="selectedKeys"
        style="flex: 1; min-width: 0; border-bottom: none"
      >
        <a-menu-item key="/instances">
          <router-link to="/instances">
            <ClusterOutlined />
            <span style="margin-left: 8px">Agent 管理</span>
          </router-link>
        </a-menu-item>
        <a-menu-item key="/audit">
          <router-link to="/audit">
            <FileTextOutlined />
            <span style="margin-left: 8px">审计日志</span>
          </router-link>
        </a-menu-item>
      </a-menu>
    </a-layout-header>
    <a-layout-content style="padding: 24px">
      <router-view />
    </a-layout-content>
  </a-layout>
</template>

<style scoped>
a {
  color: inherit;
  text-decoration: none;
}
</style>
