<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import { all, get, page } from '../api/resources'
import type { Row } from '../api/resources'
import { dateRange, display, isoTime, labels, metricUnits, tone } from '../utils/display'
import TrendChart from '../components/TrendChart.vue'
import TimeRange from '../components/TimeRange.vue'

const route = useRoute()
const devices = shallowRef<Row[]>([])
const deviceId = ref<number>()
const metric = ref('')
const latest = shallowRef<Row[]>([])
const records = shallowRef<Row[]>([])
const range = ref(dateRange())
const submitted = ref<{ device: number; code: string; startTime: string; endTime: string }>()
const current = ref(1)
const size = ref(20)
const total = ref(0)
const catalogLoading = ref(false)
const historyLoading = ref(false)
const liveLoading = ref(false)
const historyError = ref('')
const liveError = ref('')
const catalogError = ref('')
const updated = ref('')
const currentDevice = computed(() => devices.value.find(device => device.id === deviceId.value))
const metrics = computed(() => currentDevice.value?.metricCodes as string[] ?? [])
const readings = computed(() => metrics.value.map(code => ({
  code,
  reading: latest.value.find(item => item.metricCode === code),
})))
const points = computed(() => records.value.map(row => ({
  time: String(row.collectedAt),
  value: row.quality === 'VALID' && row.value !== null ? Number(row.value) : null,
})))
let timer: ReturnType<typeof setInterval> | undefined
let historyGeneration = 0
let liveGeneration = 0

async function loadDevices() {
  catalogLoading.value = true
  catalogError.value = ''
  try {
    devices.value = await all('/devices')
    const desired = Number(route.query.deviceId)
    deviceId.value = devices.value.find(device => device.id === desired)?.id as number | undefined
      ?? devices.value.find(device => (device.metricCodes as string[]).length > 0)?.id as number | undefined
      ?? devices.value[0]?.id as number | undefined
  } catch (problem) {
    catalogError.value = (problem as Error).message
  } finally {
    catalogLoading.value = false
  }
}

async function refresh() {
  const id = deviceId.value
  if (!id || document.hidden) return
  const attempt = ++liveGeneration
  liveLoading.value = true
  try {
    const [sample, status] = await Promise.all([
      get<Row[]>(`/devices/${id}/metrics/latest`), get<Row>(`/devices/${id}`),
    ])
    if (attempt !== liveGeneration) return
    latest.value = sample
    devices.value = devices.value.map(device => device.id === status.id ? status : device)
    updated.value = new Date().toLocaleTimeString('zh-CN')
    liveError.value = ''
  } catch (problem) {
    if (attempt === liveGeneration) liveError.value = (problem as Error).message
  } finally {
    if (attempt === liveGeneration) liveLoading.value = false
  }
}

function applyHistory() {
  if (!deviceId.value || !metric.value) return
  try {
    submitted.value = { device: deviceId.value, code: metric.value,
      startTime: isoTime(range.value.startTime), endTime: isoTime(range.value.endTime) }
    current.value = 1
    void loadHistory()
  } catch (problem) {
    historyError.value = (problem as Error).message
  }
}

async function loadHistory() {
  if (!submitted.value) return
  const attempt = ++historyGeneration
  const { device, code, startTime, endTime } = submitted.value
  historyLoading.value = true
  historyError.value = ''
  try {
    const response = await page(`/devices/${device}/metrics/history`, {
      metricCode: code, startTime, endTime, pageNum: current.value, pageSize: size.value,
    })
    if (attempt !== historyGeneration) return
    records.value = response.records
    total.value = response.total
  } catch (problem) {
    if (attempt === historyGeneration) {
      historyError.value = (problem as Error).message
      records.value = []
      total.value = 0
    }
  } finally {
    if (attempt === historyGeneration) historyLoading.value = false
  }
}

watch(deviceId, () => {
  latest.value = []
  records.value = []
  total.value = 0
  updated.value = ''
  liveError.value = ''
  historyError.value = ''
  submitted.value = undefined
  metric.value = metrics.value[0] ?? ''
  historyGeneration++
  liveGeneration++
  historyLoading.value = false
  liveLoading.value = false
  void refresh()
  applyHistory()
})
onMounted(() => {
  void loadDevices()
  timer = setInterval(() => { if (!liveLoading.value) void refresh() }, 15_000)
})
onUnmounted(() => { clearInterval(timer); historyGeneration++; liveGeneration++ })
</script>

