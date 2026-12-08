<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { landingPage, navigation } from '../router'
import { useSession } from '../stores/session'
import { display } from '../utils/display'

const props = defineProps<{ demo?: boolean }>()

const session = useSession()
const route = useRoute()
const router = useRouter()
const menuOpen = ref(false)
const railCollapsed = ref(false)
const exiting = ref(false)

const isHomeShell = computed(() => props.demo || route.path !== '/screen')
const pageTitle = computed(() => props.demo ? '运营工作台' : String(route.meta.title ?? '智慧农业'))

const groups = computed(() => {
  if (props.demo) return navigation
  return navigation.map(group => ({
    ...group,
    items: group.items.filter(item => session.allows(item.permission, item.roles)),
  })).filter(group => group.items.length)
})

const currentUser = computed(() => props.demo
  ? { realName: '林致远', role: 'ADMIN' as const }
  : session.user)

const canAccess = (permission: string, roles?: ('ADMIN' | 'OPS' | 'FARMER' | 'REGULATOR')[]) =>
  props.demo ? true : session.allows(permission, roles)

const navIconPaths: Record<string, string[]> = {
  '/dashboard': ['M3 12l2-2m0 0l7-7 7 7M5 10v10a1 1 0 001 1h3m10-11l2 2m-2-2v10a1 1 0 01-1 1h-3m-6 0h6'],
  '/screen': ['M4 5h16a1 1 0 011 1v10a1 1 0 01-1 1H4a1 1 0 01-1-1V6a1 1 0 011-1z', 'M8 21h8', 'M12 17v4'],
  '/plots': ['M3 6l6-3 6 3 6-3v15l-6 3-6-3-6 3V6z', 'M9 3v15', 'M15 6v15'],
  '/devices': ['M9 3v2m6-2v2M9 19v2m6-2v2M5 9H3m2 6H3m18-6h-2m2 6h-2M7 19h10a2 2 0 002-2V7a2 2 0 00-2-2H7a2 2 0 00-2 2v10a2 2 0 002 2z'],
  '/monitor': ['M3 12h4l3-7 4 14 3-7h4'],
  '/controls': ['M12 6V4m0 2a2 2 0 100 4m0-4a2 2 0 110 4m-6 8a2 2 0 100-4m0 4a2 2 0 110-4m0 4v2m0-6V4m6 6v10m6-2a2 2 0 100-4m0 4a2 2 0 110-4m0 4v2m0-6V4'],
  '/control-commands': ['M8 9l3 3-3 3m5 0h3M5 20h14a2 2 0 002-2V6a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z'],
  '/alerts': ['M15 17h5l-1.4-1.4A2 2 0 0118 14.2V11a6 6 0 10-12 0v3.2c0 .5-.2 1-.6 1.4L4 17h5m6 0a3 3 0 11-6 0'],
  '/alert-thresholds': ['M12 3v1m0 16v1m-8-9h1m15 0h1M5.6 5.6l.7.7m12.1 12.1l.7.7M18.4 5.6l-.7.7M6.3 17.7l-.7.7', 'M12 8a4 4 0 100 8 4 4 0 000-8z'],
  '/reports/environment': ['M9 17v-6m4 6V7m4 10v-3M5 21h14a2 2 0 002-2V5a2 2 0 00-2-2H5a2 2 0 00-2 2v14a2 2 0 002 2z'],
  '/farm-tasks': ['M9 5H7a2 2 0 00-2 2v12a2 2 0 002 2h10a2 2 0 002-2V7a2 2 0 00-2-2h-2', 'M9 5a2 2 0 012-2h2a2 2 0 012 2v0a2 2 0 01-2 2h-2a2 2 0 01-2-2z', 'M9 12l2 2 4-4'],
  '/materials': ['M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4'],
  '/material-movements': ['M7 16V4m0 0L3 8m4-4l4 4m6 0v12m0 0l4-4m-4 4l-4-4'],
  '/harvests': ['M12 22v-9m0 0c-3 0-6-2.5-6-6.5C6 4.5 9 3 12 3s6 1.5 6 3.5c0 4-3 6.5-6 6.5z'],
  '/traces': ['M12 4v1m6 11h2m-6 0h-2v4m0-11v3m0 0h.01M12 12h4.01M16 20h4M4 12h4m12 0h.01M5 8h2a1 1 0 001-1V5a1 1 0 00-1-1H5a1 1 0 00-1 1v2a1 1 0 001 1zm12 0h2a1 1 0 001-1V5a1 1 0 00-1-1h-2a1 1 0 00-1 1v2a1 1 0 001 1zM5 20h2a1 1 0 001-1v-2a1 1 0 00-1-1H5a1 1 0 00-1 1v2a1 1 0 001 1z'],
  '/system/users': ['M17 21v-2a4 4 0 00-4-4H5a4 4 0 00-4 4v2', 'M9 11a4 4 0 100-8 4 4 0 000 8z', 'M23 21v-2a4 4 0 00-3-3.87m-4-12a4 4 0 010 7.75'],
  '/system/roles': ['M12 15v2m-6 4h12a2 2 0 002-2v-6a2 2 0 00-2-2H6a2 2 0 00-2 2v6a2 2 0 002 2zm10-10V7a4 4 0 00-8 0v4h8z'],
  '/system/audit-logs': ['M14 2H6a2 2 0 00-2 2v16a2 2 0 002 2h12a2 2 0 002-2V8z', 'M14 2v6h6M16 13H8M16 17H8M10 9H8'],
}

