<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { landingPage } from '../router'

const route = useRoute()
const statusCode = computed(() => ({
  '/forbidden': '403 · FORBIDDEN',
  '/unavailable': '503 · UNAVAILABLE',
}[route.path] ?? '404 · NOT FOUND'))
const message = computed(() => ({
  '/forbidden': '当前账号没有访问此功能的权限。',
  '/unavailable': '暂时无法连接平台服务，请稍后重试。',
}[route.path] ?? '该页面已移动或地址有误。'))
const retry = computed(() => {
  const next = route.query.next
  return typeof next === 'string' && /^\/(?![\/\\])/.test(next) ? next : '/'
})
</script>

<template>
  <main class="state-shell">
    <section class="state-card">
      <span class="state-code">{{ statusCode }}</span>
      <h1>{{ route.meta.title }}</h1>
      <p>{{ message }}</p>
      <div class="state-actions">
        <router-link v-if="route.path === '/unavailable'" class="state-primary-btn" :to="retry">
          重新连接
        </router-link>
        <router-link v-else class="state-primary-btn" :to="landingPage()">
          返回工作台
        </router-link>
      </div>
    </section>
  </main>
</template>

<style scoped>
.state-shell {
  min-height: 100vh;
  background: var(--ds-canvas);
  color: var(--ds-ink-primary);
  display: grid;
  place-items: center;
  padding: 24px;
}

.state-card {
  width: 100%;
  max-width: 440px;
  background: var(--ds-surface);
  border: 1px solid var(--ds-hairline);
  border-radius: 16px;
  padding: 36px 32px;
  box-shadow: var(--ds-shadow-sm);
  text-align: center;
  display: grid;
  justify-items: center;
  gap: 12px;
}

.state-code {
  display: inline-flex;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.06em;
}

.state-card h1 {
  margin: 4px 0 0;
  font-family: var(--ds-font-serif);
  font-size: 28px;
  font-weight: 400;
  letter-spacing: -0.015em;
  color: var(--ds-ink-primary);
}

.state-card p {
  margin: 0;
  font-size: 14px;
  line-height: 1.65;
  color: var(--ds-ink-secondary);
}

.state-actions {
  margin-top: 10px;
}

.state-primary-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 38px;
  padding: 0 20px;
  border-radius: 10px;
  background: var(--ds-primary);
  color: #ffffff;
  font-size: 13.5px;
  font-weight: 500;
  transition: background-color 0.15s ease;
}

.state-primary-btn:hover {
  background: var(--ds-primary-hover);
}
</style>
