import axios, { type AxiosError } from 'axios'
import { message } from 'ant-design-vue'
import { apiBaseUrl } from '@/apiBase'

export const http = axios.create({
  baseURL: apiBaseUrl(),
  timeout: 60_000,
  headers: {
    'Content-Type': 'application/json',
  },
})

http.interceptors.request.use((config) => {
  const token = import.meta.env.VITE_JPROBE_TOKEN?.trim()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
    config.headers['X-JProbe-Token'] = token
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError<{ message?: string; code?: string }>) => {
    const status = error.response?.status
    const data = error.response?.data
    const detail = data?.message ?? error.message
    if (status === 504 || data?.code === 'CAPABILITY_TIMEOUT') {
      message.error(`请求超时：${detail}`)
    } else if (status === 401) {
      message.error('未授权，请检查 VITE_JPROBE_TOKEN')
    } else if (status) {
      message.error(detail || `HTTP ${status}`)
    }
    return Promise.reject(error)
  },
)

export function readApiError(error: unknown): string {
  if (axios.isAxiosError(error)) {
    return error.response?.data?.message ?? error.message
  }
  if (error instanceof Error) {
    return error.message
  }
  return String(error)
}
