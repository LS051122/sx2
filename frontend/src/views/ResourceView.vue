<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, shallowRef } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import FieldInput from '../components/FieldInput.vue'
import TraceShare from '../components/TraceShare.vue'
import { all, get, mutate, page } from '../api/resources'
import type { Params, Row } from '../api/resources'
import type { Action, Column, Field, Option, Rules } from './resources'
import { resources } from './resources'
import { dateField, display, isoTime, tone } from '../utils/display'
import { requestId } from '../utils/request'
import { useSession } from '../stores/session'

const route = useRoute()
const session = useSession()
const config = resources[String(route.meta.resource)]!
const rows = shallowRef<Row[]>([])
const total = ref(0)
const current = ref(1)
const size = ref(10)
const keyword = ref('')
const filter = reactive<Row>({})
const loadedFilter = ref<Params>({})
const loading = ref(false)
const error = ref('')
const formError = ref('')
const filterError = ref('')
const detailError = ref('')
const detail = shallowRef<Row | null>(null)
const detailOpen = ref(false)
const detailLoading = ref(false)
const detailId = ref<unknown>()
const isDetailRoute = route.params.id !== undefined
const formOpen = ref(false)
const saving = ref(false)
const formTitle = ref('')
const formFields = shallowRef<Field[]>([])
const form = reactive<Row>({})
const formOptions = reactive<Record<string, Option[]>>({})
const filterOptions = reactive<Record<string, Option[]>>({})
const optionsBusy = ref(false)
const resultOpen = ref(false)
const result = shallowRef<Row | null>(null)
const resultType = ref<'command' | 'batch'>('command')
const commandLoading = ref(false)
const commandError = ref('')
let submit: ((values: Row) => Promise<unknown>) | null = null
let generation = 0
let formGeneration = 0
let detailGeneration = 0
let poll: ReturnType<typeof setInterval> | undefined
let active = true
const readOptions = new Map<string, Promise<Row[]>>()
const attemptIds = new Map<string, string>()

const can = (rules?: Rules) => !!rules && session.allows(rules.permission, rules.roles)
const canEdit = (row: Row) => can(config.edit) && (config.edit?.when?.(row) ?? true)
const actions = (row: Row) => (config.actions ?? []).filter(action => can(action) && (action.when?.(row) ?? true))
const toolbar = computed(() => (config.toolbar ?? []).filter(can))
const detailFields = computed(() => [...config.columns, ...(config.details ?? [])])

function format(row: Row, column: Column) {
  const value = display(row[column.key], !column.literal)
  return value !== '—' && column.unit ? `${value} ${column.unit}` : value
}

