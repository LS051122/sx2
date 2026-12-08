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
  <div class="trace-shell">
    <header class="trace-topbar">
      <router-link to="/trace" class="trace-brand">
        <span class="trace-brand-mark" aria-hidden="true">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none">
            <path d="M12 3L19.8 7.5V16.5L12 21L4.2 16.5V7.5L12 3Z" stroke="currentColor" stroke-width="1.6" />
            <path d="M12 7.5V16.5M8 10L12 12.2L16 10" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </span>
        <span class="trace-brand-name">智慧农业</span>
      </router-link>
      <router-link class="trace-pill-link" to="/login">
        <span>管理端登录</span>
        <span aria-hidden="true">→</span>
      </router-link>
    </header>

    <main class="trace-main">
      <section class="trace-hero">
        <span class="trace-eyebrow">PUBLIC TRACEABILITY</span>
        <h1>产品溯源查询</h1>
        <p>输入产品标签上的溯源码，核验产地、采收批次与田间生产全流程记录。</p>

        <form class="trace-composer" @submit.prevent="search">
          <label for="trace-code" class="sr-only">溯源码</label>
          <span class="trace-composer-icon" aria-hidden="true">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none">
              <circle cx="11" cy="11" r="7" stroke="currentColor" stroke-width="1.75" />
              <path d="M20 20L16.2 16.2" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" />
            </svg>
          </span>
          <input
            id="trace-code"
            v-model="code"
            maxlength="64"
            required
            placeholder="请输入溯源码，例如 TRC-2026-0001"
          />
          <el-button class="trace-submit" type="primary" native-type="submit" :loading="loading">
            查询档案
          </el-button>
        </form>

        <p v-if="error" class="status-message error trace-error" role="alert">{{ error }}</p>
      </section>

      <article v-if="trace" class="trace-certificate">
        <header class="cert-head">
          <div>
            <span class="cert-badge">已核验溯源档案</span>
            <h2>{{ trace.productName }}</h2>
          </div>
          <div class="cert-code-box">
            <span>溯源编码</span>
            <code>{{ trace.traceCode }}</code>
          </div>
        </header>

        <dl class="cert-grid">
          <div class="cert-item">
            <dt>采收批次</dt>
            <dd class="mono">{{ trace.batchNo }}</dd>
          </div>
          <div class="cert-item">
            <dt>生产地点</dt>
            <dd>{{ trace.origin }}</dd>
          </div>
          <div class="cert-item">
            <dt>采收日期</dt>
            <dd class="mono">{{ display(trace.harvestDate) }}</dd>
          </div>
          <div class="cert-item">
            <dt>批次产量</dt>
            <dd class="mono">{{ trace.yieldKg }} kg</dd>
          </div>
          <div class="cert-item cert-item-wide">
            <dt>环境摘要</dt>
            <dd>{{ trace.environmentSummary }}</dd>
          </div>
        </dl>

        <section class="cert-records">
          <h3>田间农事记录</h3>
          <ol class="record-list">
            <li v-for="(record, index) in (trace.farmRecords as string[])" :key="index">
              <span class="record-index">{{ String(index + 1).padStart(2, '0') }}</span>
              <span class="record-text">{{ record }}</span>
            </li>
          </ol>
        </section>

        <footer v-if="safeReport" class="cert-foot">
          <a class="cert-report-link" :href="safeReport" target="_blank" rel="noopener noreferrer">
            <span>查看第三方检测报告</span>
            <span aria-hidden="true">↗</span>
          </a>
        </footer>
      </article>
    </main>
  </div>
</template>

<style scoped>
.trace-shell {
  min-height: 100vh;
  background: var(--ds-canvas);
  color: var(--ds-ink-primary);
  display: flex;
  flex-direction: column;
}

.trace-topbar {
  height: 64px;
  padding: 0 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--ds-hairline-soft);
  background: rgba(251, 251, 251, 0.85);
  backdrop-filter: blur(8px);
  position: sticky;
  top: 0;
  z-index: 10;
}

.trace-brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.trace-brand-mark {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  color: var(--ds-accent-teal);
  background: var(--ds-accent-teal-soft);
}

.trace-brand-name {
  font-family: var(--ds-font-serif);
  font-size: 18px;
  font-weight: 500;
  letter-spacing: -0.01em;
  color: var(--ds-ink-primary);
}

.trace-pill-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-ink-primary);
  font-size: 13px;
  font-weight: 500;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.trace-pill-link:hover {
  background: var(--ds-surface-muted);
  border-color: var(--ds-ink-tertiary);
}

.trace-main {
  width: 100%;
  max-width: 780px;
  margin: 0 auto;
  padding: 52px 24px 72px;
  display: grid;
  gap: 28px;
}

