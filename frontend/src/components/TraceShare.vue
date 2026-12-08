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
  <section class="trace-share">
    <img v-if="qr" :src="qr" alt="产品溯源二维码" width="144" height="144" />
    <div>
      <h3>公开溯源</h3>
      <p>扫码查看此批次的公开生产记录。</p>
      <a :href="url" target="_blank" rel="noopener">打开公开页面 ↗</a>
      <a v-if="qr" :href="qr" :download="`${code}.png`">下载二维码</a>
    </div>
  </section>
</template>