async function lookup(field: Field) {
  const source = field.lookup
  if (!source) return Promise.resolve(field.options ?? [])
  const key = JSON.stringify([source.path, source.params])
  let promise = readOptions.get(key)
  if (!promise) {
    promise = source.array ? get<Row[]>(source.path) : all(source.path, source.params)
    readOptions.set(key, promise)
    void promise.catch(() => readOptions.delete(key))
  }
  const farmers = source.farmerOnly && session.allows('role:read') ? await all('/roles') : null
  const data = await promise
  return data.filter(record => (!source.filter || source.filter(record))
    && (!farmers || farmers.some(role => role.id === record.roleId && role.code === 'FARMER'))).map(record => ({
    label: `${display(record[source.label], false)}${source.value ? ` · ${record[source.value]}` : ` (#${record.id})`}`,
    value: record[source.value ?? 'id'] as string | number,
  }))
}

async function applyFilters() {
  const next: Params = { ...config.params, keyword: keyword.value.trim() || undefined }
  for (const field of config.filters ?? []) {
    const val = filter[field.key]
    if (val !== undefined && val !== null && val !== '') next[field.key] = val as string | number
  }
  loadedFilter.value = next
  current.value = 1
  await load()
}

function resetFilters() {
  keyword.value = ''
  for (const key of Object.keys(filter)) delete filter[key]
  void applyFilters()
}

async function load(silent = false) {
  if (silent && (loading.value || formOpen.value || detailOpen.value || resultOpen.value)) return
  const attempt = ++generation
  if (!silent) loading.value = true
  error.value = ''
  try {
    const response = await page(config.path, { ...loadedFilter.value, pageNum: current.value, pageSize: size.value })
    if (attempt !== generation) return
    total.value = response.total
    if (!response.records.length && current.value > 1 && response.total <= (current.value - 1) * size.value) {
      current.value = Math.max(1, Math.ceil(response.total / size.value))
      return void load()
    }
    rows.value = response.records
  } catch (problem) {
    if (attempt === generation) error.value = (problem as Error).message
  } finally {
    if (attempt === generation) loading.value = false
  }
}

async function openDetails(row: Row) {
  detailId.value = row.id
  detailOpen.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  const attempt = ++detailGeneration
  try {
    const item = config.detail ? await get<Row>(`${config.path}/${row.id}`) : row
    if (attempt === detailGeneration) detail.value = item
  } catch (problem) {
    if (attempt === detailGeneration) detailError.value = (problem as Error).message
  } finally {
    if (attempt === detailGeneration) detailLoading.value = false
  }
}

async function openEditor(row?: Row) {
  if (!config.form || (row && !canEdit(row))) return
  const fields = config.form.filter(field => !row || !field.createOnly)
  const values = row ?? {}
  const path = row ? `${config.path}/${row.id}` : config.path
  await openForm(row ? '编辑记录' : '新增记录', fields, values, data => mutate(row ? 'put' : 'post', path, data))
}

async function openForm(title: string, fields: Field[], values: Row, onSave: (values: Row) => Promise<unknown>) {
  formTitle.value = title
  formFields.value = fields
  formError.value = ''
  submit = onSave
  for (const key of Object.keys(form)) delete form[key]
  for (const key of Object.keys(formOptions)) delete formOptions[key]
  for (const field of fields) {
    const value = values[field.key] ?? field.initial ?? (field.multiple ? [] : '')
    form[field.key] = field.type === 'datetime-local' && value
      ? dateField(new Date(String(value))) : Array.isArray(value) ? [...value] : value
  }
  const attempt = ++formGeneration
  formOpen.value = true
  optionsBusy.value = true
  try {
    const results = await Promise.all(fields.filter(field => field.lookup).map(async field =>
      [field.key, await lookup(field)] as const))
    if (attempt === formGeneration) Object.assign(formOptions, Object.fromEntries(results))
  } catch (problem) {
    if (attempt === formGeneration) formError.value = `选项加载失败。${(problem as Error).message}`
  } finally {
    if (attempt === formGeneration) optionsBusy.value = false
  }
}

function formPayload() {
  const payload: Row = {}
  for (const field of formFields.value) {
    const value = form[field.key]
    if (value === undefined || value === null || value === '') {
      if (!field.optional) throw new Error(`请填写${field.label}`)
      payload[field.key] = null
    } else if (field.type === 'number') {
      payload[field.key] = Number(value)
    } else if (field.type === 'datetime-local') {
      payload[field.key] = isoTime(String(value))
    } else {
      payload[field.key] = value
    }
  }
  return payload
}

async function saveForm() {
  if (!submit || saving.value) return
  formError.value = ''
  saving.value = true
  try {
    await submit(formPayload())
    formOpen.value = false
    ElMessage.success('操作已提交')
    await updated()
  } catch (problem) {
    formError.value = (problem as Error).message
  } finally {
    saving.value = false
  }
}

async function updated() {
  readOptions.clear()
  await load()
  if (detailOpen.value && detailId.value) await openDetails({ id: detailId.value })
}

async function perform(action: Action, row: Row) {
  const path = action.endpoint(row)
  const execute = async (values: Row) => {
    const data = { ...action.defaults?.(row), ...values }
    const key = JSON.stringify([path, data])
    if (action.requestId) {
      const existing = attemptIds.get(key)
      data.requestId = existing ?? requestId()
      attemptIds.set(key, String(data.requestId))
    }
    const response = await mutate<Row>(action.method ?? 'post', path, Object.keys(data).length ? data : undefined)
    attemptIds.delete(key)
    if (action.result) {
      resultType.value = action.result
      result.value = response
      commandError.value = ''
      resultOpen.value = true
    }
  }
  if (action.fields?.length) {
    await openForm(action.label, action.fields, {}, execute)
    return
  }
  if (saving.value) return
  saving.value = true
  try {
    await ElMessageBox.confirm(`确认${action.label}？`, action.label, {
      confirmButtonText: '确认', cancelButtonText: '返回', type: 'warning',
    })
    await execute({})
    ElMessage.success('操作已提交')
    if (action.method === 'delete') detailOpen.value = false
    await updated()
  } catch (problem) {
    if (problem instanceof Error) ElMessage.error(problem.message)
  } finally {
    saving.value = false
  }
}

async function refreshCommand() {
  if (!resultOpen.value || resultType.value !== 'command' || result.value?.status !== 'PENDING' || commandLoading.value) return
  commandLoading.value = true
  try {
    result.value = await get<Row>(`/control-commands/${result.value.id}`)
    commandError.value = ''
  } catch (problem) {
    commandError.value = (problem as Error).message
  } finally {
    commandLoading.value = false
  }
}

onMounted(() => {
  if (route.query.deviceId && config.path === '/control-commands') filter.deviceId = Number(route.query.deviceId)
  if (isDetailRoute) void openDetails({ id: route.params.id })
  else void applyFilters()
  for (const field of config.filters ?? []) {
    if (field.lookup) void lookup(field).then(options => { filterOptions[field.key] = options })
      .catch(problem => { filterError.value = (problem as Error).message })
  }
  if (config.live) {
    let ticks = 0
    poll = setInterval(() => {
      if (!active || document.hidden) return
      void refreshCommand()
      if (++ticks % 5 === 0) {
        if (detailOpen.value && config.path === '/control-commands' && detail.value?.status === 'PENDING') {
          void get<Row>(`${config.path}/${detail.value.id}`).then(row => {
            if (detail.value?.id === row.id && detailOpen.value) detail.value = row
          }).catch(() => {})
        } else if (!isDetailRoute) void load(true)
      }
    }, 1500)
  }
})

onUnmounted(() => {
  active = false
  generation++
  detailGeneration++
  formGeneration++
  clearInterval(poll)
})
function isMonoKey(key: string) {
  return /(code|No|Id|At|Time|Date|id)$/.test(key)
}
</script>

<template>
  <header class="page-heading">
    <div><h1>{{ config.title }}</h1><p>{{ config.description }}</p></div>
    <div v-if="!isDetailRoute" class="button-row">
      <el-button v-for="action in toolbar" :key="action.label" :disabled="saving"
        @click="perform(action, {})">{{ action.label }}</el-button>
      <el-button v-if="can(config.create)" type="primary" @click="openEditor()">新增记录</el-button>
    </div>
    <router-link v-else class="rv-pill-link" :to="config.path">← 返回列表</router-link>
  </header>

  <section v-if="!isDetailRoute" class="panel section-card rv-panel">
    <form v-if="config.keyword || config.filters?.length" class="filters rv-filters" @submit.prevent="applyFilters">
      <input v-if="config.keyword" v-model="keyword" class="rv-keyword" :placeholder="config.keyword" :aria-label="config.keyword" maxlength="100" />
      <FieldInput v-for="field in config.filters" :key="field.key" v-model="filter[field.key]"
        :field="{ ...field, optional: true }" :options="filterOptions[field.key]" />
      <el-button native-type="submit" :loading="loading">查询</el-button>
      <el-button link @click="resetFilters">重置</el-button>
    </form>
    <p v-if="filterError" class="status-message" role="status">筛选选项加载失败。{{ filterError }}</p>
    <div v-if="error" class="status-message error" role="alert">
      {{ error }} <el-button link type="primary" @click="load()">重试</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无符合条件的记录">
      <el-table-column v-for="column in config.columns" :key="column.key" :label="column.label" min-width="108" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag v-if="column.badge" :type="tone(row[column.key])" effect="light" disable-transitions>
            {{ format(row, column) }}
          </el-tag>
          <span v-else :class="{ 'rv-mono': isMonoKey(column.key) }">{{ format(row, column) }}</span>
          <el-tag v-if="config.path === '/devices' && column.key === 'code' && String(row.code).toUpperCase().startsWith('SIM-')"
            class="sim-label" size="small" type="info" effect="plain">模拟</el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="config.detail || config.edit || config.actions?.length" label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <div class="table-actions">
            <el-button link type="primary" @click="openDetails(row)">详情</el-button>
            <el-button v-if="canEdit(row)" link type="primary" @click="openEditor(row)">编辑</el-button>
            <el-button v-for="action in actions(row)" :key="action.label" link :type="action.danger ? 'danger' : 'primary'"
              :disabled="saving" @click="perform(action, row)">{{ action.label }}</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>
    <div class="pagination">
      <el-pagination v-model:current-page="current" v-model:page-size="size" :page-sizes="[10, 20, 50, 100]"
        :total="total" layout="total, sizes, prev, pager, next" @current-change="load()" @size-change="current = 1; load()" />
    </div>
  </section>

  <el-drawer v-model="detailOpen" title="记录详情" size="min(600px, 100%)">
    <section v-loading="detailLoading" class="drawer-content">
      <p v-if="detailError" class="status-message error" role="alert">{{ detailError }}</p>
      <template v-if="detail">
        <dl class="details">
          <div v-for="column in detailFields" :key="column.key">
            <dt>{{ column.label }}</dt><dd :class="{ 'rv-mono': isMonoKey(column.key) }">{{ format(detail, column) }}</dd>
          </div>
        </dl>
        <div class="button-row">
          <el-button v-if="canEdit(detail)" @click="openEditor(detail)">编辑记录</el-button>
          <el-button v-for="action in actions(detail)" :key="action.label" :disabled="saving" @click="perform(action, detail)">
            {{ action.label }}
          </el-button>
          <router-link v-if="config.path === '/devices' && session.allows('device:read')" class="rv-pill-link" :to="`/monitor?deviceId=${detail.id}`">查看监测 ↗</router-link>
        </div>
        <TraceShare v-if="config.path === '/traces' && detail.status === 'PUBLISHED'" :code="String(detail.traceCode)" />
      </template>
    </section>
  </el-drawer>

  <el-dialog v-model="formOpen" :title="formTitle" width="min(580px, 94vw)" :close-on-click-modal="false" :before-close="done => { if (!saving) done() }">
    <form class="field-stack" @submit.prevent="saveForm">
      <label v-for="field in formFields" :key="field.key" class="field">
        <span>{{ field.label }} <small v-if="field.optional">选填</small></span>
        <FieldInput v-model="form[field.key]" :field="field" :options="formOptions[field.key]"
          :disabled="saving || (optionsBusy && !!field.lookup)" />
      </label>
      <p v-if="formError" class="status-message error" role="alert">{{ formError }}</p>
      <div class="button-row dialog-footer">
        <el-button :disabled="saving" @click="formOpen = false">返回</el-button>
        <el-button type="primary" native-type="submit" :loading="saving" :disabled="optionsBusy">确认提交</el-button>
      </div>
    </form>
  </el-dialog>

  <el-dialog v-model="resultOpen" :title="resultType === 'batch' ? '批量受理结果' : '控制命令结果'" width="min(620px, 94vw)">
    <template v-if="result && resultType === 'command'">
      <dl class="details">
        <div><dt>命令编号</dt><dd class="rv-mono">{{ result.id }}</dd></div>
        <div><dt>当前状态</dt><dd><el-tag :type="tone(result.status)">{{ display(result.status) }}</el-tag></dd></div>
        <div><dt>结果说明</dt><dd>{{ result.reason || (result.status === 'PENDING' ? '正在等待设备回执' : '—') }}</dd></div>
      </dl>
      <p v-if="commandError" class="status-message error" role="alert">{{ commandError }}</p>
      <router-link class="rv-pill-link rv-result-link" to="/control-commands">查看命令记录 →</router-link>
    </template>
    <template v-else-if="result">
      <el-table :data="result.results" empty-text="暂无结果">
        <el-table-column prop="deviceId" label="设备" />
        <el-table-column label="受理状态"><template #default="{ row }">{{ row.accepted ? '已受理' : '未受理' }}</template></el-table-column>
        <el-table-column prop="commandId" label="命令编号" />
        <el-table-column prop="message" label="说明" min-width="170" />
      </el-table>
      <router-link class="rv-pill-link rv-result-link" to="/control-commands">查看命令记录 →</router-link>
    </template>
  </el-dialog>
</template>


<style scoped>
.rv-panel {
  display: grid;
  gap: 14px;
}

.rv-filters {
  padding: 10px 12px;
  border-radius: 14px;
  border: 1px solid var(--ds-hairline-soft);
  background: var(--ds-canvas);
}

.rv-keyword {
  min-width: 220px;
}

.rv-mono {
  font-family: var(--ds-font-mono);
  font-variant-numeric: tabular-nums;
  font-size: 13px;
  color: var(--ds-ink-secondary);
}

.rv-pill-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-ink-primary);
  font-size: 13px;
  font-weight: 500;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.rv-pill-link:hover {
  background: var(--ds-surface-muted);
  border-color: var(--ds-ink-tertiary);
}

.rv-result-link {
  margin-top: 14px;
}

.sim-label {
  margin-left: 6px;
}
</style>
