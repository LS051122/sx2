export const labels: Record<string, string> = {
  ADMIN: '管理员', OPS: '运维人员', FARMER: '农户', REGULATOR: '监管人员',
  NORMAL: '正常', SENSOR: '传感器', PUMP: '水泵', FAN: '风机', CURTAIN: '卷帘', LIGHT: '补光灯',
  AIR_TEMP: '空气温度', AIR_HUMIDITY: '空气湿度', SOIL_MOISTURE: '土壤含水量', WATER_PH: '水体 pH',
  ONLINE: '在线', OFFLINE: '离线', RUNNING: '运行中', STOPPED: '已停止', FAULT: '故障', UNKNOWN: '未知',
  VALID: '有效', INVALID: '异常', STALE: '过期', START: '启动', STOP: '停止',
  PENDING: '等待回执', SUCCESS: '成功', FAILED: '失败', TIMEOUT: '回执超时',
  IRRIGATION: '灌溉', FERTILIZATION: '施肥', PEST_CONTROL: '病虫害防治', INSPECTION: '巡检', HARVEST: '采收',
  DRAFT: '草稿', ASSIGNED: '已派发', IN_PROGRESS: '执行中', COMPLETED: '已完成', CANCELLED: '已取消',
  NEW: '待确认', ACKNOWLEDGED: '已确认', RESOLVED: '已处置', ARCHIVED: '已归档',
  SENSOR_INVALID: '采集异常', DEVICE_FAULT: '设备故障', ENV_LIMIT: '环境超限', DEVICE_OFFLINE: '设备离线',
  INFO: '提示', WARNING: '警告', CRITICAL: '严重', IN: '入库', OUT: '出库',
  PUBLISHED: '已发布', REVOKED: '已撤下', MENU: '菜单', BUTTON: '操作',
}

export const metricCodes = ['AIR_TEMP', 'AIR_HUMIDITY', 'SOIL_MOISTURE', 'WATER_PH']
export const metricUnits: Record<string, string> = { AIR_TEMP: '°C', AIR_HUMIDITY: '%RH', SOIL_MOISTURE: '%', WATER_PH: 'pH' }

export function dateField(date: Date) {
  const adjusted = new Date(date.getTime() - date.getTimezoneOffset() * 60000)
  return adjusted.toISOString().slice(0, 16)
}

export function dateRange(hours = 24) {
  const now = new Date()
  now.setMinutes(now.getMinutes() + 1)
  return { startTime: dateField(new Date(now.getTime() - hours * 3600_000)), endTime: dateField(now) }
}

export function isoTime(input: string) {
  const time = new Date(input)
  if (!Number.isFinite(time.getTime())) throw new Error('请填写有效的日期和时间')
  return new Date(time.getTime() + 8 * 3600_000).toISOString().replace('Z', '+08:00')
}

export function display(value: unknown, translated = true): string {
  if (value === undefined || value === null || value === '') return '—'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (Array.isArray(value)) return value.length ? value.map(item => display(item, translated)).join('、') : '—'
  if (typeof value === 'string') {
    if (/^\d{4}-\d\d-\d\dT/.test(value)) return value.slice(0, 19).replace('T', ' ')
    if (translated) return labels[value] ?? value
  }
  return String(value)
}

export function tone(value: unknown) {
  const key = String(value)
  if (['ONLINE', 'RUNNING', 'VALID', 'SUCCESS', 'COMPLETED', 'RESOLVED', 'PUBLISHED', 'NORMAL', 'true'].includes(key)) return 'success'
  if (['PENDING', 'ASSIGNED', 'IN_PROGRESS', 'WARNING', 'STALE', 'ACKNOWLEDGED'].includes(key)) return 'warning'
  if (['FAULT', 'INVALID', 'FAILED', 'TIMEOUT', 'CRITICAL', 'NEW', 'OFFLINE'].includes(key)) return 'danger'
  return 'info'
}
