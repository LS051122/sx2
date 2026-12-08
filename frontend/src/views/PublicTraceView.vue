<script setup lang="ts">
import { computed, onUnmounted, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { get } from '../api/resources'
import type { Row } from '../api/resources'
import { display } from '../utils/display'

const route = useRoute()
const router = useRouter()
const code = ref('')
const loading = ref(false)
const error = ref('')
const trace = shallowRef<Row>()
const safeReport = computed(() => {
  const url = String(trace.value?.testReportUrl ?? '')
  return /^https?:\/\//i.test(url) ? url : ''
})
let generation = 0

async function load(input: string) {
  const attempt = ++generation
  error.value = ''
  trace.value = undefined
  loading.value = !!input
  if (!input) return
  try {
    const result = await get<Row>(`/public/traces/${encodeURIComponent(input)}`)
    if (attempt === generation) trace.value = result
  } catch (problem) {
    if (attempt === generation) {
      error.value = (problem as { status?: number }).status === 404
        ? '未查到已发布的溯源档案，请核对溯源码。' : (problem as Error).message
    }
  } finally {
    if (attempt === generation) loading.value = false
  }
}

async function search() {
  const input = code.value.trim()
  if (!input) return
  if (input === route.params.traceCode) await load(input)
  else await router.push(`/trace/${encodeURIComponent(input)}`)
}

watch(() => route.params.traceCode, input => {
  if (route.path === '/trace' || route.path.startsWith('/trace/')) {
    code.value = typeof input === 'string' ? input : ''
    void load(code.value)
  }
}, { immediate: true })
onUnmounted(() => generation++)
</script>

<template>
  <main class="public-page">
    <header class="public-header">
      <router-link to="/trace" class="brand"><span class="brand-mark" aria-hidden="true"><i /><i /><i /></span><strong>智慧农业</strong></router-link>
      <router-link to="/login">管理端登录</router-link>
    </header>
    <section class="public-body">
      <h1>产品溯源查询</h1>
      <p>输入产品标签上的溯源码，查看产地、采收批次和生产记录。</p>
      <form class="trace-search" @submit.prevent="search">
        <label for="trace-code" class="sr-only">溯源码</label>
        <input id="trace-code" v-model="code" maxlength="64" required placeholder="请输入溯源码" />
        <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
      </form>
      <p v-if="error" class="status-message error" role="alert">{{ error }}</p>
      <article v-if="trace" class="panel section-card public-result">
        <h2>{{ trace.productName }}</h2>
        <dl class="details">
          <div><dt>溯源码</dt><dd>{{ trace.traceCode }}</dd></div>
          <div><dt>采收批次</dt><dd>{{ trace.batchNo }}</dd></div>
          <div><dt>生产地点</dt><dd>{{ trace.origin }}</dd></div>
          <div><dt>采收日期</dt><dd>{{ display(trace.harvestDate) }}</dd></div>
          <div><dt>批次产量</dt><dd>{{ trace.yieldKg }} kg</dd></div>
          <div><dt>环境摘要</dt><dd>{{ trace.environmentSummary }}</dd></div>
        </dl>
        <h3>农事记录</h3>
        <ul><li v-for="(record, index) in (trace.farmRecords as string[])" :key="index">{{ record }}</li></ul>
        <a v-if="safeReport" :href="safeReport" target="_blank" rel="noopener noreferrer">查看检测报告 ↗</a>
      </article>
    </section>
  </main>
</template>
