import request from '../utils/request'
import type { PageResult } from '../types/api'

export type Row = Record<string, unknown>
export type Params = Record<string, string | number | undefined>

export async function get<T>(path: string, params?: Params) {
  return (await request.get<T>(path, { params })).data
}

export async function page(path: string, params?: Params) {
  return get<PageResult<Row>>(path, params)
}

export async function all(path: string, params?: Params) {
  const first = await page(path, { ...params, pageNum: 1, pageSize: 100 })
  const records = [...first.records]
  for (let pageNum = 2; records.length < first.total; pageNum++) {
    const result = await page(path, { ...params, pageNum, pageSize: 100 })
    if (!result.records.length) break
    records.push(...result.records)
  }
  return records
}

export async function mutate<T = unknown>(method: 'post' | 'put' | 'delete', url: string, data?: Row) {
  return (await request<T>({ method, url, data })).data
}

export async function exportEnvironment(params: Params) {
  const { data } = await request.get<Blob>('/reports/environment/export', { params, responseType: 'blob' })
  const url = URL.createObjectURL(data)
  const link = document.createElement('a')
  link.href = url
  link.download = 'environment.xlsx'
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