function isItemActive(item: { path: string; resource?: string }) {
  if (props.demo) return item.path === '/dashboard'
  return route.path === item.path || (!!route.meta.resource && route.meta.resource === item.resource)
}

function handleNavClick(event: MouseEvent, item: { path: string; title: string }) {
  menuOpen.value = false
  if (props.demo) {
    event.preventDefault()
    if (item.path !== '/dashboard') {
      ElMessage.info(`当前为首页 UI 样例预览，确认设计风格后将同步重写「${item.title}」页面`)
    }
  }
}

async function logout() {
  if (props.demo) {
    ElMessage.info('当前处于首页 UI 样例预览模式')
    return
  }
  if (exiting.value) return
  exiting.value = true
  try {
    await session.logout()
    await router.replace('/login')
  } catch (problem) {
    ElMessage.error((problem as Error).message)
  } finally {
    exiting.value = false
  }
}
</script>

<template>
  <div
    class="workspace"
    :class="{
      'screen-workspace': route.path === '/screen',
      'home-workspace': isHomeShell,
      'rail-collapsed': isHomeShell && railCollapsed,
    }"
  >
    <div v-if="isHomeShell && menuOpen" class="rail-backdrop" aria-hidden="true" @click="menuOpen = false" />

    <aside v-if="route.path !== '/screen'" class="sidebar" :class="{ 'menu-open': menuOpen }">
      <div v-if="isHomeShell" class="rail-header">
        <router-link class="rail-brand" :to="demo ? '/preview' : landingPage()" @click="menuOpen = false">
          <span class="rail-mark" aria-hidden="true">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
              <path d="M10 17V9" />
              <path d="M10 11C6.5 11 4 8.6 4 5.2C7.4 5.2 10 7.4 10 11Z" />
              <path d="M10 9.5C13.3 9.5 16 7.3 16 4C12.6 4 10 6.2 10 9.5Z" />
            </svg>
          </span>
          <span class="rail-brand-text">
            <strong>智慧农业</strong>
            <small>AgriOS</small>
          </span>
        </router-link>
        <button
          type="button"
          class="rail-icon-btn"
          title="收起导航栏"
          aria-label="收起导航栏"
          @click="railCollapsed = true; menuOpen = false"
        >
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
            <rect x="3" y="4" width="14" height="12" rx="2" />
            <path d="M8 4v12" />
            <path d="M13 8l-2 2 2 2" />
          </svg>
        </button>
      </div>
      <router-link v-else class="brand" :to="landingPage()" @click="menuOpen = false">
        <span class="brand-mark" aria-hidden="true"><i /><i /><i /></span>
        <span><strong>智慧农业</strong><small>综合管理平台</small></span>
      </router-link>

      <nav id="workspace-navigation" class="main-nav" aria-label="业务导航">
        <section v-for="group in groups" :key="group.title">
          <h2>{{ group.title }}</h2>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{
              'child-active': !isHomeShell && route.meta.resource && route.meta.resource === item.resource,
              'rail-item-active': isHomeShell && isItemActive(item),
            }"
            @click="handleNavClick($event, item)"
          >
            <svg
              v-if="isHomeShell"
              class="nav-icon"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path v-for="(d, idx) in (navIconPaths[item.path] ?? ['M4 6h16M4 12h16M4 18h16'])" :key="idx" :d="d" />
            </svg>
            <span>{{ item.title }}</span>
            <span v-if="isHomeShell && item.path === '/screen'" class="rail-badge-new">LIVE</span>
          </router-link>
        </section>
      </nav>

      <template v-if="isHomeShell">
        <div class="rail-teammate-card">
          <div class="rail-teammate-top">
            <div>
              <strong>公开溯源查验</strong>
              <p>面向访客的产品批次与田间快照。</p>
            </div>
            <span class="rail-badge-new">公开</span>
          </div>
          <router-link class="rail-tonal-btn" to="/trace" target="_blank">打开溯源查询 ↗</router-link>
        </div>

        <footer class="rail-account">
          <router-link
            :to="demo ? '/preview' : '/profile'"
            class="rail-user"
            @click="demo ? handleNavClick($event, { path: '/profile', title: '个人中心' }) : undefined"
          >
            <span class="rail-avatar" aria-hidden="true">{{ currentUser?.realName?.slice(0, 1) ?? '农' }}</span>
            <span class="rail-user-meta">
              <strong>{{ currentUser?.realName ?? '未登录' }}</strong>
              <small>{{ display(currentUser?.role) }}</small>
            </span>
          </router-link>
          <button type="button" class="rail-plans-pill" :disabled="exiting" @click="logout">
            {{ demo ? '预览中' : (exiting ? '退出中' : '退出') }}
          </button>
        </footer>
      </template>
      <router-link v-else class="sidebar-footer" to="/trace" target="_blank">公开溯源查询 ↗</router-link>
    </aside>

    <div class="workspace-body">
      <header v-if="route.path !== '/screen' && isHomeShell" class="feed-header">
        <div class="feed-header-left">
          <button
            v-if="railCollapsed"
            type="button"
            class="rail-icon-btn desktop-reopen"
            title="展开导航栏"
            aria-label="展开导航栏"
            @click="railCollapsed = false"
          >
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
              <rect x="3" y="4" width="14" height="12" rx="2" />
              <path d="M8 4v12" />
              <path d="M11 8l2 2-2 2" />
            </svg>
          </button>
          <button
            class="rail-icon-btn mobile-menu-btn"
            type="button"
            :aria-expanded="menuOpen"
            aria-controls="workspace-navigation"
            aria-label="打开导航菜单"
            @click="menuOpen = !menuOpen"
          >
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round">
              <path d="M3 6h14M3 10h14M3 14h14" />
            </svg>
          </button>
          <span class="feed-title">{{ pageTitle }}</span>
        </div>

        <nav class="feed-tabs" aria-label="快捷视图">
          <router-link
            :to="demo ? '/preview' : '/dashboard'"
            class="feed-tab"
            :class="{ 'feed-tab-active': demo || route.path === '/dashboard' }"
            @click="handleNavClick($event, { path: '/dashboard', title: '工作台' })"
          >
            概览
          </router-link>
          <router-link
            v-if="canAccess('device:read')"
            :to="demo ? '/preview' : '/monitor'"
            class="feed-tab"
            :class="{ 'feed-tab-active': !demo && route.path === '/monitor' }"
            @click="handleNavClick($event, { path: '/monitor', title: '环境监测' })"
          >
            环境监测
          </router-link>
          <router-link
            v-if="canAccess('alert:read')"
            :to="demo ? '/preview' : '/alerts'"
            class="feed-tab"
            :class="{ 'feed-tab-active': !demo && (route.path === '/alerts' || route.meta.resource === 'alerts') }"
            @click="handleNavClick($event, { path: '/alerts', title: '告警中心' })"
          >
            告警中心
          </router-link>
          <router-link
            v-if="canAccess('task:read')"
            :to="demo ? '/preview' : '/farm-tasks'"
            class="feed-tab"
            :class="{ 'feed-tab-active': !demo && (route.path === '/farm-tasks' || route.meta.resource === 'tasks') }"
            @click="handleNavClick($event, { path: '/farm-tasks', title: '农事工单' })"
          >
            农事工单
          </router-link>
        </nav>

        <div class="feed-header-right">
          <span v-if="demo" class="preview-pill">首页 UI 样例</span>
          <router-link
            v-if="canAccess('screen:read', ['ADMIN', 'OPS', 'REGULATOR'])"
            :to="demo ? '/preview' : '/screen'"
            class="header-outline-btn"
            @click="handleNavClick($event, { path: '/screen', title: '可视化大屏' })"
          >
            大屏视图 <span aria-hidden="true">↗</span>
          </router-link>
        </div>
      </header>

      <header v-else-if="route.path !== '/screen'" class="topbar">
        <div class="breadcrumb">
          <button class="menu-toggle" type="button" :aria-expanded="menuOpen" aria-controls="workspace-navigation"
            @click="menuOpen = !menuOpen">菜单</button>
          <span>智慧农业</span><b aria-hidden="true">/</b><strong>{{ route.meta.title }}</strong>
        </div>
        <div class="account">
          <router-link to="/profile" class="account-link">
            <span class="avatar" aria-hidden="true">{{ session.user?.realName.slice(0, 1) }}</span>
            <span>{{ session.user?.realName }} <small>{{ display(session.user?.role) }}</small></span>
          </router-link>
          <el-button text :loading="exiting" @click="logout">退出</el-button>
        </div>
      </header>

      <main class="workspace-content">
        <slot>
          <router-view :key="route.path" />
        </slot>
      </main>
    </div>
  </div>
