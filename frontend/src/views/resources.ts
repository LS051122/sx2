import type { Role } from '../api/auth'
import type { Params, Row } from '../api/resources'
import { labels, metricCodes } from '../utils/display'

export const administrators: Role[] = ['ADMIN']
export const operators: Role[] = ['ADMIN', 'OPS']
const producers: Role[] = ['ADMIN', 'FARMER']
export const controllers: Role[] = ['ADMIN', 'OPS', 'FARMER']
const taskTypes = ['IRRIGATION', 'FERTILIZATION', 'PEST_CONTROL', 'INSPECTION', 'HARVEST']
const taskStatuses = ['DRAFT', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED']
const deviceTypes = ['SENSOR', 'PUMP', 'FAN', 'CURTAIN', 'LIGHT']
const alertStatuses = ['NEW', 'ACKNOWLEDGED', 'RESOLVED', 'ARCHIVED']
const roleCodes = ['ADMIN', 'OPS', 'FARMER', 'REGULATOR']

export interface Option { label: string; value: string | number | boolean }
export interface Lookup {
  path: string
  label: string
  value?: string
  array?: boolean
  params?: Params
  filter?: (row: Row) => boolean
  farmerOnly?: boolean
}
export interface Field {
  key: string
  label: string
  type?: 'number' | 'textarea' | 'password' | 'datetime-local' | 'date' | 'select' | 'boolean' | 'url'
  optional?: boolean
  multiple?: boolean
  options?: Option[]
  lookup?: Lookup
  createOnly?: boolean
  initial?: unknown
  step?: number
  max?: number
}
export interface Column { key: string; label: string; badge?: boolean; literal?: boolean; unit?: string }
export interface Rules { permission: string; roles?: Role[] }
export interface Action extends Rules {
  label: string
  endpoint: (row: Row) => string
  method?: 'post' | 'put' | 'delete'
  when?: (row: Row) => boolean
  fields?: Field[]
  defaults?: (row: Row) => Row
  requestId?: boolean
  result?: 'command' | 'batch'
  danger?: boolean
}
export interface Resource {
  title: string
  description: string
  path: string
  columns: Column[]
  detail?: boolean
  details?: Column[]
  keyword?: string
  filters?: Field[]
  params?: Params
  form?: Field[]
  create?: Rules
  edit?: Rules & { when?: (row: Row) => boolean }
  actions?: Action[]
  toolbar?: Action[]
  live?: boolean
}

const word = (key: string, label: string, max = 100): Field => ({ key, label, max })
const memo = (key: string, label: string, max = 1000): Field => ({ key, label, type: 'textarea', max })
const num = (key: string, label: string, step = 1, optional = false): Field => ({ key, label, type: 'number', step, optional })
const col = (key: string, label: string, badge = false): Column => ({ key, label, badge })
const literal = (key: string, label: string): Column => ({ key, label, literal: true })
const options = (codes: string[]): Option[] => codes.map(value => ({ value, label: labels[value] ?? value }))
const select = (key: string, label: string, choices: string[], multiple = false): Field =>
  ({ key, label, type: 'select', options: options(choices), multiple })
const ref = (key: string, label: string, path: string, text: string, multiple = false): Field =>
  ({ key, label, type: 'select', lookup: { path, label: text }, multiple })
const flag = (key: string, label: string, yes: string, no: string, initial = false): Field =>
  ({ key, label, initial, type: 'boolean', options: [{ label: yes, value: true }, { label: no, value: false }] })
const rule = (permission: string, roles: Role[] = administrators): Rules => ({ permission, roles })
const status = (value: string) => (row: Row) => row.status === value
const base = (row: Row, path: string) => `${path}/${row.id}`
const remove = (path: string, rules: Rules): Action =>
  ({ ...rules, label: '删除', endpoint: row => base(row, path), method: 'delete', danger: true })
const id = col('id', '编号')
const plotId = col('plotId', '地块')
const deviceId = col('deviceId', '设备')
const state = col('status', '状态', true)
const metric = col('metricCode', '指标')
const reason = (label: string, max = 500) => memo('reason', label, max)
const plotField = ref('plotId', '地块', '/plots', 'name')
const deviceField = ref('deviceId', '设备', '/devices', 'name')
const farmerField = (key: string, label: string): Field => ({
  ...ref(key, label, '/users', 'realName'),
  lookup: { path: '/users', label: 'realName', filter: row => row.enabled === true, farmerOnly: true },
})
const plotFilter: Field = { ...plotField, optional: true }
const editDevice = rule('device:write', operators)
const writeTask = rule('task:write')
const doTask = rule('task:execute', ['FARMER'])
const alertWrite = rule('alert:write', operators)
const tracePublish = rule('trace:publish')

export const resources: Record<string, Resource> = {
  plots: {
    title: '地块管理', description: '管理地块位置、作物及生产责任人。', path: '/plots', detail: true,
    keyword: '搜索地块或作物', filters: [plotFilter],
    columns: [id, literal('name', '地块名称'), literal('cropType', '作物'), { ...col('area', '面积'), unit: '亩' },
      literal('location', '位置'), col('farmerId', '负责人'), state],
    details: [col('longitude', '经度'), col('latitude', '纬度'), col('updatedAt', '更新时间')],
    form: [word('name', '地块名称', 50), word('cropType', '作物类别', 50), num('area', '面积（亩）', .01),
      word('location', '地块位置', 200), farmerField('farmerId', '地块负责人'),
      num('longitude', '经度', .000001, true), num('latitude', '纬度', .000001, true)],
    create: rule('plot:write'), edit: rule('plot:write'), actions: [remove('/plots', rule('plot:write'))],
  },
  devices: {
    title: '设备档案', description: '维护设备档案、所属地块和采集指标。', path: '/devices', detail: true, live: true,
    keyword: '搜索设备名称或编码', filters: [plotFilter, select('type', '设备类型', deviceTypes),
      select('status', '在线状态', ['ONLINE', 'OFFLINE'])],
    columns: [id, literal('code', '设备编码'), literal('name', '设备名称'), plotId, col('type', '类型'),
      col('onlineStatus', '在线状态', true), col('runStatus', '运行状态', true), col('locked', '已锁定')],
    details: [col('metricCodes', '支持指标'), col('lastSeenAt', '最近心跳')],
    form: [word('code', '设备编码', 50), word('name', '设备名称', 50), plotField,
      select('type', '设备类型', deviceTypes), select('metricCodes', '采集指标', metricCodes, true)],
    create: editDevice, edit: editDevice, actions: [remove('/devices', editDevice)],
  },
  controls: {
    title: '远程控制', description: '按设备发起启停，回执和最终结果可在命令记录查看。',
    path: '/devices', detail: true, live: true, keyword: '搜索设备名称或编码',
    filters: [plotFilter, select('type', '设备类型', deviceTypes.filter(type => type !== 'SENSOR')),
      select('status', '在线状态', ['ONLINE', 'OFFLINE'])],
    columns: [literal('name', '设备名称'), literal('code', '设备编码'), plotId, col('type', '类型'),
      col('onlineStatus', '在线状态', true), col('runStatus', '运行状态', true), col('locked', '已锁定'),
      col('lastSeenAt', '最近心跳')],
    actions: [
      ...['START', 'STOP'].map((action): Action => ({
        ...rule('device:control', controllers), label: labels[action]!, endpoint: row => base(row, '/devices') + '/control',
        when: row => row.type !== 'SENSOR' && row.onlineStatus === 'ONLINE' && row.runStatus !== 'FAULT' && !row.locked,
        defaults: () => ({ action }), requestId: true, result: 'command',
      })),
      ...[true, false].map((locked): Action => ({
        ...rule('device:lock', operators), label: locked ? '安全锁定' : '解除锁定', method: 'put',
        endpoint: row => base(row, '/devices') + '/lock', when: row => row.locked !== locked && row.type !== 'SENSOR',
        defaults: () => ({ locked }), fields: [reason('锁定或解锁原因', 200)],
      })),
    ],
    toolbar: [{
      ...rule('device:control', operators), label: '批量启停', endpoint: () => '/device-controls/batch',
      requestId: true, result: 'batch',
      fields: [{
        ...ref('deviceIds', '选择设备（最多 20 台）', '/devices', 'name', true),
        lookup: { path: '/devices', label: 'name', filter: row => row.type !== 'SENSOR' },
      }, select('action', '操作', ['START', 'STOP'])],
    }],
  },
  commands: {
    title: '命令记录', description: '查询启停历史、设备回执及失败原因。超时后请现场核对设备状态。',
    path: '/control-commands', detail: true, live: true, keyword: '搜索设备或命令',
    filters: [{ ...deviceField, optional: true }],
    columns: [id, deviceId, col('action', '动作'), state, col('operatorId', '操作者'),
      col('createdAt', '受理时间'), col('finishedAt', '完成时间'), literal('reason', '结果说明')],
    details: [literal('requestId', '请求编号')],
  },
  tasks: {
    title: '农事工单', description: '从计划、派发到执行结果，跟踪农事生产进度。', path: '/farm-tasks', detail: true,
    keyword: '搜索工单标题', filters: [plotFilter, select('status', '工单状态', taskStatuses)],
    columns: [id, literal('title', '工单标题'), plotId, col('type', '工单类型'), state,
      col('assigneeId', '执行人'), col('plannedStart', '计划开始'), col('plannedEnd', '计划结束')],
    details: [literal('description', '任务说明'), col('actualStart', '实际开始'), col('actualEnd', '实际结束'),
      { ...col('workHours', '填报工时'), unit: '小时' }, literal('result', '执行结果')],
    form: [word('title', '工单标题'), plotField, select('type', '工单类型', taskTypes),
      { key: 'plannedStart', label: '计划开始', type: 'datetime-local' }, { key: 'plannedEnd', label: '计划结束', type: 'datetime-local' },
      memo('description', '任务说明')],
    create: writeTask, edit: { ...writeTask, when: status('DRAFT') },
    actions: [
      { ...writeTask, label: '派发', when: status('DRAFT'), endpoint: row => base(row, '/farm-tasks') + '/assign',
        fields: [farmerField('assigneeId', '执行农户')] },
      { ...doTask, label: '开始', when: status('ASSIGNED'), endpoint: row => base(row, '/farm-tasks') + '/start' },
      { ...doTask, label: '提交完成', when: status('IN_PROGRESS'), endpoint: row => base(row, '/farm-tasks') + '/complete',
        fields: [num('workHours', '实际工时（小时）', .1), memo('result', '执行结果')] },
      { ...writeTask, label: '取消', when: row => ['DRAFT', 'ASSIGNED', 'IN_PROGRESS'].includes(String(row.status)),
        endpoint: row => base(row, '/farm-tasks') + '/cancel', fields: [reason('取消原因')], danger: true },
    ],
  },
  alerts: {
    title: '告警中心', description: '查看设备和环境异常，按状态完成确认、处置和归档。', path: '/alerts', detail: true,
    keyword: '搜索告警内容', filters: [plotFilter, select('status', '告警状态', alertStatuses),
      select('level', '级别', ['INFO', 'WARNING', 'CRITICAL'])],
    columns: [id, literal('message', '告警内容'), plotId, deviceId, col('type', '类别'), col('level', '级别', true), state,
      col('occurredAt', '发生时间')],
    details: [col('acknowledgedAt', '确认时间'), col('resolvedAt', '处置时间'), col('archivedAt', '归档时间'),
      literal('resolution', '处置说明')],
    actions: [
      { ...alertWrite, label: '确认告警', when: status('NEW'), endpoint: row => base(row, '/alerts') + '/acknowledge' },
      { ...alertWrite, label: '处置告警', when: status('ACKNOWLEDGED'), endpoint: row => base(row, '/alerts') + '/resolve',
        fields: [reason('处置说明')] },
      { ...alertWrite, label: '归档', when: status('RESOLVED'), endpoint: row => base(row, '/alerts') + '/archive' },
    ],
  },
  thresholds: {
    title: '告警阈值', description: '为地块中的监测指标设置上限、下限和启用状态。', path: '/alert-thresholds',
    filters: [plotFilter, select('keyword', '指标', metricCodes)],
    columns: [id, plotId, metric, col('lowerLimit', '下限'), col('upperLimit', '上限'), col('enabled', '已启用', true)],
    form: [plotField, select('metricCode', '指标', metricCodes), num('lowerLimit', '下限', .000001, true),
      num('upperLimit', '上限', .000001, true), flag('enabled', '阈值状态', '启用', '停用', true)],
    create: rule('alert:threshold', operators), edit: rule('alert:threshold', operators),
  },
  materials: {
    title: '农资库存', description: '维护农资字典、库存数量及预警线。', path: '/materials', detail: true,
    keyword: '搜索农资名称', columns: [id, literal('name', '农资名称'), literal('unit', '单位'),
      col('stock', '当前库存'), col('warningStock', '预警库存')],
    form: [word('name', '农资名称', 50), word('unit', '计量单位', 10), num('warningStock', '预警库存', .00000001)],
    create: rule('material:write'), edit: rule('material:write'),
  },
  movements: {
    title: '农资出入库', description: '登记农资出入库并查询地块库存流水。', path: '/material-movements',
    filters: [plotFilter], columns: [id, col('materialId', '农资'), plotId, col('direction', '出入方向', true),
      col('quantity', '数量'), col('operatorId', '操作者'), literal('reason', '事由'), col('createdAt', '登记时间')],
    toolbar: ['IN', 'OUT'].map((direction): Action => ({
      ...rule('material:move', direction === 'IN' ? administrators : producers), label: `登记${labels[direction]}`,
      endpoint: () => '/material-movements', defaults: () => ({ direction }), requestId: true,
      fields: [ref('materialId', '农资', '/materials', 'name'), plotField, num('quantity', '数量', .00000001),
        reason('登记原因', 200)],
    })),
  },
  harvests: {
    title: '采收批次', description: '记录各地块的采收产品、批次和实际产量。', path: '/harvests', detail: true,
    keyword: '搜索批次号或产品', filters: [plotFilter],
    columns: [id, literal('batchNo', '批次号'), literal('productName', '产品名称'), plotId,
      col('harvestDate', '采收日期'), { ...col('yieldKg', '采收产量'), unit: 'kg' }],
    form: [word('batchNo', '批次号', 50), word('productName', '产品名称', 50), plotField,
      { key: 'harvestDate', label: '采收日期', type: 'date' }, num('yieldKg', '采收产量（kg）', .01)],
    create: rule('harvest:write', producers), edit: rule('harvest:write', producers),
  },
  traces: {
    title: '溯源档案', description: '关联采收、工单与设备，发布可扫码查询的产品溯源。', path: '/traces', detail: true,
    keyword: '搜索溯源码', filters: [plotFilter],
    columns: [id, literal('traceCode', '溯源码'), col('harvestId', '采收批次'), state, literal('description', '档案说明')],
    details: [col('taskIds', '关联工单'), col('deviceIds', '关联设备'), literal('testReportUrl', '检测报告')],
    form: [ref('harvestId', '采收批次', '/harvests', 'batchNo'), ref('taskIds', '农事工单', '/farm-tasks', 'title', true),
      ref('deviceIds', '关联设备', '/devices', 'name', true),
      { ...word('testReportUrl', '检测报告地址', 500), type: 'url' }, memo('description', '档案说明')],
    create: rule('trace:write', producers), edit: { ...rule('trace:write', producers), when: status('DRAFT') },
    actions: [
      { ...tracePublish, label: '发布', when: status('DRAFT'), endpoint: row => base(row, '/traces') + '/publish' },
      { ...tracePublish, label: '撤下', when: status('PUBLISHED'), endpoint: row => base(row, '/traces') + '/revoke',
        fields: [reason('撤下原因')], danger: true },
    ],
  },
  users: {
    title: '用户管理', description: '管理账号、角色和可访问地块。', path: '/users', detail: true,
    keyword: '搜索用户名或姓名',
    columns: [id, literal('username', '用户名'), literal('realName', '姓名'), col('roleId', '角色编号'),
      col('plotIds', '授权地块'), col('enabled', '已启用', true)],
    form: [word('username', '用户名', 32), word('realName', '姓名', 50), ref('roleId', '角色', '/roles', 'name'),
      ref('plotIds', '授权地块', '/plots', 'name', true), flag('enabled', '账号状态', '启用', '停用', true),
      { ...word('initialPassword', '初始密码', 64), type: 'password', createOnly: true }],
    create: rule('user:write'), edit: rule('user:write'), actions: [remove('/users', rule('user:write'))],
  },
  roles: {
    title: '角色权限', description: '维护角色名称和可用功能权限。', path: '/roles', detail: true,
    keyword: '搜索角色名称',
    columns: [id, literal('name', '角色名称'), col('code', '角色类型')],
    details: [literal('permissionCodes', '权限码')],
    form: [word('name', '角色名称', 30), select('code', '角色类型', roleCodes, false),
      { key: 'permissionCodes', label: '权限', type: 'select', multiple: true,
        lookup: { path: '/permissions', label: 'name', value: 'code', array: true } }],
    create: rule('role:write'), edit: rule('role:write'),
    actions: [{ ...remove('/roles', rule('role:write')), when: row => Number(row.id) > 4 }],
  },
  audits: {
    title: '操作日志', description: '查看关键业务操作、操作者与记录时间。', path: '/audit-logs',
    keyword: '搜索操作类型或对象', filters: [num('operatorId', '操作者编号', 1, true)],
    columns: [id, col('operatorId', '操作者'), literal('operation', '操作'), literal('targetType', '对象类型'),
      col('targetId', '对象编号'), col('result', '结果', true), col('createdAt', '时间')],
  },
}
