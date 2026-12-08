<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { all, get, page } from '../api/resources'
import type { Row } from '../api/resources'
import { useSession } from '../stores/session'
import { dateRange, display, isoTime, labels, metricCodes, metricUnits, tone } from '../utils/display'
import TrendChart from '../components/TrendChart.vue'
import type { Point } from '../components/TrendChart.vue'
import TimeRange from '../components/TimeRange.vue'
import { landingPage } from '../router'

const props = defineProps<{ demo?: boolean }>()

interface Summary {
  parkCount: number
  plotArea: number
  onlineDevices: number
  activeAlerts: number
  totalYield: number
  taskTotal: number
  taskCompleted: number
}

const route = useRoute()
const session = useSession()
const screen = !props.demo && route.path === '/screen'
const plots = shallowRef<Row[]>([])
const alerts = shallowRef<Row[]>([])
const summary = shallowRef<Summary | null>(null)
const points = shallowRef<Point[]>([])
const selectedPlot = ref<number>()
const metric = ref('AIR_TEMP')
const range = ref(dateRange())
const activeFilters = ref({ plotId: selectedPlot.value, metricCode: metric.value, ...range.value })
const updated = ref('')
const busy = ref(false)
const warning = ref('')
const canTrend = computed(() => props.demo || session.allows('dashboard:read'))
const allows = (permission: string, roles?: ('ADMIN' | 'OPS' | 'FARMER' | 'REGULATOR')[]) =>
  props.demo ? true : session.allows(permission, roles)
let timer: ReturnType<typeof setInterval> | undefined
let generation = 0

const stats: { key: keyof Summary; label: string; unit: string; link: string; permission: string; accent?: 'featured' | 'alert' }[] = [
  { key: 'parkCount', label: '覆盖园区', unit: '个', link: '/plots', permission: 'plot:read' },
  { key: 'plotArea', label: '地块面积', unit: '亩', link: '/plots', permission: 'plot:read' },
  { key: 'onlineDevices', label: '在线设备', unit: '台', link: '/devices', permission: 'device:read', accent: 'featured' },
  { key: 'activeAlerts', label: '活动告警', unit: '条', link: '/alerts', permission: 'alert:read', accent: 'alert' },
  { key: 'totalYield', label: '累计采收', unit: 'kg', link: '/harvests', permission: 'harvest:read' },
]

const quickWorkflows = [
  { label: '地块档案', path: '/plots', permission: 'plot:read' },
  { label: '设备档案', path: '/devices', permission: 'device:read' },
  { label: '远程控制', path: '/controls', permission: 'device:control' },
  { label: '农资库存', path: '/materials', permission: 'material:read' },
  { label: '采收批次', path: '/harvests', permission: 'harvest:read' },
  { label: '溯源发布', path: '/traces', permission: 'trace:read' },
  { label: '环境报表', path: '/reports/environment', permission: 'report:read' },
]

const visibleWorkflows = computed(() => quickWorkflows.filter(item => allows(item.permission)))

const taskRate = computed(() => summary.value?.taskTotal ? Math.round(summary.value.taskCompleted * 100 / summary.value.taskTotal) : 0)
const taskPending = computed(() => summary.value ? Math.max(0, summary.value.taskTotal - summary.value.taskCompleted) : null)
const plotNames = computed(() => new Map(plots.value.map(plot => [Number(plot.id), String(plot.name)])))

const trendSummary = computed(() => {
  const vals = points.value.map(p => p.value).filter((v): v is number => v !== null && Number.isFinite(v))
  if (!vals.length) return null
  const sum = vals.reduce((acc, v) => acc + v, 0)
  return {
    avg: Number((sum / vals.length).toFixed(1)),
    max: Number(Math.max(...vals).toFixed(1)),
    min: Number(Math.min(...vals).toFixed(1)),
  }
})

const mapPoints = computed(() => {
  const rows = plots.value.filter(plot => plot.longitude != null && plot.latitude != null
    && (!activeFilters.value.plotId || plot.id === activeFilters.value.plotId))
  const longitudes = rows.map(plot => Number(plot.longitude))
  const latitudes = rows.map(plot => Number(plot.latitude))
  const west = Math.min(...longitudes)
  const east = Math.max(...longitudes)
  const south = Math.min(...latitudes)
  const north = Math.max(...latitudes)
  return rows.map(plot => ({
    id: Number(plot.id),
    name: String(plot.name),
    longitude: Number(plot.longitude),
    latitude: Number(plot.latitude),
    left: east === west ? 50 : 12 + 76 * (Number(plot.longitude) - west) / (east - west),
    top: north === south ? 50 : 12 + 76 * (north - Number(plot.latitude)) / (north - south),
  }))
})
const selectedPoint = ref<Row | null>(null)