</template>

<style scoped>
/* ==========================================================================
   Home App Shell — Perplexity DESIGN.md Implementation
   280px quiet left rail on #fbfbfb + 57px translucent feed header
   ========================================================================== */
.home-workspace {
  --ink: var(--ds-ink);
  --muted: var(--ds-ink-muted);
  --paper: var(--ds-surface);
  --line: var(--ds-hairline-soft);
  --green: var(--ds-accent);
  --el-color-primary: var(--ds-primary);
  --el-color-primary-light-3: #474747;
  --el-color-primary-light-5: #6c6c6c;
  --el-color-primary-light-7: var(--ds-hairline);
  --el-color-primary-light-8: var(--ds-hairline-soft);
  --el-color-primary-light-9: var(--ds-surface-subtle);
  --el-color-primary-dark-2: var(--ds-ink-deep);
  --el-text-color-primary: var(--ds-ink);
  --el-text-color-regular: var(--ds-ink);
  --el-text-color-secondary: var(--ds-ink-muted);
  --el-border-color: var(--ds-hairline);
  --el-border-color-hover: var(--ds-ink-subtle);

  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  min-height: 100vh;
  font-family: var(--ds-font-sans);
  color: var(--ds-ink);
  background: var(--ds-canvas);
  transition: grid-template-columns 0.18s ease;
}

