import axios from 'axios'
import type { ApiResponse } from '../types/api'

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api',
  timeout: 10_000,
})

request.interceptors.request.use((config) => {
  // 模块五完成认证后，在这里统一附加 Bearer Token。
  return config
})

request.interceptors.response.use(
  (response) => {
    const result = response.data as ApiResponse<unknown>
    if (result.code === 200) {
      response.data = result.data
      return response
    }
    return Promise.reject(new Error(result.message || '请求失败'))
  },
  (error) => Promise.reject(error),
)

export default request
