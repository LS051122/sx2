<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { landingPage, navigation } from '../router'
import { useSession } from '../stores/session'
import { display } from '../utils/display'

const session = useSession()
const route = useRoute()
const router = useRouter()
const menuOpen = ref(false)
const exiting = ref(false)
const groups = computed(() => navigation.map(group => ({
  ...group,
  items: group.items.filter(item => session.allows(item.permission, item.roles)),
})).filter(group => group.items.length))

async function logout() {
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
  <div class="workspace" :class="{ 'screen-workspace': route.path === '/screen', 'home-workspace': route.path === '/dashboard' }">
    <aside v-if="route.path !== '/screen'" class="sidebar" :class="{ 'menu-open': menuOpen }">
      <router-link class="brand" :to="landingPage()" @click="menuOpen = false">
        <span class="brand-mark" aria-hidden="true"><i /><i /><i /></span>
        <span><strong>智慧农业</strong><small>综合管理平台</small></span>
      </router-link>
      <nav id="workspace-navigation" class="main-nav" aria-label="业务导航">
        <section v-for="group in groups" :key="group.title">
          <h2>{{ group.title }}</h2>
          <router-link v-for="item in group.items" :key="item.path" :to="item.path"
            :class="{ 'child-active': route.meta.resource && route.meta.resource === item.resource }"
            @click="menuOpen = false">{{ item.title }}</router-link>
        </section>
      </nav>
      <router-link class="sidebar-footer" to="/trace" target="_blank">公开溯源查询 ↗</router-link>
    </aside>
    <div class="workspace-body">
      <header v-if="route.path !== '/screen'" class="topbar">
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
        <router-view :key="route.path" />
      </main>
    </div>
  </div>
</template>

<style scoped>
.home-workspace {
  --home-canvas: #fbfbfb;
  --home-subtle: #f3f3f3;
  --home-tonal: #ebebeb;
  --home-action: #252525;
  --home-accent: #016a71;
  --home-accent-tint: #dbeaea;
  --home-line: #d7dbdd;
  --home-line-soft: #eaeced;
  --home-gutter: clamp(24px, 3.6vw, 56px);
  --home-heading-font: "Newsreader", "Noto Serif SC", "Songti SC", SimSun, Georgia, serif;
  --ink: #0b2833;
  --muted: #475d65;
  --paper: #fff;
  --line: var(--home-line-soft);
  --green: var(--ink);
  --el-color-primary: var(--home-action);
  --el-color-primary-light-3: #4c4c4c;
  --el-color-primary-light-5: #686868;
  --el-color-primary-light-7: var(--home-line);
  --el-color-primary-light-8: var(--home-line-soft);
  --el-color-primary-light-9: var(--home-subtle);
  --el-color-primary-dark-2: #15171b;
  --el-text-color-primary: var(--ink);
  --el-text-color-regular: var(--ink);
  --el-text-color-secondary: var(--muted);
  --el-border-color: var(--home-line);
  --el-border-color-hover: #839297;
  grid-template-columns: 280px minmax(0, 1fr);
  font-family: Inter, "Microsoft YaHei", system-ui, sans-serif;
  color: var(--ink);
  background: var(--home-canvas);
}

.home-workspace :deep(:focus-visible) {
  outline-color: var(--home-accent);
}

.home-workspace .sidebar {
  color: var(--ink);
  background: var(--home-canvas);
  border-color: var(--home-line);
}

.home-workspace .sidebar .brand {
  min-height: 80px;
  padding: 16px 24px;
}

.home-workspace .brand strong {
  font-size: 17px;
  font-weight: 500;
  letter-spacing: 0;
}

.home-workspace .brand small {
  color: var(--muted);
  font-size: 12px;
  letter-spacing: 0;
  opacity: 1;
}

.home-workspace .brand-mark {
  width: 36px;
  height: 36px;
  padding: 8px;
  border-radius: 8px;
  background: var(--home-subtle);
}

.home-workspace .brand-mark i {
  background: var(--ink);
}

.home-workspace .main-nav {
  scrollbar-color: var(--home-line) transparent;
  padding: 0 16px 12px;
}

.home-workspace .main-nav section {
  margin-bottom: 16px;
}

.home-workspace .main-nav h2 {
  padding: 4px 8px 6px;
  color: var(--muted);
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 0;
}

.home-workspace .main-nav a {
  display: flex;
  min-height: 32px;
  align-items: center;
  padding: 0 8px;
  color: var(--ink);
  font-size: 14px;
}

.home-workspace .main-nav a:hover,
.home-workspace .main-nav a.router-link-exact-active,
.home-workspace .main-nav .child-active {
  background: var(--home-subtle);
  color: var(--ink);
  font-weight: 500;
}

.home-workspace .sidebar-footer {
  margin-inline: 16px;
  padding: 12px 8px;
  color: var(--muted);
  border-color: var(--home-line-soft);
  text-decoration: none;
}

.home-workspace .sidebar-footer:hover {
  color: var(--ink);
  text-decoration: underline;
}

.home-workspace .topbar {
  min-height: 64px;
  padding-inline: var(--home-gutter);
  background: var(--home-canvas);
}

.home-workspace .breadcrumb strong {
  font-weight: 500;
}

.home-workspace .avatar {
  color: var(--ink);
  background: var(--home-subtle);
  font-weight: 500;
}

.home-workspace .menu-toggle {
  min-height: 32px;
  color: var(--ink);
  border-color: var(--home-line);
  background: var(--home-canvas);
}

.home-workspace .workspace-content {
  max-width: 1232px;
  padding: 32px var(--home-gutter) 48px;
}

@media (max-width: 1279px) {
  .home-workspace {
    grid-template-columns: 212px minmax(0, 1fr);
  }
}

@media (max-width: 768px) {
  .home-workspace {
    display: block;
  }

  .home-workspace .sidebar {
    position: fixed;
    z-index: 20;
    top: 64px;
    bottom: 0;
    left: 0;
    display: none;
    width: min(280px, 88vw);
    height: auto;
    box-shadow: 2px 0 12px #0b28330d;
  }

  .home-workspace .sidebar.menu-open {
    display: flex;
  }

  .home-workspace .topbar {
    position: sticky;
    z-index: 21;
    top: 0;
  }

  .home-workspace .menu-toggle {
    display: inline-block;
  }
}

@media (max-width: 640px) {
  .home-workspace {
    --home-gutter: 16px;
  }

  .home-workspace .workspace-content {
    padding-block: 24px 32px;
  }
}
</style>