.home-workspace.rail-collapsed {
  grid-template-columns: 0 minmax(0, 1fr);
}

.home-workspace.rail-collapsed .sidebar {
  overflow: hidden;
  border-right-width: 0;
  opacity: 0;
  pointer-events: none;
}

.home-workspace :deep(a:focus-visible),
.home-workspace :deep(button:focus-visible) {
  outline: 2px solid var(--ds-accent);
  outline-offset: 2px;
}

.rail-backdrop {
  display: none;
}

/* Left Rail (280px, #fbfbfb, 1px #d7dbdd right divider) */
.home-workspace .sidebar {
  height: 100dvh;
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  color: var(--ds-ink);
  background: var(--ds-canvas);
  border-right: 1px solid var(--ds-hairline);
  transition: opacity 0.16s ease;
}

.rail-header {
  height: 57px;
  flex: 0 0 57px;
  padding: 0 12px 0 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.rail-brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: var(--ds-ink);
  text-decoration: none;
  min-width: 0;
}

.rail-mark {
  width: 28px;
  height: 28px;
  border-radius: var(--ds-radius-sm);
  background: var(--ds-surface-subtle);
  border: 1px solid var(--ds-hairline-soft);
  color: var(--ds-ink);
  display: grid;
  place-items: center;
  flex: 0 0 auto;
}

.rail-mark svg {
  width: 17px;
  height: 17px;
}

.rail-brand-text {
  display: flex;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
}

