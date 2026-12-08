<script setup lang="ts">
import { onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { all, exportEnvironment, page } from '../api/resources'
import type { Params, Row } from '../api/resources'
import { dateRange, display, isoTime } from '../utils/display'
import { useSession } from '../stores/session'
import TimeRange from '../components/TimeRange.vue'

const session = useSession()
const plots = shallowRef<Row[]>([])
const records = shallowRef<Row[]>([])
const range = ref(dateRange())
const plot = ref<number>()
const params = ref<Params>()
const loading = ref(false)
const exporting = ref(false)
const error = ref('')
const exportError = ref('')
const plotError = ref('')
const number = ref(1)
const size = ref(20)
const total = ref(0)
const statColumns = [['min', '最小值'], ['max', '最大值'], ['avg', '平均值']] as const
let generation = 0

function search() {
  try {
    params.value = { plotId: plot.value, startTime: isoTime(range.value.startTime), endTime: isoTime(range.value.endTime) }
    number.value = 1
    void load()
  } catch (problem) {
    error.value = (problem as Error).message
  }
}

async function load() {
  if (!params.value) return
  const attempt = ++generation
  loading.value = true
  error.value = ''
  exportError.value = ''
  try {
    const data = await page('/reports/environment', { ...params.value, pageNum: number.value, pageSize: size.value })
    if (attempt !== generation) return
    total.value = data.total
    records.value = data.records
  } catch (problem) {
    if (attempt === generation) {
      error.value = (problem as Error).message
      records.value = []
      total.value = 0
    }
  } finally {
    if (attempt === generation) loading.value = false
  }
}

async function download() {
  if (!params.value || exporting.value || loading.value || error.value) return
  exporting.value = true
  exportError.value = ''
  try {
    await exportEnvironment(params.value)
  } catch (problem) {
    exportError.value = (problem as Error).message
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  if (session.allows('plot:read')) void all('/plots').then(rows => { plots.value = rows })
    .catch(problem => { plotError.value = (problem as Error).message })
  search()
})
onUnmounted(() => { generation++ })
</script>

<template>
  <div class="report-view">
    <header class="page-heading">
      <div>
        <h1>环境报表</h1>
        <p>按授权地块、设备与指标统计有效样本，支持导出 XLSX。</p>
      </div>
      <el-button type="primary" :disabled="!params || loading || !!error" :loading="exporting" @click="download">
        导出当前查询
      </el-button>
    </header>

    <section class="panel section-card">
      <header class="section-heading">
        <div>
          <h2>统计明细</h2>
          <p>共 <span class="report-count">{{ total }}</span> 条设备指标汇总</p>
        </div>
      </header>

      <form class="filters compact report-filters" @submit.prevent="search">
        <el-select
          v-if="session.allows('plot:read')"
          v-model="plot"
          popper-class="ds-select-popper"
          clearable
          filterable
          placeholder="全部授权地块"
          aria-label="地块"
        >
          <el-option v-for="item in plots" :key="String(item.id)" :label="String(item.name)" :value="Number(item.id)" />
        </el-select>
        <TimeRange v-model:start="range.startTime" v-model:end="range.endTime" />
        <el-button native-type="submit" :loading="loading">查询</el-button>
      </form>

      <p v-if="plotError || error || exportError" class="status-message error" role="alert">
        {{ error || exportError || plotError }}
      </p>

      <el-table v-loading="loading" :data="records" empty-text="无可统计的设备指标">
        <el-table-column label="地块编号" min-width="100">
          <template #default="{ row }"><span class="mono-cell">{{ row.plotId }}</span></template>
        </el-table-column>
        <el-table-column label="设备编号" min-width="100">
          <template #default="{ row }"><span class="mono-cell">{{ row.deviceId }}</span></template>
        </el-table-column>
        <el-table-column label="指标" min-width="130">
          <template #default="{ row }"><span class="metric-cell">{{ display(row.metricCode) }}</span></template>
        </el-table-column>
        <el-table-column prop="unit" label="单位" min-width="80" />
        <el-table-column label="有效样本" min-width="100" align="right">
          <template #default="{ row }"><span class="mono-cell">{{ row.count }}</span></template>
        </el-table-column>
        <el-table-column v-for="[key, label] in statColumns" :key="key" :label="label" min-width="100" align="right">
          <template #default="{ row }">
            <span class="mono-cell" :class="{ 'value-strong': key === 'avg' }">{{ display(row[key]) }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-model:current-page="number"
          v-model:page-size="size"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="number = 1; load()"
        />
      </div>
    </section>
  </div>
</template>

<style scoped>
.report-view {
  display: grid;
  gap: 18px;
}

.report-count {
  font-family: var(--ds-font-mono);
  color: var(--ds-accent-teal);
  font-weight: 500;
}

.report-filters {
  margin-bottom: 14px;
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

.metric-cell {
  color: var(--ds-ink-primary);
  font-weight: 500;
}
</style>
