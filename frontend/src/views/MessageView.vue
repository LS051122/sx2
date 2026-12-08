<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { landingPage } from '../router'

const route = useRoute()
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
  <main class="message-page">
    <h1>{{ route.meta.title }}</h1>
    <p>{{ message }}</p>
    <router-link v-if="route.path === '/unavailable'" :to="retry">重试</router-link>
    <router-link v-else :to="landingPage()">返回工作台</router-link>
  </main>
</template>