function buildDemoData(plotId: number | undefined, metricCode: string) {
  const demoPlots: Row[] = [
    { id: 1, name: '一号连栋玻璃温室', longitude: 118.782, latitude: 32.041 },
    { id: 2, name: '二号智能水肥大棚', longitude: 118.795, latitude: 32.036 },
    { id: 3, name: '三号生态露天果园', longitude: 118.771, latitude: 32.029 },
  ]
  const summaries: Record<string, Summary> = {
    all: { parkCount: 1, plotArea: 480, onlineDevices: 18, activeAlerts: 3, totalYield: 12480, taskTotal: 34, taskCompleted: 28 },
    1: { parkCount: 1, plotArea: 180, onlineDevices: 7, activeAlerts: 2, totalYield: 5320, taskTotal: 14, taskCompleted: 12 },
    2: { parkCount: 1, plotArea: 165, onlineDevices: 6, activeAlerts: 1, totalYield: 4290, taskTotal: 11, taskCompleted: 9 },
    3: { parkCount: 1, plotArea: 135, onlineDevices: 5, activeAlerts: 0, totalYield: 2870, taskTotal: 9, taskCompleted: 7 },
  }
  const offset = plotId === 1 ? 0.8 : plotId === 2 ? -0.6 : plotId === 3 ? -1.4 : 0
  const curves: Record<string, number[]> = {
    AIR_TEMP: [18.4, 18.1, 17.8, 17.6, 18.0, 19.2, 20.8, 22.4, 24.1, 25.3, 26.2, 26.8, 27.1, 26.6, 25.8, 24.7, 23.4, 22.2, 21.1, 20.4, 19.8, 19.3, 18.9, 18.6],
    AIR_HUMIDITY: [76, 77, 79, 80, 78, 74, 70, 66, 62, 59, 57, 56, 58, 60, 63, 66, 69, 71, 73, 75, 76, 77, 78, 77],
    SOIL_MOISTURE: [42.1, 41.8, 41.5, 41.2, 40.9, 44.6, 46.8, 46.3, 45.7, 45.0, 44.3, 43.7, 43.1, 42.5, 42.0, 45.8, 46.4, 45.9, 45.2, 44.6, 44.1, 43.7, 43.4, 43.0],
    WATER_PH: [6.72, 6.71, 6.73, 6.74, 6.72, 6.68, 6.65, 6.67, 6.70, 6.74, 6.76, 6.75, 6.73, 6.71, 6.69, 6.70, 6.72, 6.74, 6.75, 6.73, 6.72, 6.71, 6.70, 6.72],
  }
  const baseValues = curves[metricCode] ?? curves.AIR_TEMP!
  const now = new Date()
  now.setMinutes(0, 0, 0)
  const demoPoints: Point[] = baseValues.map((val, idx) => {
    const dt = new Date(now.getTime() - (23 - idx) * 3600_000)
    const adjusted = metricCode === 'WATER_PH' ? Number((val + offset * 0.05).toFixed(2)) : Number((val + offset).toFixed(1))
    const iso = new Date(dt.getTime() - dt.getTimezoneOffset() * 60000).toISOString().slice(0, 19)
    return { time: iso, value: adjusted }
  })
  const allAlerts: Row[] = [
    { id: 101, level: 'CRITICAL', plotId: 1, message: '温湿度传感器 SIM-SENSOR-01 空气温度 27.9 °C 超过上限阈值 26.0 °C', occurredAt: '2026-12-08T10:18:00' },
    { id: 102, level: 'WARNING', plotId: 2, message: '灌溉水泵 SIM-PUMP-02 连续运行 45 分钟，建议复核水肥管网压力', occurredAt: '2026-12-08T09:42:00' },
    { id: 103, level: 'WARNING', plotId: 1, message: '东区土壤含水量回落至 39.2%，接近自动滴灌触发下限', occurredAt: '2026-12-08T08:55:00' },
    { id: 104, level: 'INFO', plotId: 3, message: '三号果园气象站完成例行校准，当前采集质量均为有效', occurredAt: '2026-12-08T07:30:00' },
  ]
  const filteredAlerts = plotId ? allAlerts.filter(a => a.plotId === plotId) : allAlerts
  return {
    plots: demoPlots,
    summary: summaries[plotId ? String(plotId) : 'all'] ?? summaries.all!,
    points: demoPoints,
    alerts: filteredAlerts,
  }
}

async function load(refresh = false) {
  if (props.demo) {
    const demo = buildDemoData(activeFilters.value.plotId, activeFilters.value.metricCode)
    plots.value = demo.plots
    summary.value = demo.summary
    points.value = demo.points
    alerts.value = demo.alerts
    updated.value = new Date().toLocaleTimeString('zh-CN')
    return
  }
  if (refresh && (busy.value || document.hidden)) return
  const attempt = ++generation
  busy.value = true
  warning.value = ''
  try {
    const filters = activeFilters.value
    const dates = refresh && screen ? dateRange() : filters
    const reportParams = { plotId: filters.plotId, metricCode: filters.metricCode,
      startTime: isoTime(dates.startTime), endTime: isoTime(dates.endTime) }
    const [statsData, trendData, alertData, plotData] = await Promise.all([
      get<Summary>(screen ? '/screen/summary' : '/dashboard/summary', { plotId: filters.plotId }),
      canTrend.value ? get<Point[]>('/dashboard/trends', reportParams) : Promise.resolve([]),
      session.allows('alert:read') ? page('/alerts', { plotId: filters.plotId, pageSize: 6 }) : Promise.resolve(null),
      session.allows('plot:read') && (screen || !refresh) ? all('/plots') : Promise.resolve(plots.value),
    ])
    if (attempt !== generation) return
    summary.value = statsData
    points.value = trendData
    alerts.value = alertData?.records ?? []
    plots.value = plotData
    updated.value = new Date().toLocaleTimeString('zh-CN')
  } catch (problem) {
    if (attempt === generation) warning.value = (problem as Error).message
  } finally {
    if (attempt === generation) busy.value = false
  }
}

