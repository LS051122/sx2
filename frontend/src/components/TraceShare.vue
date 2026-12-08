<script setup lang="ts">
import { ref, watch } from 'vue'
import { toDataURL } from 'qrcode'

const props = defineProps<{ code: string }>()
const url = ref('')
const qr = ref('')
watch(() => props.code, async code => {
  const link = new URL(`/trace/${encodeURIComponent(code)}`, location.origin).href
  url.value = link
  try {
    const image = await toDataURL(link, { width: 180, margin: 2 })
    if (url.value === link) qr.value = image
  } catch { qr.value = '' }
}, { immediate: true })
</script>

<template>
  <section class="trace-share ts-card">
    <div class="ts-qr">
      <img v-if="qr" :src="qr" alt="产品溯源二维码" width="132" height="132" />
      <span v-else class="ts-qr-empty">生成中…</span>
    </div>
    <div class="ts-body">
      <span class="ts-badge">已发布</span>
      <h3>公开溯源</h3>
      <p>扫码查看此批次的公开生产记录。</p>
      <code class="ts-url" :title="url">{{ url }}</code>
      <div class="ts-actions">
        <a class="ts-btn" :href="url" target="_blank" rel="noopener">打开公开页面 ↗</a>
        <a v-if="qr" class="ts-btn" :href="qr" :download="`${code}.png`">下载二维码</a>
      </div>
    </div>
  </section>
</template>

<style scoped>
.ts-card {
  margin-top: 18px;
  display: flex;
  gap: 18px;
  align-items: flex-start;
  padding: 16px;
  border-radius: 14px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  box-shadow: var(--ds-shadow-sm);
}

.ts-qr {
  flex: none;
  width: 140px;
  height: 140px;
  border-radius: 10px;
  border: 1px solid var(--ds-hairline-soft);
  background: #ffffff;
  display: grid;
  place-items: center;
}

.ts-qr img {
  display: block;
}

.ts-qr-empty {
  font-size: 12px;
  color: var(--ds-ink-tertiary);
}

.ts-body {
  min-width: 0;
  display: grid;
  gap: 6px;
  justify-items: start;
}

.ts-badge {
  padding: 2px 9px;
  border-radius: 999px;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-size: 11.5px;
  font-weight: 500;
}

.ts-body h3 {
  margin: 0;
  font-family: var(--ds-font-serif);
  font-size: 18px;
  font-weight: 400;
  color: var(--ds-ink-primary);
}

.ts-body p {
  margin: 0;
  font-size: 13px;
  color: var(--ds-ink-secondary);
}

.ts-url {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 4px 8px;
  border-radius: 6px;
  background: var(--ds-canvas);
  border: 1px solid var(--ds-hairline-soft);
  font-family: var(--ds-font-mono);
  font-size: 12px;
  color: var(--ds-ink-secondary);
}

.ts-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 4px;
}

.ts-btn {
  display: inline-flex;
  align-items: center;
  height: 32px;
  padding: 0 12px;
  border-radius: 8px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-ink-primary);
  font-size: 13px;
  font-weight: 500;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.ts-btn:hover {
  background: var(--ds-accent-teal-soft);
  border-color: var(--ds-accent-teal-border);
  color: var(--ds-accent-teal);
}
</style>
