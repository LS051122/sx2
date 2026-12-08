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

function selectMetric(code: string) {
  metric.value = code
  applyHistory()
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
  <div class="monitor-view">
    <header class="page-heading">
      <div>
        <h1>环境监测</h1>
        <p>查看传感设备的实时采集读数、数据质量与历史变化曲线。</p>
      </div>
      <div v-if="currentDevice" class="monitor-device-meta">
        <span v-if="String(currentDevice.code).toUpperCase().startsWith('SIM-')" class="monitor-sim-badge">
          模拟设备
        </span>
        <el-tag :type="tone(currentDevice.onlineStatus)">{{ display(currentDevice.onlineStatus) }}</el-tag>
        <span v-if="updated" class="monitor-updated">
          刷新于 {{ updated }}{{ liveError ? ' · 更新失败' : '' }}
        </span>
      </div>
    </header>

    <section class="panel section-card monitor-live">
      <header class="section-heading">
        <div>
          <h2>最新指标</h2>
          <p>每 15 秒自动同步最新读数，点击指标卡片可快速切换下方历史曲线。</p>
        </div>
        <div class="monitor-device-bar">
          <el-select
            v-model="deviceId"
            class="monitor-device-select"
            popper-class="ds-select-popper"
            placeholder="选择设备"
            filterable
            :loading="catalogLoading"
            aria-label="监测设备"
          >
            <el-option
              v-for="device in devices"
              :key="String(device.id)"
              :label="`${device.name} · ${device.code}`"
              :value="Number(device.id)"
            />
          </el-select>
          <el-button :disabled="!deviceId" :loading="liveLoading" @click="refresh">刷新指标</el-button>
        </div>
      </header>

      <p v-if="catalogError" class="status-message error" role="alert">
        {{ catalogError }} <el-button link @click="loadDevices">重试</el-button>
      </p>
      <p v-if="liveError" class="status-message error" role="alert">{{ liveError }}</p>

      <div v-if="!readings.length" class="empty-state short">
        {{ currentDevice ? '此设备未配置监测指标' : '请先选择有监测指标的设备' }}
      </div>
      <div v-else class="monitor-kpi-grid">
        <button
          v-for="{ code, reading } in readings"
          :key="code"
          type="button"
          class="monitor-kpi-card"
          :class="{ active: metric === code }"
          @click="selectMetric(code)"
        >
          <div class="kpi-top">
            <span class="kpi-label">{{ labels[code] }}</span>
            <el-tag :type="tone(reading?.quality)">{{ reading ? display(reading.quality) : '缺测' }}</el-tag>
          </div>
          <div class="kpi-value-row">
            <strong>{{ display(reading?.value) }}</strong>
            <span>{{ metricUnits[code] }}</span>
          </div>
          <p class="kpi-time">{{ reading ? display(reading.collectedAt) : '暂无采集时间' }}</p>
        </button>
      </div>
    </section>

    <section class="panel section-card monitor-history">
      <header class="section-heading">
        <div>
          <h2>历史曲线与明细</h2>
          <p>单次最多查询 31 天，上方曲线绘制当前分页内的有效数据点。</p>
        </div>
      </header>

      <form class="filters compact monitor-history-filters" @submit.prevent="applyHistory">
        <el-select
          v-model="metric"
          popper-class="ds-select-popper"
          :disabled="!metrics.length"
          placeholder="选择指标"
          aria-label="历史指标"
        >
          <el-option v-for="code in metrics" :key="code" :label="labels[code]" :value="code" />
        </el-select>
        <TimeRange v-model:start="range.startTime" v-model:end="range.endTime" />
        <el-button type="primary" native-type="submit" :disabled="!metric" :loading="historyLoading">
          查询
        </el-button>
      </form>

      <p v-if="historyError" class="status-message error" role="alert">{{ historyError }}</p>

      <div class="monitor-chart-box">
        <TrendChart
          :points="points"
          :label="labels[submitted?.code ?? ''] ?? ''"
          :unit="metricUnits[submitted?.code ?? ''] ?? ''"
          :gap-seconds="90"
        />
      </div>

      <el-table v-loading="historyLoading" :data="records" empty-text="暂无采集记录">
        <el-table-column label="采集时间" min-width="180">
          <template #default="{ row }">
            <span class="mono-cell">{{ display(row.collectedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="数值" min-width="120">
          <template #default="{ row }">
            <span class="mono-cell value-strong">{{ display(row.value) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="unit" label="单位" min-width="96" />
        <el-table-column label="质量" min-width="100">
          <template #default="{ row }">
            <el-tag :type="tone(row.quality)">{{ display(row.quality) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-model:current-page="current"
          v-model:page-size="size"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="loadHistory"
          @size-change="current = 1; loadHistory()"
        />
      </div>
    </section>
  </div>
</template>

<style scoped>
.monitor-view {
  display: grid;
  gap: 18px;
}

.monitor-device-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.monitor-sim-badge {
  display: inline-flex;
  align-items: center;
  height: 24px;
  padding: 0 10px;
  border-radius: 999px;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-size: 12px;
  font-weight: 500;
}

.monitor-updated {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-ink-tertiary);
}

.monitor-device-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.monitor-device-select {
  width: 260px;
}

.monitor-kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 12px;
}

.monitor-kpi-card {
  position: relative;
  overflow: hidden;
  text-align: left;
  padding: 16px 18px;
  border-radius: 12px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  display: grid;
  gap: 10px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, background-color 0.15s ease;
}

.monitor-kpi-card:hover {
  border-color: var(--ds-ink-tertiary);
  box-shadow: var(--ds-shadow-sm);
}

.monitor-kpi-card.active {
  border-color: var(--ds-accent-teal-border);
  background: radial-gradient(circle at 96% 4%, rgba(50, 184, 198, 0.12), transparent 52%), var(--ds-surface);
  box-shadow: var(--ds-shadow-sm);
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-ink-secondary);
}

.kpi-value-row {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.kpi-value-row strong {
  font-family: var(--ds-font-mono);
  font-size: 28px;
  font-weight: 500;
  line-height: 1.1;
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
  color: var(--ds-ink-primary);
}

.kpi-value-row span {
  font-family: var(--ds-font-mono);
  font-size: 12.5px;
  color: var(--ds-ink-tertiary);
}

.kpi-time {
  margin: 0;
  font-family: var(--ds-font-mono);
  font-size: 11.5px;
  color: var(--ds-ink-tertiary);
  font-variant-numeric: tabular-nums;
}

.monitor-history-filters {
  margin-bottom: 14px;
}

.monitor-chart-box {
  margin-bottom: 16px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid var(--ds-hairline-soft);
  background: var(--ds-canvas);
}

.mono-cell {
  font-family: var(--ds-font-mono);
  font-variant-numeric: tabular-nums;
  font-size: 13px;
  color: var(--ds-ink-secondary);
}

.value-strong {
  color: var(--ds-ink-primary);
  font-weight: 500;
}

@media (max-width: 720px) {
  .monitor-device-select {
    width: 100%;
  }
}
</style>
