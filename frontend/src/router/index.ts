import { createRouter, createWebHistory } from 'vue-router'
import type { Role } from '../api/auth'
import { useSession } from '../stores/session'
import { administrators, controllers, operators, resources } from '../views/resources'

const ResourceView = () => import('../views/ResourceView.vue')
const DashboardView = () => import('../views/DashboardView.vue')
const PublicTraceView = () => import('../views/PublicTraceView.vue')
const screenRoles: Role[] = ['ADMIN', 'OPS', 'REGULATOR']
const productionRoles: Role[] = ['ADMIN', 'FARMER', 'REGULATOR']

interface NavigationItem { path: string; title: string; permission: string; resource?: string; roles?: Role[] }

export const navigation: { title: string; items: NavigationItem[] }[] = [
  { title: '运营概览', items: [
    { path: '/dashboard', title: '工作台', permission: 'dashboard:read' },
    { path: '/screen', title: '可视化大屏', permission: 'screen:read', roles: screenRoles },
  ] },
  { title: '设备与环境', items: [
    { path: '/plots', resource: 'plots', permission: 'plot:read' },
    { path: '/devices', resource: 'devices', permission: 'device:read' },
    { path: '/monitor', title: '环境监测', permission: 'device:read' },
    { path: '/controls', resource: 'controls', permission: 'device:control', roles: controllers },
    { path: '/control-commands', resource: 'commands', permission: 'device:control', roles: controllers },
    { path: '/alerts', resource: 'alerts', permission: 'alert:read' },
    { path: '/alert-thresholds', resource: 'thresholds', permission: 'alert:threshold', roles: operators },
    { path: '/reports/environment', title: '环境报表', permission: 'report:read' },
  ] },
  { title: '农业生产', items: [
    { path: '/farm-tasks', resource: 'tasks', permission: 'task:read' },
    { path: '/materials', resource: 'materials', permission: 'material:read', roles: ['ADMIN', 'FARMER'] as Role[] },
    { path: '/material-movements', resource: 'movements', permission: 'material:read', roles: ['ADMIN', 'FARMER'] as Role[] },
    { path: '/harvests', resource: 'harvests', permission: 'harvest:read', roles: productionRoles },
    { path: '/traces', resource: 'traces', permission: 'trace:read', roles: productionRoles },
  ] },
  { title: '系统管理', items: [
    { path: '/system/users', resource: 'users', permission: 'user:read', roles: administrators },
    { path: '/system/roles', resource: 'roles', permission: 'role:read', roles: administrators },
    { path: '/system/audit-logs', resource: 'audits', permission: 'audit:read', roles: administrators },
  ] },
].map(group => ({
  ...group,
  items: group.items.map(item => ({ ...item, title: item.title ?? resources[item.resource ?? '']?.title ?? '' })),
}))

const views = {
  '/dashboard': DashboardView,
  '/screen': DashboardView,
  '/monitor': () => import('../views/MonitorView.vue'),
  '/reports/environment': () => import('../views/ReportView.vue'),
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/dashboard' },
    { path: '/login', component: () => import('../views/LoginView.vue'), meta: { title: '账号登录', public: true } },
    { path: '/trace/:traceCode?', component: PublicTraceView, meta: { title: '产品溯源查询', public: true } },
    { path: '/unavailable', component: () => import('../views/MessageView.vue'), meta: { title: '服务暂不可用', public: true } },
    {
      path: '/',
      component: () => import('../views/WorkspaceLayout.vue'),
      children: [
        ...navigation.flatMap(group => group.items).map(item => ({
          path: item.path,
          component: views[item.path as keyof typeof views] ?? ResourceView,
          meta: { title: item.title, resource: item.resource, permission: item.permission, roles: item.roles },
        })),
        { path: '/farm-tasks/:id/execute', component: ResourceView,
          meta: { title: '工单执行', resource: 'tasks', permission: 'task:execute', roles: ['FARMER'] } },
        { path: '/alerts/:id', component: ResourceView,
          meta: { title: '告警详情', resource: 'alerts', permission: 'alert:read' } },
        { path: '/profile', component: () => import('../views/ProfileView.vue'), meta: { title: '个人中心' } },
        { path: '/forbidden', component: () => import('../views/MessageView.vue'), meta: { title: '无访问权限' } },
        { path: '/:pathMatch(.*)*', component: () => import('../views/MessageView.vue'), meta: { title: '页面不存在' } },
      ],
    },
  ],
})

export function landingPage() {
  const session = useSession()
  return navigation.flatMap(group => group.items).find(item => session.allows(item.permission, item.roles))?.path ?? '/profile'
}

export function safeReturn(value: unknown) {
  return typeof value === 'string' && /^\/(?![\/\\])/.test(value) && !value.startsWith('/login')
    && !value.startsWith('/unavailable') ? value : landingPage()
}

router.beforeEach(async to => {
  if (to.meta.public && to.path !== '/login') return true
  const session = useSession()
  try {
    await session.restore()
  } catch (problem) {
    if ((problem as { status?: number }).status !== 401) {
      return { path: '/unavailable', query: { next: to.fullPath } }
    }
    session.clear()
  }
  if (to.path === '/login') return session.authenticated ? landingPage() : true
  if (!session.authenticated) return { path: '/login', query: { next: to.fullPath } }
  if (!session.allows(to.meta.permission as string | undefined, to.meta.roles as Role[] | undefined)) {
    return to.path === '/dashboard' ? landingPage() : '/forbidden'
  }
  return true
})

router.afterEach(to => {
  document.title = `${String(to.meta.title ?? '智慧农业')} · 智慧农业综合管理平台`
})

export default router
