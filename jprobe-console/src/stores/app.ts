import { defineStore } from 'pinia'
import { apiBaseUrl } from '@/apiBase'

export const useAppStore = defineStore('app', {
  state: () => ({
    collapsed: false,
    serverBaseUrl: apiBaseUrl(),
  }),
  actions: {
    toggleCollapsed() {
      this.collapsed = !this.collapsed
    },
  },
})
