import { createRouter, createWebHistory } from 'vue-router'
import InstanceListPage from '@/pages/InstanceListPage.vue'
import InstanceDetailPage from '@/pages/InstanceDetailPage.vue'
import AuditLogPage from '@/pages/AuditLogPage.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/instances' },
    { path: '/instances', name: 'instances', component: InstanceListPage },
    { path: '/instances/:instanceId', name: 'instance-detail', component: InstanceDetailPage },
    { path: '/audit', name: 'audit', component: AuditLogPage },
  ],
})

export default router
