<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { useRoute } from 'vue-router'
import { all, get, page } from '../api/resources'
import type { Row } from '../api/resources'
import { useSession } from '../stores/session'
import { dateRange, display, isoTime, labels, metricCodes, metricUnits, tone } from '../utils/display'
import TrendChart from '../components/TrendChart.vue'
import type { Point } from '../components/TrendChart.vue'
import TimeRange from '../components/TimeRange.vue'
import { landingPage } from '../router'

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
const screen = route.path === '/screen'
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
const canTrend = session.allows('dashboard:read')
let timer: ReturnType<typeof setInterval> | undefined
let generation = 0

const stats: { key: keyof Summary; label: string; unit: string; link: string; permission: string }[] = [
  { key: 'parkCount', label: '覆盖园区', unit: '个', link: '/plots', permission: 'plot:read' },
  { key: 'plotArea', label: '地块面积', unit: '亩', link: '/plots', permission: 'plot:read' },
  { key: 'onlineDevices', label: '在线设备', unit: '台', link: '/devices', permission: 'device:read' },
  { key: 'activeAlerts', label: '活动告警', unit: '条', link: '/alerts', permission: 'alert:read' },
  { key: 'totalYield', label: '累计采收', unit: 'kg', link: '/harvests', permission: 'harvest:read' },
]
const taskRate = computed(() => summary.value?.taskTotal ? Math.round(summary.value.taskCompleted * 100 / summary.value.taskTotal) : 0)
const plotNames = computed(() => new Map(plots.value.map(plot => [Number(plot.id), String(plot.name)])))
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