.rail-brand-text strong {
  font-family: var(--ds-font-serif);
  font-size: 18px;
  font-weight: 500;
  line-height: 22px;
  letter-spacing: 0;
  color: var(--ds-ink);
}

.rail-brand-text small {
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 400;
  color: var(--ds-ink-subtle);
}

.rail-icon-btn {
  width: 32px;
  height: 32px;
  padding: 0;
  border: 0;
  border-radius: var(--ds-radius-sm);
  background: transparent;
  color: var(--ds-ink-muted);
  display: inline-grid;
  place-items: center;
  cursor: pointer;
  flex: 0 0 auto;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.rail-icon-btn:hover {
  background: var(--ds-surface-subtle);
  color: var(--ds-ink);
}

.rail-icon-btn svg {
  width: 18px;
  height: 18px;
}

/* Rail Nav Groups */
.home-workspace .main-nav {
  flex: 1 1 auto;
  overflow-y: auto;
  padding: 4px 12px 12px;
  scrollbar-width: thin;
  scrollbar-color: var(--ds-hairline) transparent;
}

.home-workspace .main-nav section {
  margin-bottom: 14px;
}

.home-workspace .main-nav h2 {
  padding: 6px 8px 4px;
  color: var(--ds-ink-subtle);
  font-size: 12px;
  font-weight: 500;
  line-height: 16px;
  letter-spacing: 0;
}

.home-workspace .main-nav .nav-item,
.home-workspace .main-nav .nav-item.router-link-active,
.home-workspace .main-nav .nav-item.router-link-exact-active {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 32px;
  padding: 0 8px;
  margin-bottom: 1px;
  border-radius: var(--ds-radius-sm);
  background: transparent;
  color: var(--ds-ink);
  font-size: 14px;
  font-weight: 400;
  line-height: 20px;
  text-decoration: none;
  transition: background-color 0.12s ease;
}

.home-workspace .main-nav .nav-item:hover {
  background: var(--ds-surface-subtle);
}

.home-workspace .main-nav .nav-item.rail-item-active,
.home-workspace .main-nav .nav-item.rail-item-active.router-link-exact-active {
  background: var(--ds-surface-subtle);
  color: var(--ds-ink);
  font-weight: 500;
}

.nav-icon {
  width: 16px;
  height: 16px;
  flex: 0 0 16px;
  color: var(--ds-ink-muted);
}

.rail-item-active .nav-icon,
.nav-item:hover .nav-icon {
  color: var(--ds-ink);
}

.rail-badge-new {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
  white-space: nowrap;
  padding: 2px 6px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-accent-tint);
  color: var(--ds-accent);
  font-size: 11px;
  font-weight: 500;
  line-height: 14px;
  letter-spacing: 0;
}

/* Rail Teammate-style Card (DESIGN.md teammate-card) */
.rail-teammate-card {
  margin: 0 12px 12px;
  padding: 10px;
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-md);
  background: var(--ds-canvas);
}

.home-workspace .main-nav {
  border-bottom: 1px solid var(--ds-hairline-soft);
  margin-bottom: 10px;
}

.rail-teammate-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.rail-teammate-top strong {
  display: block;
  font-size: 12px;
  font-weight: 500;
  line-height: 16px;
  color: var(--ds-ink);
}

.rail-teammate-top p {
  margin-top: 2px;
  font-size: 12px;
  line-height: 16px;
  color: var(--ds-ink-muted);
}

/* button-tonal-sm */
.rail-tonal-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 32px;
  padding: 0 12px;
  border-radius: var(--ds-radius-md);
  background: var(--ds-surface-tonal);
  color: var(--ds-ink);
  font-size: 13px;
  font-weight: 500;
  line-height: 28px;
  text-decoration: none;
  transition: background-color 0.14s ease;
}

.rail-tonal-btn:hover {
  background: #e1e3e4;
}

/* Rail Account Footer + button-plans-pill */
.rail-account {
  padding: 10px 12px;
  border-top: 1px solid var(--ds-hairline-soft);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.rail-user {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: var(--ds-ink);
  text-decoration: none;
}

.rail-avatar {
  width: 28px;
  height: 28px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-toggle-track);
  border: 1px solid var(--ds-hairline-soft);
  color: var(--ds-ink);
  font-size: 12px;
  font-weight: 500;
  display: grid;
  place-items: center;
  flex: 0 0 28px;
}