function apply() {
  activeFilters.value = { plotId: selectedPlot.value, metricCode: metric.value, ...range.value }
  selectedPoint.value = null
  void load()
}

function selectMetric(code: string) {
  metric.value = code
  apply()
}

function handleDemoLink(event: MouseEvent, title: string) {
  if (!props.demo) return
  event.preventDefault()
  ElMessage.info(`当前为首页 UI 样例，确认设计后将继续重写「${title}」页面`)
}

onMounted(() => {
  void load()
  if (screen) timer = setInterval(() => void load(true), 30_000)
})
onUnmounted(() => { generation++; clearInterval(timer) })
</script>

<template>
  <div class="dashboard" :class="screen ? 'screen-mode' : 'home-dashboard'">
    <template v-if="screen">
      <header class="screen-header">
        <div>
          <div class="screen-title-row">
            <h1>智慧农业可视化大屏</h1>
            <span class="screen-live-badge"><i class="screen-live-dot" aria-hidden="true" />LIVE · 30s 自动同步</span>
          </div>
          <p class="screen-subtitle">实时汇聚园区环境趋势、设备在线态势、地块坐标分布与农事执行进度。</p>
        </div>
        <div class="button-row dashboard-actions">
          <span v-if="updated" class="mono-timestamp" role="status">更新于 {{ updated }}{{ warning ? ' · 更新失败' : '' }}</span>
          <el-button :loading="busy" @click="load()">刷新数据</el-button>
          <router-link class="screen-back-pill" :to="landingPage()">← 返回工作台</router-link>
        </div>
      </header>

      <form class="screen-toolbar" aria-label="筛选园区数据" @submit.prevent="apply">
        <div class="screen-toolbar-left">
          <el-select
            v-if="allows('plot:read')"
            v-model="selectedPlot"
            class="screen-plot-select"
            popper-class="ds-select-popper"
            clearable
            filterable
            placeholder="全部授权地块"
            aria-label="地块"
            @change="apply"
          >
            <el-option v-for="plot in plots" :key="String(plot.id)" :label="String(plot.name)" :value="Number(plot.id)" />
          </el-select>
          <div v-if="canTrend" class="screen-metric-pills" role="tablist" aria-label="趋势指标">
            <button
              v-for="code in metricCodes"
              :key="code"
              type="button"
              role="tab"
              class="screen-metric-pill"
              :class="{ active: metric === code }"
              :aria-selected="metric === code"
              @click="selectMetric(code)"
            >
              {{ labels[code] }}
            </button>
          </div>
        </div>
        <el-button type="primary" native-type="submit" :loading="busy">查询</el-button>
      </form>

      <p v-if="warning" class="status-message error" role="alert">
        {{ warning }} <el-button link type="primary" @click="load()">重试</el-button>
      </p>

      <section class="screen-kpi-strip" aria-label="园区概览" v-loading="busy && !summary">
        <section
          v-for="stat in stats"
          :key="stat.key"
          class="screen-kpi-card"
          :class="{ 'is-featured': stat.accent === 'featured' }"
        >
          <h2>{{ stat.label }}</h2>
          <div class="screen-kpi-value">
            <strong>{{ summary ? summary[stat.key].toLocaleString('zh-CN') : '—' }}</strong>
            <span>{{ stat.unit }}</span>
          </div>
        </section>
      </section>

      <div class="dashboard-grid">
        <section v-if="canTrend" class="panel section-card trend-panel">
          <header class="section-heading">
            <div>
              <h2>{{ labels[activeFilters.metricCode] }}趋势</h2>
              <p>近 24 小时按整点聚合均值</p>
            </div>
            <span v-if="trendSummary" class="screen-trend-meta">
              均值 {{ trendSummary.avg }} · 高 {{ trendSummary.max }} · 低 {{ trendSummary.min }}
            </span>
          </header>
          <TrendChart
            :points="points"
            :label="labels[activeFilters.metricCode] ?? ''"
            :unit="metricUnits[activeFilters.metricCode] ?? ''"
            :dark="false"
          />
        </section>

        <section class="panel section-card task-panel">
          <header class="section-heading">
            <div>
              <h2>农事进度</h2>
              <p>已完成农事工单占比</p>
            </div>
          </header>
          <div class="progress-number">
            <strong>{{ summary ? taskRate + '%' : '—' }}</strong>
            <span class="mono-timestamp">{{ summary?.taskCompleted ?? 0 }} / {{ summary?.taskTotal ?? 0 }} 项</span>
          </div>
          <div class="progress-track" role="progressbar" :aria-valuenow="taskRate" aria-valuemin="0" aria-valuemax="100" aria-label="农事工单完成率">
            <div class="progress-fill" :style="{ width: `${taskRate}%` }" />
          </div>
          <dl class="details task-details">
            <div><dt>工单总数</dt><dd>{{ summary?.taskTotal ?? '—' }}</dd></div>
            <div><dt>已完成</dt><dd>{{ summary?.taskCompleted ?? '—' }}</dd></div>
          </dl>
        </section>

        <section class="panel section-card map-panel">
          <header class="section-heading">
            <div>
              <h2>地块分布</h2>
              <p>按档案经纬度绘制 · 上北下南，点击标记查看坐标</p>
            </div>
          </header>
          <div v-if="mapPoints.length" class="plot-grid">
            <span class="plot-compass" aria-hidden="true">N ↑</span>
            <button
              v-for="point in mapPoints"
              :key="String(point.id)"
              class="map-dot"
              :class="{ selected: selectedPoint?.id === point.id }"
              type="button"
              :title="String(point.name)"
              :style="{ left: `${point.left}%`, top: `${point.top}%` }"
              @click="selectedPoint = point"
            >
              {{ point.name }}
            </button>
          </div>
          <div v-else class="empty-state">暂无可绘制的地块坐标</div>
          <p v-if="selectedPoint" class="point-caption">
            {{ selectedPoint.name }} · {{ selectedPoint.longitude }}, {{ selectedPoint.latitude }}
          </p>
        </section>

        <section v-if="allows('alert:read')" class="panel section-card recent-panel">
          <header class="section-heading">
            <div>
              <h2>近期告警</h2>
              <p>最新设备与环境异常事件</p>
            </div>
          </header>
          <div v-if="!alerts.length" class="empty-state short">暂无告警记录</div>
          <ul v-else class="activity-list">
            <li v-for="alert in alerts" :key="String(alert.id)">
              <el-tag :type="tone(alert.level)">{{ display(alert.level) }}</el-tag>
              <span>{{ alert.message }}</span>
              <time :datetime="String(alert.occurredAt ?? '')">{{ display(alert.occurredAt) }}</time>
            </li>
          </ul>
        </section>
      </div>
    </template>

    <template v-else>
      <!-- Editorial Hero Heading -->
      <header class="home-hero">
        <div class="home-hero-copy">
          <div class="home-hero-title-row">
            <h1>运营工作台</h1>
            <span class="ds-badge-new">实时监测</span>
          </div>
          <p>统一掌握授权地块的环境走势、设备在线态势、告警动态与农事执行进度。</p>
        </div>
        <div class="home-hero-actions">
          <span v-if="updated" class="mono-timestamp" role="status">
            更新于 {{ updated }}{{ warning ? ' · 更新失败' : '' }}
          </span>
          <button type="button" class="ds-btn-outline-sm" :disabled="busy" @click="load()">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M16 10a6 6 0 11-1.76-4.24L16 7.5M16 4v3.5h-3.5" />
            </svg>
            <span>{{ busy ? '刷新中' : '刷新数据' }}</span>
          </button>
        </div>
      </header>

      <!-- Perplexity Composer-Style Query & Metric Surface -->
      <form class="ds-composer" aria-label="筛选园区数据" @submit.prevent="apply">
        <div class="composer-top">
          <div v-if="allows('plot:read')" class="composer-field composer-plot">
            <span class="composer-field-label">地块范围</span>
            <el-select
              v-model="selectedPlot"
              clearable
              filterable
              placeholder="全部授权地块"
              aria-label="地块"
              popper-class="ds-select-popper"
              @change="apply"
            >
              <el-option v-for="plot in plots" :key="String(plot.id)" :label="String(plot.name)" :value="Number(plot.id)" />
            </el-select>
          </div>
          <div v-if="canTrend" class="composer-time">
            <TimeRange v-model:start="range.startTime" v-model:end="range.endTime" />
          </div>
        </div>

        <div class="composer-bar">
          <div v-if="canTrend" class="ds-mode-toggle" role="tablist" aria-label="环境监测指标">
            <button
              v-for="code in metricCodes"
              :key="code"
              type="button"
              role="tab"
              :aria-selected="metric === code"
              class="mode-segment"
              :class="{ 'mode-segment-active': metric === code }"
              @click="selectMetric(code)"
            >
              {{ labels[code] }}
            </button>
          </div>
          <button type="submit" class="ds-btn-primary-sm" :disabled="busy">
            <span>{{ busy ? '查询中…' : '应用筛选' }}</span>
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M4 10h12M11 5l5 5-5 5" />
            </svg>
          </button>
        </div>
      </form>

      <p v-if="warning" class="ds-alert-banner" role="alert">
        <span>{{ warning }}</span>
        <button type="button" class="ds-inline-link" @click="load()">重试</button>
      </p>

      <!-- KPI Metric Strip -->
      <section class="kpi-strip" aria-label="园区概览" v-loading="busy && !summary">
        <article
          v-for="stat in stats"
          :key="stat.key"
          class="kpi-card"
          :class="{
            'kpi-card-featured': stat.accent === 'featured',
            'kpi-card-alert': stat.accent === 'alert' && (summary?.activeAlerts ?? 0) > 0,
          }"
        >
          <div class="kpi-head">
            <h2>{{ stat.label }}</h2>
            <span
              v-if="stat.accent === 'featured'"
              class="kpi-status kpi-status-pos"
            >在线</span>
            <span
              v-else-if="stat.accent === 'alert' && (summary?.activeAlerts ?? 0) > 0"
              class="kpi-status kpi-status-neg"
            >待处置</span>
          </div>
          <div class="kpi-figure">
            <strong>{{ summary ? summary[stat.key].toLocaleString('zh-CN') : '—' }}</strong>
            <span>{{ stat.unit }}</span>
          </div>
          <div class="kpi-foot">
            <router-link
              v-if="allows(stat.permission)"
              :to="demo ? '/preview' : stat.link"
              :aria-label="`查看${stat.label}详情`"
              @click="handleDemoLink($event, stat.label)"
            >
              查看详情 <span aria-hidden="true">→</span>
            </router-link>
          </div>
        </article>
      </section>

      <!-- Discover Asymmetric Two-Column Layout (Fluid Main + 336px Right Widget Column) -->
      <div class="discover-layout">
        <div class="discover-main">
          <!-- Environment Trend Card -->
          <section v-if="canTrend" class="ds-widget-card trend-card">
            <header class="card-head">
              <div>
                <h2 class="serif-title">{{ labels[activeFilters.metricCode] }}趋势</h2>
                <p>按小时平均统计有效采集样本</p>
              </div>
              <div class="trend-head-right">
                <div v-if="trendSummary" class="trend-stats" aria-label="区间统计">
                  <span>均值 <b>{{ trendSummary.avg }}</b></span>
                  <span>高 <b>{{ trendSummary.max }}</b></span>
                  <span>低 <b>{{ trendSummary.min }}</b></span>
                </div>
                <router-link
                  v-if="allows('device:read')"
                  :to="demo ? '/preview' : '/monitor'"
                  class="quiet-link"
                  @click="handleDemoLink($event, '环境监测')"
                >
                  环境监测 →
                </router-link>
              </div>
            </header>
            <TrendChart
              :points="points"
              :label="labels[activeFilters.metricCode] ?? ''"
              :unit="metricUnits[activeFilters.metricCode] ?? ''"
            />
          </section>

          <!-- Recent Alerts Editorial Feed (Unboxed, separated by hairlines per DESIGN.md) -->
          <section v-if="allows('alert:read')" class="alerts-feed">
            <header class="feed-section-head">
              <div>
                <h2 class="serif-title">近期告警</h2>
                <p>最新设备运行状态与环境超限记录</p>
              </div>
              <router-link
                :to="demo ? '/preview' : '/alerts'"
                class="quiet-link"
                @click="handleDemoLink($event, '告警中心')"
              >
                全部告警 →
              </router-link>
            </header>

            <div v-if="!alerts.length" class="ds-empty">当前筛选范围内暂无告警记录</div>
            <ul v-else class="editorial-feed-list">
              <li v-for="alert in alerts" :key="String(alert.id)" class="editorial-feed-row">
                <div class="feed-row-main">
                  <div class="feed-row-top">
                    <span class="level-pill" :class="`level-${tone(alert.level)}`">
                      {{ display(alert.level) }}
                    </span>
                    <span v-if="plotNames.has(Number(alert.plotId))" class="plot-chip">
                      {{ plotNames.get(Number(alert.plotId)) }}
                    </span>
                    <time class="mono-time" :datetime="String(alert.occurredAt ?? '')">
                      {{ display(alert.occurredAt) }}
                    </time>
                  </div>
                  <router-link
                    class="feed-row-title"
                    :to="demo ? '/preview' : `/alerts/${alert.id}`"
                    @click="handleDemoLink($event, '告警详情')"
                  >
                    {{ alert.message }}
                  </router-link>
                </div>
                <router-link
                  class="feed-row-arrow"
                  :to="demo ? '/preview' : `/alerts/${alert.id}`"
                  aria-label="查看告警详情"
                  @click="handleDemoLink($event, '告警详情')"
                >
                  →
                </router-link>
              </li>
            </ul>
          </section>
        </div>

        <!-- 336px Right Widget Column -->
        <aside class="discover-widgets" aria-label="农事与快捷入口">
          <!-- Task Progress Widget -->
          <section class="ds-widget-card progress-widget">
            <header class="widget-head">
              <div>
                <h3>农事进度</h3>
                <p>当期工单完成率</p>
              </div>
              <span class="ds-badge-popular">{{ summary && taskRate >= 80 ? '进展良好' : '执行中' }}</span>
            </header>

            <div class="progress-hero">
              <strong>{{ summary ? `${taskRate}%` : '—' }}</strong>
              <span>{{ summary ? `${summary.taskCompleted} / ${summary.taskTotal} 单` : '加载中' }}</span>
            </div>

            <div
              class="ds-progress-track"
              role="progressbar"
              :aria-valuenow="taskRate"
              aria-valuemin="0"
              aria-valuemax="100"
              aria-label="农事工单完成率"
            >
              <div class="ds-progress-fill" :style="{ width: `${taskRate}%` }" />
            </div>

            <dl class="widget-kv">
              <div><dt>工单总数</dt><dd>{{ summary?.taskTotal ?? '—' }}</dd></div>
              <div><dt>已完成</dt><dd class="kv-positive">{{ summary?.taskCompleted ?? '—' }}</dd></div>
              <div><dt>待执行</dt><dd>{{ taskPending ?? '—' }}</dd></div>
            </dl>

            <router-link
              v-if="allows('task:read')"
              :to="demo ? '/preview' : '/farm-tasks'"
              class="ds-btn-tonal-full"
              @click="handleDemoLink($event, '农事工单')"
            >
              管理农事工单 →
            </router-link>
          </section>

          <!-- Topic Chips Quick Workflow Widget -->
          <section v-if="visibleWorkflows.length" class="ds-widget-card">
            <header class="widget-head">
              <div>
                <h3>快捷入口</h3>
                <p>直达常用台账与远程控制</p>
              </div>
            </header>
            <div class="topic-chip-group">
              <router-link
                v-for="item in visibleWorkflows"
                :key="item.path"
                :to="demo ? '/preview' : item.path"
                class="ds-topic-chip"
                @click="handleDemoLink($event, item.label)"
              >
                {{ item.label }}
              </router-link>
            </div>
          </section>

          <!-- Starter Card: Big Screen Entrance -->
          <router-link
            v-if="allows('screen:read', ['ADMIN', 'OPS', 'REGULATOR'])"
            :to="demo ? '/preview' : '/screen'"
            class="ds-starter-card"
            @click="handleDemoLink($event, '可视化大屏')"
          >
            <div class="starter-top">
              <h3>可视化大屏</h3>
              <span class="ds-badge-new">30s 轮询</span>
            </div>
            <p>全屏展示经纬度地块点位、实时告警流与环境总览。</p>
          </router-link>
        </aside>
      </div>

      <footer class="home-legal-footer">
        <span>智慧农业综合管理平台</span>
        <span aria-hidden="true">·</span>
        <span>运营工作台</span>
      </footer>
    </template>
  </div>
