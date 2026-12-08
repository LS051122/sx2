import axios from 'axios'
import type { ApiResponse } from '../types/api'

export const sessionKey = 'smart-agri-token'

export function requestId() {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6]! & 0x0f) | 0x40
  bytes[8] = (bytes[8]! & 0x3f) | 0x80
  const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api',
  timeout: 10_000,
})

request.interceptors.request.use((config) => {
  const token = sessionStorage.getItem(sessionKey)
  if (token && !isPublic(config.url)) config.headers.Authorization = `Bearer ${token}`
  return config
})

request.interceptors.response.use(
  (response) => {
    if (response.config.responseType === 'blob') return response
    const result = response.data as ApiResponse<unknown>
    if (result.code === 200) {
      response.data = result.data
      return response
    }
    return Promise.reject(new Error(result.message || '请求失败'))
  },
  async (error) => {
    if (error.response?.status === 401 && !isPublic(error.config?.url)
      && error.config?.headers?.Authorization === `Bearer ${sessionStorage.getItem(sessionKey)}`) {
      sessionStorage.removeItem(sessionKey)
      window.dispatchEvent(new Event('agri-session-expired'))
    }
    let payload = error.response?.data
    if (payload instanceof Blob) {
      try { payload = JSON.parse(await payload.text()) } catch { payload = null }
    }
    const message = payload?.message ?? (error.response ? '请求失败' : '连接服务失败，请检查服务状态')
    return Promise.reject(Object.assign(new Error(message), { status: error.response?.status }))
  },
)

function isPublic(url?: string) {
  return url === '/auth/login' || url === '/auth/captcha' || url?.startsWith('/public/')
}

export default request