async function load(refresh = false) {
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
      canTrend ? get<Point[]>('/dashboard/trends', reportParams) : Promise.resolve([]),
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

onMounted(() => {
  void load()
  if (screen) timer = setInterval(() => void load(true), 30_000)
})
onUnmounted(() => { generation++; clearInterval(timer) })
</script>

<template>
  <div class="dashboard" :class="screen ? 'screen-mode' : 'home-dashboard'">
    <header class="page-heading">
      <div>
        <h1>{{ screen ? '智慧农业可视化大屏' : '运营工作台' }}</h1>
        <p>{{ screen ? '园区环境、地块分布与生产进度' : '查看地块的环境监测、设备状态与农事进度。' }}</p>
      </div>
      <div class="button-row dashboard-actions">
        <span v-if="updated" class="muted update-time" role="status">更新于 {{ updated }}{{ warning ? ' · 更新失败' : '' }}</span>
        <el-button :loading="busy" @click="load()">刷新</el-button>
        <router-link v-if="screen" :to="landingPage()">返回工作台</router-link>
        <router-link v-else-if="session.allows('screen:read', ['ADMIN','OPS','REGULATOR'])" class="screen-link" to="/screen">打开大屏 <span aria-hidden="true">↗</span></router-link>
      </div>
    </header>
    <form class="filters dashboard-filter" aria-label="筛选园区数据" @submit.prevent="apply">
      <el-select v-if="session.allows('plot:read')" v-model="selectedPlot" clearable filterable placeholder="全部授权地块" aria-label="地块">
        <el-option v-for="plot in plots" :key="String(plot.id)" :label="String(plot.name)" :value="Number(plot.id)" />
      </el-select>
      <el-select v-if="canTrend" v-model="metric" aria-label="趋势指标">
        <el-option v-for="code in metricCodes" :key="code" :label="labels[code]" :value="code" />
      </el-select>
      <TimeRange v-if="canTrend && !screen" v-model:start="range.startTime" v-model:end="range.endTime" />
      <el-button class="apply-filter" type="primary" native-type="submit" :loading="busy">查询</el-button>
    </form>
    <p v-if="warning" class="status-message error" role="alert">{{ warning }} <el-button link type="primary" @click="load()">重试</el-button></p>

    <section class="stat-grid" aria-label="园区概览" v-loading="busy && !summary">
      <section v-for="stat in stats" :key="stat.key" class="stat-card">
        <h2>{{ stat.label }}</h2>
        <div><strong>{{ summary ? summary[stat.key].toLocaleString('zh-CN') : '—' }}</strong><span>{{ stat.unit }}</span></div>
        <router-link v-if="!screen && session.allows(stat.permission)" :to="stat.link"
          :aria-label="`查看${stat.label}详情`">查看详情 <span aria-hidden="true">→</span></router-link>
      </section>
    </section>

    <div class="dashboard-grid">
      <section v-if="canTrend" class="panel section-card trend-panel">
        <header class="section-heading">
          <div><h2>环境趋势</h2><p>{{ labels[activeFilters.metricCode] }} · 按小时平均</p></div>
          <router-link v-if="!screen && session.allows('device:read')" to="/monitor">环境监测 →</router-link>
        </header>
        <TrendChart :points="points" :label="labels[activeFilters.metricCode] ?? ''"
          :unit="metricUnits[activeFilters.metricCode] ?? ''" :dark="screen" />
      </section>
      <section class="panel section-card task-panel">
        <header class="section-heading">
          <div><h2>农事进度</h2><p>已完成工单占比</p></div>
          <router-link v-if="!screen && session.allows('task:read')" to="/farm-tasks">管理工单 →</router-link>
        </header>
        <div class="progress-number"><strong>{{ summary ? taskRate + '%' : '—' }}</strong></div>
        <progress :value="taskRate" max="100" aria-label="农事工单完成率" />
        <dl class="details task-details">
          <div><dt>工单总数</dt><dd>{{ summary?.taskTotal ?? '—' }}</dd></div>
          <div><dt>已完成</dt><dd>{{ summary?.taskCompleted ?? '—' }}</dd></div>
        </dl>
      </section>
      <section v-if="screen" class="panel section-card map-panel">
        <header class="section-heading"><div><h2>地块分布</h2><p>按档案经纬度绘制 · 上北下南</p></div></header>
        <div v-if="mapPoints.length" class="plot-grid">
          <button v-for="point in mapPoints" :key="String(point.id)" class="map-dot" type="button" :title="String(point.name)"
            :style="{ left: `${point.left}%`, top: `${point.top}%` }" @click="selectedPoint = point">{{ point.name }}</button>
        </div>
        <div v-else class="empty-state">暂无可绘制的地块坐标</div>
        <p v-if="selectedPoint" class="point-caption">{{ selectedPoint.name }} · {{ selectedPoint.longitude }}, {{ selectedPoint.latitude }}</p>
      </section>
      <section v-if="session.allows('alert:read')" class="panel section-card recent-panel">
        <header class="section-heading">
          <div><h2>近期告警</h2><p>最新设备与环境事件</p></div>
          <router-link v-if="!screen" to="/alerts">告警中心 →</router-link>
        </header>
        <div v-if="!alerts.length" class="empty-state short">暂无告警记录</div>
        <ul v-else class="activity-list">
          <li v-for="alert in alerts" :key="String(alert.id)">
            <el-tag :type="tone(alert.level)" :disable-transitions="!screen">{{ display(alert.level) }}</el-tag>
            <div v-if="!screen" class="alert-summary">
              <router-link :to="`/alerts/${alert.id}`">{{ alert.message }}</router-link>
              <span v-if="plotNames.has(Number(alert.plotId))" class="muted">{{ plotNames.get(Number(alert.plotId)) }}</span>
            </div>
            <span v-else>{{ alert.message }}</span>
            <time :datetime="String(alert.occurredAt ?? '')">{{ display(alert.occurredAt) }}</time>
          </li>
        </ul>
      </section>
    </div>
  </div>
</template>

<style scoped>
.home-dashboard .page-heading {
  align-items: flex-end;
  gap: 16px 24px;
  margin-bottom: 24px;
}

.home-dashboard h1 {
  font: 400 clamp(30px, 3vw, 40px) / 1.18 var(--home-heading-font);
  letter-spacing: 0;
}

.home-dashboard .page-heading p {
  margin-top: 8px;
  font-size: 14px;
  line-height: 22px;
}

.dashboard-actions .update-time {
  font-variant-numeric: tabular-nums;
}

.home-dashboard .dashboard-actions {
  gap: 8px;
}

.home-dashboard .dashboard-actions .muted {
  margin-right: 4px;
  font-size: 12px;
}

.home-dashboard .dashboard-actions .el-button,
.home-dashboard .screen-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  min-height: 32px;
  padding-inline: 12px;
  border: 1px solid var(--home-line);
  border-radius: 8px;
  background: var(--home-canvas);
  color: var(--ink);
  font-size: 14px;
  font-weight: 500;
  text-decoration: none;
}

.home-dashboard .dashboard-actions .el-button:not(.is-disabled):hover,
.home-dashboard .screen-link:hover {
  background: var(--home-subtle);
}

.home-dashboard :is(.stat-card, .section-card) a {
  color: var(--ink);
  text-decoration: none;
}

.home-dashboard :is(.stat-card, .section-card) a:hover {
  text-decoration: underline;
}

.home-dashboard .dashboard-filter {
  gap: 8px 12px;
  margin-bottom: 24px;
  padding: 12px 16px;
  border: 1px solid var(--home-line);
  border-radius: 20px;
  background: var(--paper);
}

.home-dashboard .dashboard-filter > .el-select {
  min-width: 126px;
  max-width: 190px;
}

.home-dashboard .dashboard-filter :deep(.el-select__wrapper) {
  min-height: 32px;
  border-radius: 8px;
  box-shadow: 0 0 0 1px var(--home-line) inset;
}