</template>

<style scoped>
/* ==========================================================================
   Home Dashboard — Strictly following DESIGN.md
   Near-white canvas, deep teal-navy ink, graphite committed CTA,
   rationed teal badges, serif editorial headings + calm grotesk controls.
   ========================================================================== */
.home-dashboard {
  color: var(--ds-ink);
  font-family: var(--ds-font-sans);
}

/* Editorial Page Header */
.home-hero {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px 24px;
  margin-bottom: 24px;
}

.home-hero-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.home-hero h1 {
  font-family: var(--ds-font-serif);
  font-size: clamp(30px, 3vw, 36px);
  font-weight: 400;
  line-height: 42px;
  letter-spacing: 0;
  color: var(--ds-ink);
}

.home-hero p {
  margin-top: 6px;
  font-size: 14px;
  line-height: 20px;
  color: var(--ds-ink-muted);
}

.home-hero-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.mono-timestamp {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  line-height: 16px;
  color: var(--ds-ink-subtle);
  font-variant-numeric: tabular-nums;
}

/* Badges (rationed teal per DESIGN.md) */
.ds-badge-new {
  display: inline-flex;
  align-items: center;
  padding: 3px 8px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-accent-tint);
  color: var(--ds-accent);
  font-size: 11px;
  font-weight: 500;
  line-height: 14px;
}

