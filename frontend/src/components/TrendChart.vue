<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { display } from '../utils/display'

export interface Point { time: string; value: number | null }
const props = defineProps<{ points: Point[]; unit: string; label: string; dark?: boolean; gapSeconds?: number }>()
const canvas = ref<HTMLCanvasElement>()
const selected = ref(-1)
const data = computed(() => props.points.map(point => ({ ...point, stamp: Date.parse(point.time) })))
const usable = computed(() => data.value.filter(point => point.value !== null && Number.isFinite(point.stamp)))
let observer: ResizeObserver | undefined

function draw() {
  const element = canvas.value
  const context = element?.getContext('2d')
  if (!element || !context) return
  const width = element.clientWidth
  const height = element.clientHeight
  const dpi = window.devicePixelRatio || 1
  element.width = width * dpi
  element.height = height * dpi
  context.scale(dpi, dpi)
  const left = 56
  const right = Math.max(left + 1, width - 20)
  const top = 18
  const bottom = height - 32
  const theme = getComputedStyle(element)
  const foreground = props.dark ? '#a3c2b9' : theme.getPropertyValue('--trend-label').trim() || '#61766d'
  const line = props.dark ? '#4ce0aa' : theme.getPropertyValue('--trend-line').trim() || '#138463'
  const grid = props.dark ? '#28544a' : theme.getPropertyValue('--trend-grid').trim() || '#e4ede7'
  const values = usable.value.map(point => point.value as number)
  if (!values.length) return

  let low = Math.min(...values)
  let high = Math.max(...values)
  const padding = (high - low) * .08 || Math.max(.1, Math.abs(low) * .08)
  low -= padding
  high += padding
  const first = data.value[0]!.stamp
  const last = data.value.at(-1)!.stamp
  const x = (stamp: number) => first === last ? (left + right) / 2 : left + (stamp - first) / (last - first) * (right - left)
  const y = (value: number) => bottom - (value - low) / (high - low) * (bottom - top)
  context.font = '12px system-ui'
  context.textAlign = 'right'
  context.fillStyle = foreground
  context.strokeStyle = grid
  for (let i = 0; i < 5; i++) {
    const value = low + (high - low) * i / 4
    const row = y(value)
    context.beginPath()
    context.moveTo(left, row)
    context.lineTo(right, row)
    context.stroke()
    context.fillText(Number(value.toPrecision(3)).toString(), left - 10, row + 4)
  }
  context.fillText(props.unit, left - 10, 11)
  const tickCount = Math.min(width > 650 ? 6 : 3, data.value.length)
  for (let index = 0; index < tickCount; index++) {
    const tick = data.value[Math.round(index * (data.value.length - 1) / Math.max(1, tickCount - 1))]!
    const label = tick.time.replace('T', ' ').slice(5, 16)
    context.textAlign = index === tickCount - 1 ? 'right' : index === 0 ? 'left' : 'center'
    context.fillText(label, x(tick.stamp), bottom + 21)
  }
  let previous: number | undefined
  context.beginPath()
  context.strokeStyle = line
  context.lineWidth = 2
  for (const point of data.value) {
    if (point.value === null || !Number.isFinite(point.stamp)) {
      previous = undefined
      continue
    }
    const disconnected = previous === undefined || (props.gapSeconds !== undefined && point.stamp - previous > props.gapSeconds * 1000)
    if (disconnected) context.moveTo(x(point.stamp), y(point.value))
    else context.lineTo(x(point.stamp), y(point.value))
    previous = point.stamp
  }
  context.stroke()
  context.fillStyle = line
  for (const point of usable.value) {
    context.beginPath()
    context.arc(x(point.stamp), y(point.value!), usable.value.length > 60 ? 1.6 : 3, 0, 2 * Math.PI)
    context.fill()
  }
  const point = usable.value[selected.value]
  if (point?.value != null) {
    context.beginPath()
    context.arc(x(point.stamp), y(point.value), 6, 0, 2 * Math.PI)
    context.fill()
  }
}

function pointAt(event: PointerEvent) {
  if (!canvas.value || !usable.value.length) return
  const box = canvas.value.getBoundingClientRect()
  const ratio = Math.max(0, Math.min(1, (event.clientX - box.left - 56) / Math.max(1, box.width - 76)))
  const start = data.value[0]!.stamp
  const end = data.value.at(-1)!.stamp
  const stamp = start + ratio * (end - start)
  selected.value = usable.value.reduce((best, point, index) =>
    Math.abs(point.stamp - stamp) < Math.abs(usable.value[best]!.stamp - stamp) ? index : best, 0)
}

watch(() => props.points, () => { selected.value = -1 }, { flush: 'post' })
watch([data, selected, () => props.dark], draw, { flush: 'post' })
onMounted(() => {
  observer = new ResizeObserver(draw)
  if (canvas.value) observer.observe(canvas.value)
  draw()
})
onUnmounted(() => observer?.disconnect())
</script>

<template>
  <div class="chart">
    <div v-if="!usable.length" class="empty-state">所选时间内没有有效采集值</div>
    <canvas v-show="usable.length" ref="canvas" role="img" :aria-label="`${label}趋势，共 ${usable.length} 个有效点`"
      @pointermove="pointAt" @pointerleave="selected = -1" />
    <p v-if="usable.length" class="chart-reading" aria-live="off">
      <template v-if="usable[selected]">{{ display(usable[selected]!.time) }} · {{ display(usable[selected]!.value) }} {{ unit }}</template>
      <template v-else>有效点 {{ usable.length }} / {{ points.length }}</template>
    </p>
  </div>
</template>