<template>
  <header class="page-heading"><div><h1>环境监测</h1><p>查看设备的最新采集值与历史曲线。</p></div></header>
  <section class="panel section-card monitor-live">
    <header class="section-heading">
      <div><h2>最新指标</h2><p v-if="updated">刷新于 {{ updated }}{{ liveError ? ' · 更新失败' : '' }}</p></div>
      <div v-if="currentDevice" class="button-row">
        <el-tag v-if="String(currentDevice.code).toUpperCase().startsWith('SIM-')" type="info">模拟设备</el-tag>
        <el-tag :type="tone(currentDevice.onlineStatus)">{{ display(currentDevice.onlineStatus) }}</el-tag>
      </div>
    </header>
    <div class="filters compact">
      <el-select v-model="deviceId" placeholder="选择设备" filterable :loading="catalogLoading" aria-label="监测设备">
        <el-option v-for="device in devices" :key="String(device.id)"
          :label="`${device.name} · ${device.code}`" :value="Number(device.id)" />
      </el-select>
      <el-button :disabled="!deviceId" :loading="liveLoading" @click="refresh">刷新指标</el-button>
    </div>
    <p v-if="catalogError" class="status-message error" role="alert">{{ catalogError }} <el-button link @click="loadDevices">重试</el-button></p>
    <p v-if="liveError" class="status-message error" role="alert">{{ liveError }}</p>
    <div v-if="!readings.length" class="empty-state short">{{ currentDevice ? '此设备未配置监测指标' : '请先选择有监测指标的设备' }}</div>
    <div v-else class="stat-grid">
      <div v-for="{ code, reading } in readings" :key="code" class="stat-card">
        <h3>{{ labels[code] }}</h3>
        <div><strong>{{ display(reading?.value) }}</strong><span>{{ metricUnits[code] }}</span></div>
        <el-tag :type="tone(reading?.quality)">{{ reading ? display(reading.quality) : '缺测' }}</el-tag>
        <p>{{ reading ? display(reading.collectedAt) : '暂无采集时间' }}</p>
      </div>
    </div>
  </section>
  <section class="panel section-card monitor-history">
    <header class="section-heading"><div><h2>历史曲线</h2><p>最多查询 31 天，曲线绘制当前页的有效数据。</p></div></header>
    <form class="filters compact" @submit.prevent="applyHistory">
      <el-select v-model="metric" :disabled="!metrics.length" placeholder="选择指标" aria-label="历史指标">
        <el-option v-for="code in metrics" :key="code" :label="labels[code]" :value="code" />
      </el-select>
      <TimeRange v-model:start="range.startTime" v-model:end="range.endTime" />
      <el-button type="primary" native-type="submit" :disabled="!metric" :loading="historyLoading">查询</el-button>
    </form>
    <p v-if="historyError" class="status-message error" role="alert">{{ historyError }}</p>
    <TrendChart :points="points" :label="labels[submitted?.code ?? ''] ?? ''" :unit="metricUnits[submitted?.code ?? ''] ?? ''" :gap-seconds="90" />
    <el-table v-loading="historyLoading" :data="records" empty-text="暂无采集记录" stripe>
      <el-table-column label="采集时间" min-width="175"><template #default="{ row }">{{ display(row.collectedAt) }}</template></el-table-column>
      <el-table-column label="数值"><template #default="{ row }">{{ display(row.value) }}</template></el-table-column>
      <el-table-column prop="unit" label="单位" />
      <el-table-column label="质量"><template #default="{ row }"><el-tag :type="tone(row.quality)">{{ display(row.quality) }}</el-tag></template></el-table-column>
    </el-table>
    <div class="pagination">
      <el-pagination v-model:current-page="current" v-model:page-size="size" :page-sizes="[10, 20, 50, 100]"
        :total="total" layout="total, sizes, prev, pager, next" @current-change="loadHistory" @size-change="current = 1; loadHistory()" />
    </div>
  </section>
</template>