.ds-badge-popular {
  display: inline-flex;
  align-items: center;
  padding: 2px 7px;
  border-radius: var(--ds-radius-sm);
  background: var(--ds-accent-tint);
  color: var(--ds-accent);
  font-size: 12px;
  font-weight: 500;
  line-height: 16px;
}

/* Buttons (button-outline-sm, button-primary-sm, button-tonal-sm) */
.ds-btn-outline-sm {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 12px;
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-md);
  background: var(--ds-canvas);
  color: var(--ds-ink);
  font-size: 14px;
  font-weight: 500;
  line-height: 28px;
  cursor: pointer;
  transition: background-color 0.14s ease;
}

.ds-btn-outline-sm svg {
  width: 15px;
  height: 15px;
  color: var(--ds-ink-muted);
}

.ds-btn-outline-sm:hover:not(:disabled) {
  background: var(--ds-surface-subtle);
}

.ds-btn-outline-sm:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* Committed primary action in Graphite (#252525) */
.ds-btn-primary-sm {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 14px;
  border: 0;
  border-radius: var(--ds-radius-full);
  background: var(--ds-primary);
  color: var(--ds-on-primary);
  font-size: 13px;
  font-weight: 500;
  line-height: 28px;
  cursor: pointer;
  white-space: nowrap;
  transition: opacity 0.14s ease;
}

.ds-btn-primary-sm svg {
  width: 14px;
  height: 14px;
}

.ds-btn-primary-sm:hover:not(:disabled) {
  opacity: 0.88;
}

.ds-btn-primary-sm:disabled {
  background: var(--ds-disabled);
  cursor: not-allowed;
}

.ds-btn-tonal-full {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 32px;
  margin-top: 16px;
  padding: 0 12px;
  border-radius: var(--ds-radius-md);
  background: var(--ds-surface-tonal);
  color: var(--ds-ink);
  font-size: 13px;
  font-weight: 500;
  text-decoration: none;
  transition: background-color 0.14s ease;
}

.ds-btn-tonal-full:hover {
  background: #e1e3e4;
}

/* Perplexity Composer Surface (rounded: 20px, #fff, 1px #d7dbdd) */
.ds-composer {
  margin-bottom: 24px;
  background: var(--ds-surface);
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-composer);
  box-shadow: var(--ds-shadow-1);
  overflow: hidden;
}