.home-dashboard .dashboard-filter :deep(.el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 1px var(--home-accent) inset;
}

.home-dashboard .dashboard-filter :deep(.compact-field input) {
  width: 178px;
  height: 32px;
  padding: 4px 8px;
  border-color: var(--home-line);
  font-size: 13px;
}

.home-dashboard .apply-filter {
  margin-left: auto;
  min-width: 68px;
  --el-button-text-color: var(--home-canvas);
  --el-button-bg-color: var(--home-action);
  --el-button-border-color: var(--home-action);
}

.home-dashboard .stat-grid {
  gap: 12px;
  margin-bottom: 24px;
}

.home-dashboard .stat-card {
  padding: 16px;
  border: 1px solid var(--home-line-soft);
  box-shadow: 0 1px 2px #0b283306;
}

.home-dashboard .stat-card h2 {
  font-weight: 500;
  letter-spacing: 0;
  line-height: 20px;
}

.home-dashboard .stat-card > div {
  column-gap: 6px;
  row-gap: 0;
  margin: 8px 0;
}

.home-dashboard .stat-card strong,
.home-dashboard .progress-number strong {
  color: var(--ink);
  font-size: clamp(26px, 2.45vw, 34px);
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0;
}

.home-dashboard .stat-card a {
  margin-top: 0;
  font-size: 12px;
}

.home-dashboard .dashboard-grid {
  grid-template-columns: minmax(0, 2fr) minmax(225px, 1fr);
  gap: 24px;
}

.home-dashboard .section-card {
  padding: 16px 20px;
  border-color: var(--home-line-soft);
  border-radius: 12px;
  box-shadow: 0 1px 2px #0b283306;
}

.home-dashboard .section-heading {
  align-items: baseline;
  gap: 8px;
}

.home-dashboard .section-heading h2 {
  font-size: 16px;
  font-weight: 500;
  letter-spacing: 0;
  line-height: 24px;
}

.home-dashboard .section-heading p {
  margin-top: 2px;
  font-size: 13px;
  line-height: 20px;
}

.home-dashboard .trend-panel {
  --trend-label: var(--muted);
  --trend-line: var(--home-accent);
  --trend-grid: var(--home-line-soft);
}

.home-dashboard :deep(.chart canvas) {
  height: 178px;
}

.home-dashboard :deep(.chart .empty-state) {
  min-height: 196px;
}

.home-dashboard .task-panel progress {
  height: 8px;
}

.home-dashboard .task-panel progress::-webkit-progress-bar {
  background: var(--home-tonal);
}

.home-dashboard .task-panel progress::-webkit-progress-value {
  background: var(--home-accent);
}

.home-dashboard .task-panel progress::-moz-progress-bar {
  background: var(--home-accent);
}

.home-dashboard .recent-panel {
  background: transparent;
  border: 0;
  border-top: 1px solid var(--home-line);
  border-radius: 0;
  padding: 16px 0 0;
  box-shadow: none;
}

.home-dashboard .activity-list li {
  gap: 12px;
  padding-block: 10px;
}

.home-dashboard .activity-list time {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.home-dashboard .activity-list :deep(.el-tag) {
  border-radius: 9999px;
}

.home-dashboard .activity-list :deep(.el-tag--info) {
  --el-tag-bg-color: var(--home-accent-tint);
  --el-tag-border-color: transparent;
  --el-tag-text-color: var(--home-accent);
}

.home-dashboard .activity-list :deep(.el-tag--warning) {
  --el-tag-bg-color: #f8f0df;
  --el-tag-border-color: transparent;
  --el-tag-text-color: #765315;
}

.home-dashboard .activity-list :deep(.el-tag--danger) {
  --el-tag-bg-color: #faebed;
  --el-tag-border-color: transparent;
  --el-tag-text-color: #a23544;
}

.alert-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 2px 12px;
  overflow-wrap: anywhere;
}

.alert-summary .muted {
  font-size: 12px;
}

@media (max-width: 1150px) {
  .home-dashboard .dashboard-filter :deep(.compact-field input) {
    width: 158px;
  }
}

@media (max-width: 1024px) {
  .home-dashboard .stat-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .home-dashboard .apply-filter {
    margin-left: 0;
  }
}

@media (max-width: 768px) {
  .home-dashboard .dashboard-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .home-dashboard .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .home-dashboard .dashboard-filter {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .home-dashboard .dashboard-filter > .el-select {
    width: 100%;
    min-width: 0;
    max-width: none;
  }

  .home-dashboard .dashboard-filter :deep(.compact-field) {
    grid-column: 1 / -1;
  }

  .home-dashboard .dashboard-filter :deep(.compact-field input) {
    flex: 1;
    width: auto;
  }

  .home-dashboard .apply-filter {
    grid-column: 1 / -1;
  }
}
</style>