.rail-user-meta {
  min-width: 0;
}

.rail-user-meta strong {
  display: block;
  font-size: 13px;
  font-weight: 500;
  line-height: 17px;
  color: var(--ds-ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rail-user-meta small {
  display: block;
  font-size: 11px;
  line-height: 14px;
  color: var(--ds-ink-subtle);
}

.rail-plans-pill {
  height: 24px;
  padding: 0 10px;
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-full);
  background: var(--ds-canvas);
  color: var(--ds-ink);
  font-size: 12px;
  font-weight: 500;
  line-height: 16px;
  cursor: pointer;
  flex: 0 0 auto;
  transition: background-color 0.14s ease;
}

.rail-plans-pill:hover {
  background: var(--ds-surface-subtle);
}

/* Sticky Feed Header (DESIGN.md feed-header, 57px) */
.feed-header {
  position: sticky;
  top: 0;
  z-index: 15;
  height: 57px;
  padding: 0 clamp(16px, 3.2vw, 40px);
  background: rgba(251, 251, 251, 0.86);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--ds-hairline-soft);
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 12px;
}

.feed-header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.mobile-menu-btn {
  display: none;
}

.feed-title {
  font-size: 14px;
  font-weight: 500;
  line-height: 20px;
  color: var(--ds-ink);
  white-space: nowrap;
}

.feed-tabs {
  display: flex;
  align-items: center;
  gap: 24px;
  height: 56px;
}

.feed-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  height: 56px;
  padding: 14px 0;
  font-size: 14px;
  font-weight: 500;
  line-height: 20px;
  color: var(--ds-ink-muted);
  text-decoration: none;
  white-space: nowrap;
  transition: color 0.14s ease;
}

.feed-tab:hover {
  color: var(--ds-ink);
}

.feed-tab-active {
  color: var(--ds-ink);
}

.feed-tab-active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 2px;
  background: var(--ds-primary);
}

.feed-header-right {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.preview-pill {
  display: inline-flex;
  align-items: center;
  height: 24px;
  padding: 0 8px;
  border-radius: var(--ds-radius-full);
  background: var(--ds-accent-tint);
  color: var(--ds-accent);
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}

/* button-outline-sm */
.header-outline-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 32px;
  padding: 0 12px;
  border: 1px solid var(--ds-hairline);
  border-radius: var(--ds-radius-md);
  background: var(--ds-canvas);
  color: var(--ds-ink);
  font-size: 14px;
  font-weight: 500;
  line-height: 28px;
  text-decoration: none;
  white-space: nowrap;
  transition: background-color 0.14s ease;
}

.header-outline-btn:hover {
  background: var(--ds-surface-subtle);
}

.home-workspace .workspace-body {
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.home-workspace .workspace-content {
  width: 100%;
  max-width: 1160px;
  margin: 0 auto;
  padding: 32px clamp(16px, 3.2vw, 40px) 56px;
}

@media (max-width: 1024px) {
  .home-workspace {
    grid-template-columns: 240px minmax(0, 1fr);
  }

  .feed-tabs {
    gap: 16px;
  }
}

@media (max-width: 768px) {
  .home-workspace,
  .home-workspace.rail-collapsed {
    display: block;
  }

  .rail-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 24;
    background: rgba(11, 40, 51, 0.22);
    backdrop-filter: blur(2px);
  }

  .home-workspace .sidebar {
    position: fixed;
    z-index: 25;
    top: 0;
    bottom: 0;
    left: 0;
    width: min(280px, 86vw);
    height: 100dvh;
    transform: translateX(-100%);
    transition: transform 0.2s ease;
    box-shadow: var(--ds-shadow-3);
    opacity: 1;
    pointer-events: auto;
  }

  .home-workspace .sidebar.menu-open {
    transform: translateX(0);
    display: flex;
  }

  .desktop-reopen {
    display: none;
  }

  .mobile-menu-btn {
    display: inline-grid;
  }

  .feed-header {
    grid-template-columns: auto 1fr auto;
  }

  .feed-tabs {
    display: none;
  }

  .home-workspace .workspace-content {
    padding: 24px 16px 40px;
  }
}
</style>