.composer-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 16px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--ds-hairline-soft);
}

.composer-field {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.composer-field-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-ink-subtle);
  white-space: nowrap;
}

.composer-plot :deep(.el-select) {
  width: 184px;
}

.composer-plot :deep(.el-select__wrapper) {
  min-height: 32px;
  border-radius: var(--ds-radius-md);
  background: var(--ds-canvas);
  box-shadow: 0 0 0 1px var(--ds-hairline) inset;
  font-size: 13px;
}

.composer-plot :deep(.el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 1px var(--ds-accent) inset;
}

.composer-time {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 14px;
  margin-left: auto;
}

.composer-time :deep(.compact-field) {
  gap: 6px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-ink-subtle);
}

.composer-time :deep(.compact-field input) {
  width: 172px;
  height: 32px;
  padding: 4px 10px;
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-md);
  background: var(--ds-canvas);
  color: var(--ds-ink);
  font-family: var(--ds-font-mono);
  font-size: 12px;
}

.composer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px 12px;
  padding: 10px 14px 10px 16px;
}

/* mode-toggle pill segmented control */
.ds-mode-toggle {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 2px;
  padding: 2px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-toggle-track);
}

.mode-segment {
  height: 32px;
  padding: 0 12px;
  border: 0;
  border-radius: var(--ds-radius-full);
  background: transparent;
  color: var(--ds-ink-muted);
  font-size: 13px;
  font-weight: 400;
  line-height: 20px;
  cursor: pointer;
  transition: background-color 0.14s ease, color 0.14s ease;
}