.trace-hero {
  display: grid;
  gap: 12px;
  text-align: center;
  justify-items: center;
}

.trace-eyebrow {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.06em;
}

.trace-hero h1 {
  margin: 0;
  font-family: var(--ds-font-serif);
  font-size: clamp(28px, 4vw, 38px);
  font-weight: 400;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.trace-hero > p {
  margin: 0;
  max-width: 520px;
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--ds-ink-secondary);
}

.trace-composer {
  width: 100%;
  margin-top: 10px;
  padding: 6px 6px 6px 16px;
  border-radius: 20px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  box-shadow: var(--ds-shadow-sm);
  display: flex;
  align-items: center;
  gap: 10px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.trace-composer:focus-within {
  border-color: var(--ds-accent-teal);
  box-shadow: 0 0 0 3px rgba(1, 106, 113, 0.1), var(--ds-shadow-sm);
}

.trace-composer-icon {
  color: var(--ds-ink-tertiary);
  display: inline-flex;
  flex: none;
}

.trace-composer input {
  flex: 1;
  min-width: 0;
  height: 40px;
  border: 0;
  background: transparent;
  color: var(--ds-ink-primary);
  font-family: var(--ds-font-mono);
  font-size: 14px;
  outline: none;
}

.trace-composer input::placeholder {
  font-family: var(--ds-font-sans);
  color: var(--ds-ink-tertiary);
}

.trace-submit {
  height: 40px;
  padding: 0 20px;
  border-radius: 14px !important;
  flex: none;
}

.trace-error {
  width: 100%;
  text-align: left;
  margin-top: 4px;
}

.trace-certificate {
  background: var(--ds-surface);
  border: 1px solid var(--ds-hairline);
  border-radius: 16px;
  padding: 28px;
  box-shadow: var(--ds-shadow-sm);
  display: grid;
  gap: 24px;
}

.cert-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--ds-hairline-soft);
}

.cert-badge {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-size: 12px;
  font-weight: 500;
  margin-bottom: 8px;
}

.cert-head h2 {
  margin: 0;
  font-family: var(--ds-font-serif);
  font-size: 26px;
  font-weight: 400;
  letter-spacing: -0.015em;
  color: var(--ds-ink-primary);
}

.cert-code-box {
  display: grid;
  gap: 4px;
  text-align: right;
  padding: 8px 12px;
  border-radius: 10px;
  background: var(--ds-canvas);
  border: 1px solid var(--ds-hairline-soft);
}

.cert-code-box span {
  font-size: 11px;
  color: var(--ds-ink-tertiary);
}

.cert-code-box code {
  font-family: var(--ds-font-mono);
  font-size: 13px;
  font-weight: 500;
  color: var(--ds-ink-primary);
}

.cert-grid {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
}

.cert-item {
  padding: 12px 0;
  border-bottom: 1px solid var(--ds-hairline-soft);
  display: grid;
  gap: 4px;
}

.cert-item-wide {
  grid-column: 1 / -1;
}

.cert-item dt {
  font-size: 12px;
  color: var(--ds-ink-tertiary);
}

.cert-item dd {
  margin: 0;
  font-size: 14.5px;
  color: var(--ds-ink-primary);
  line-height: 1.55;
}

.cert-item dd.mono {
  font-family: var(--ds-font-mono);
  font-variant-numeric: tabular-nums;
}

.cert-records h3 {
  margin: 0 0 12px;
  font-family: var(--ds-font-serif);
  font-size: 18px;
  font-weight: 400;
  color: var(--ds-ink-primary);
}

.record-list {
  list-style: none;
  margin: 0;
  padding: 0;
  border-top: 1px solid var(--ds-hairline-soft);
}

.record-list li {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr);
  gap: 10px;
  padding: 11px 0;
  border-bottom: 1px solid var(--ds-hairline-soft);
  font-size: 14px;
  line-height: 1.6;
  color: var(--ds-ink-secondary);
}

.record-index {
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-accent-teal);
  padding-top: 2px;
}

.record-text {
  color: var(--ds-ink-primary);
}

.cert-foot {
  padding-top: 4px;
  display: flex;
  justify-content: flex-end;
}

.cert-report-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 16px;
  border-radius: 10px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-accent-teal);
  font-size: 13.5px;
  font-weight: 500;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.cert-report-link:hover {
  background: var(--ds-accent-teal-soft);
  border-color: var(--ds-accent-teal);
}

@media (max-width: 640px) {
  .trace-topbar {
    padding: 0 16px;
  }

  .trace-main {
    padding: 32px 16px 48px;
  }

  .cert-head {
    flex-direction: column;
  }

  .cert-code-box {
    text-align: left;
  }

  .cert-grid {
    grid-template-columns: 1fr;
  }
}
</style>