.mode-segment:hover {
  color: var(--ds-ink);
}

.mode-segment-active {
  background: var(--ds-surface);
  color: var(--ds-ink);
  font-weight: 500;
  box-shadow: 0 0 0 1px rgba(11, 40, 51, 0.08), 0 1px 2px rgba(0, 0, 0, 0.04);
}

.ds-alert-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 20px;
  padding: 10px 14px;
  border: 1px solid rgba(162, 53, 68, 0.22);
  border-radius: var(--ds-radius-md);
  background: var(--ds-negative-tint);
  color: var(--ds-negative);
  font-size: 13px;
}

.ds-inline-link {
  border: 0;
  padding: 0;
  background: transparent;
  color: inherit;
  font-weight: 500;
  text-decoration: underline;
  cursor: pointer;
}

/* 5-Up KPI Metric Strip */
.kpi-strip {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 28px;
}

.kpi-card {
  display: flex;
  flex-direction: column;
  padding: 16px;
  border: 1px solid var(--ds-hairline-soft);
  border-radius: var(--ds-radius-lg);
  background: var(--ds-surface);
  box-shadow: var(--ds-shadow-1);
  min-width: 0;
}

.kpi-card-featured {
  background-color: var(--ds-surface);
  background-image: var(--ds-teal-glow);
  border-color: rgba(50, 184, 198, 0.45);
}

.kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.kpi-head h2 {
  font-size: 13px;
  font-weight: 500;
  line-height: 18px;
  color: var(--ds-ink-muted);
}

.kpi-status {
  font-size: 11px;
  font-weight: 500;
  line-height: 16px;
  padding: 1px 6px;
  border-radius: var(--ds-radius-full);
}

.kpi-status-pos {
  background: var(--ds-positive-tint);
  color: var(--ds-positive);
}

.kpi-status-neg {
  background: var(--ds-negative-tint);
  color: var(--ds-negative);
}

.kpi-figure {
  display: flex;
  align-items: baseline;
  gap: 5px;
  margin: 10px 0 12px;
}

.kpi-figure strong {
  font-size: clamp(24px, 2.2vw, 30px);
  font-weight: 500;
  line-height: 36px;
  letter-spacing: 0;
  color: var(--ds-ink);
  font-variant-numeric: tabular-nums;
}

.kpi-figure span {
  font-size: 12px;
  color: var(--ds-ink-subtle);
}

.kpi-foot {
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--ds-hairline-soft);
}

.kpi-foot a {
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-ink-muted);
  text-decoration: none;
  transition: color 0.14s ease;
}

.kpi-foot a:hover {
  color: var(--ds-ink);
}

/* Discover Two-Column Asymmetric Layout */
.discover-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 336px;
  gap: 32px;
  align-items: start;
}

.discover-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 32px;
}

.discover-widgets {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* Widget Card (DESIGN.md widget-card) */
.ds-widget-card {
  padding: 20px;
  border: 1px solid var(--ds-hairline-soft);
  border-radius: var(--ds-radius-lg);
  background: var(--ds-surface);
  box-shadow: var(--ds-shadow-1);
}

.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px 16px;
  margin-bottom: 12px;
}

.serif-title {
  font-family: var(--ds-font-serif);
  font-size: 22px;
  font-weight: 400;
  line-height: 28px;
  letter-spacing: 0;
  color: var(--ds-ink);
}

.card-head p,
.feed-section-head p {
  margin-top: 3px;
  font-size: 13px;
  line-height: 19px;
  color: var(--ds-ink-muted);
}

.trend-head-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.trend-stats {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 4px 10px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-surface-subtle);
  font-size: 12px;
  color: var(--ds-ink-muted);
}

.trend-stats b {
  font-family: var(--ds-font-mono);
  font-weight: 500;
  color: var(--ds-ink);
  margin-left: 2px;
}

.quiet-link {
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-ink-muted);
  text-decoration: none;
  white-space: nowrap;
}

.quiet-link:hover {
  color: var(--ds-ink);
  text-decoration: underline;
}

.trend-card {
  --trend-label: var(--ds-ink-subtle);
  --trend-line: var(--ds-accent);
  --trend-grid: var(--ds-hairline-soft);
}

.trend-card :deep(.chart canvas) {
  height: 214px;
}

.trend-card :deep(.chart .empty-state) {
  min-height: 214px;
  color: var(--ds-ink-subtle);
}

/* Unboxed Editorial Alerts Feed (DESIGN.md lead-story) */
.alerts-feed {
  padding-top: 24px;
  border-top: 1px solid var(--ds-hairline);
}

.feed-section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.ds-empty {
  padding: 36px 12px;
  text-align: center;
  font-size: 14px;
  color: var(--ds-ink-subtle);
}

.editorial-feed-list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.editorial-feed-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 0;
  border-bottom: 1px solid var(--ds-hairline-soft);
}

.feed-row-main {
  min-width: 0;
  flex: 1;
}

.feed-row-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 6px;
}

.level-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: var(--ds-radius-full);
  font-size: 11px;
  font-weight: 500;
  line-height: 16px;
}

.level-danger {
  background: var(--ds-negative-tint);
  color: var(--ds-negative);
}

.level-warning {
  background: var(--ds-warning-tint);
  color: var(--ds-warning);
}

.level-info,
.level-success {
  background: var(--ds-accent-tint);
  color: var(--ds-accent);
}

.plot-chip {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: var(--ds-radius-sm);
  background: var(--ds-surface-subtle);
  color: var(--ds-ink-muted);
  font-size: 12px;
  line-height: 16px;
}

.mono-time {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-ink-subtle);
}

.feed-row-title {
  display: block;
  font-size: 15px;
  font-weight: 400;
  line-height: 22px;
  color: var(--ds-ink);
  text-decoration: none;
}

.feed-row-title:hover {
  text-decoration: underline;
}

.feed-row-arrow {
  color: var(--ds-ink-subtle);
  text-decoration: none;
  font-size: 15px;
  padding: 4px;
  transition: color 0.14s ease, transform 0.14s ease;
}

.editorial-feed-row:hover .feed-row-arrow {
  color: var(--ds-ink);
  transform: translateX(2px);
}

/* Right Column Widgets */
.progress-widget {
  background-color: var(--ds-surface);
  background-image: var(--ds-teal-glow);
}

.widget-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 14px;
}

.widget-head h3 {
  font-size: 15px;
  font-weight: 500;
  line-height: 20px;
  color: var(--ds-ink);
}

.widget-head p {
  margin-top: 2px;
  font-size: 12px;
  line-height: 16px;
  color: var(--ds-ink-muted);
}

.progress-hero {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
}

.progress-hero strong {
  font-size: 34px;
  font-weight: 500;
  line-height: 38px;
  color: var(--ds-ink);
  font-variant-numeric: tabular-nums;
}

.progress-hero span {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-ink-subtle);
}

.ds-progress-track {
  width: 100%;
  height: 6px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-toggle-track);
  overflow: hidden;
  margin-bottom: 14px;
}

.ds-progress-fill {
  height: 100%;
  border-radius: var(--ds-radius-full);
  background: var(--ds-accent);
  transition: width 0.25s ease;
}

.widget-kv {
  margin: 0;
}

.widget-kv > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid var(--ds-hairline-soft);
  font-size: 13px;
}

.widget-kv > div:last-child {
  border-bottom: 0;
  padding-bottom: 0;
}

.widget-kv dt {
  color: var(--ds-ink-muted);
}

.widget-kv dd {
  margin: 0;
  font-family: var(--ds-font-mono);
  font-weight: 500;
  color: var(--ds-ink);
}

.kv-positive {
  color: var(--ds-positive) !important;
}

/* Topic Chips (DESIGN.md topic-chip) */
.topic-chip-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ds-topic-chip {
  display: inline-flex;
  align-items: center;
  height: 32px;
  padding: 0 12px;
  border: 1px solid var(--ds-hairline-soft);
  border-radius: var(--ds-radius-sm);
  background: var(--ds-surface-subtle);
  color: var(--ds-ink);
  font-size: 13px;
  font-weight: 400;
  text-decoration: none;
  transition: background-color 0.14s ease, border-color 0.14s ease;
}

.ds-topic-chip:hover {
  background: var(--ds-surface-tonal);
  border-color: var(--ds-hairline);
}

/* Starter Card (DESIGN.md starter-card) */
.ds-starter-card {
  display: block;
  padding: 16px;
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-lg);
  background-color: var(--ds-surface-subtle);
  background-image: var(--ds-teal-glow);
  text-decoration: none;
  transition: border-color 0.14s ease, transform 0.14s ease;
}

.ds-starter-card:hover {
  border-color: var(--ds-ink-subtle);
}

.starter-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.starter-top h3 {
  font-size: 14px;
  font-weight: 500;
  line-height: 20px;
  color: var(--ds-ink);
}

.ds-starter-card p {
  font-size: 12px;
  line-height: 17px;
  color: var(--ds-ink-muted);
}

/* Legal Links Footer (DESIGN.md legal-links) */
.home-legal-footer {
  margin-top: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ds-ink-subtle);
}

@media (max-width: 1120px) {
  .kpi-strip {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .discover-layout {
    grid-template-columns: minmax(0, 1fr) 296px;
    gap: 24px;
  }
}

@media (max-width: 960px) {
  .discover-layout {
    grid-template-columns: 1fr;
  }

  .composer-time {
    margin-left: 0;
  }
}

@media (max-width: 640px) {
  .kpi-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .composer-plot,
  .composer-plot :deep(.el-select),
  .composer-time,
  .composer-time :deep(.compact-field),
  .composer-time :deep(.compact-field input) {
    width: 100%;
  }

  .ds-btn-primary-sm {
    width: 100%;
    justify-content: center;
  }
}
</style>
