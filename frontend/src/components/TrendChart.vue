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
  if (!width || !height) return
  const dpi = window.devicePixelRatio || 1
  element.width = width * dpi
  element.height = height * dpi
  context.scale(dpi, dpi)
  context.clearRect(0, 0, width, height)

  const left = 52
  const right = Math.max(left + 1, width - 16)
  const top = 26
  const bottom = height - 28
  const theme = getComputedStyle(element)
  const foreground = props.dark ? '#839297' : theme.getPropertyValue('--trend-label').trim() || '#839297'
  const line = props.dark ? '#32b8c6' : theme.getPropertyValue('--trend-line').trim() || '#016a71'
  const grid = props.dark ? '#282d35' : theme.getPropertyValue('--trend-grid').trim() || '#eaeced'
  const surface = props.dark ? '#15171b' : '#ffffff'
  const values = usable.value.map(point => point.value as number)
  if (!values.length) return

  let low = Math.min(...values)
  let high = Math.max(...values)
  const padding = (high - low) * 0.14 || Math.max(0.2, Math.abs(low) * 0.1)
  low -= padding
  high += padding
  const first = data.value[0]!.stamp
  const last = data.value.at(-1)!.stamp
  const x = (stamp: number) => first === last ? (left + right) / 2 : left + (stamp - first) / (last - first) * (right - left)
  const y = (value: number) => bottom - (value - low) / (high - low) * (bottom - top)

  // Horizontal hairlines + mono y-axis ticks
  context.font = '11px "JetBrains Mono", ui-monospace, SFMono-Regular, monospace'
  context.textAlign = 'right'
  context.fillStyle = foreground
  context.strokeStyle = grid
  context.lineWidth = 1
  for (let i = 0; i < 5; i++) {
    const value = low + (high - low) * i / 4
    const row = Math.round(y(value)) + 0.5
    context.beginPath()
    context.moveTo(left, row)
    context.lineTo(right, row)
    context.stroke()
    context.fillText(Number(value.toPrecision(3)).toString(), left - 10, row + 3.5)
  }
  context.fillText(props.unit, left - 10, 11)

  // X-axis mono timestamps (collision-safe spacing)
  const plotWidth = Math.max(1, right - left)
  const maxTicks = Math.max(2, Math.min(5, Math.floor(plotWidth / 120) + 1))
  const tickCount = Math.min(maxTicks, data.value.length)
  const drawnBounds: { start: number; end: number }[] = []
  const minGap = 16
  for (let index = 0; index < tickCount; index++) {
    const tick = data.value[Math.round(index * (data.value.length - 1) / Math.max(1, tickCount - 1))]!
    const label = tick.time.replace('T', ' ').slice(5, 16)
    const labelWidth = context.measureText(label).width
    const px = x(tick.stamp)
    const align: CanvasTextAlign = index === tickCount - 1 ? 'right' : index === 0 ? 'left' : 'center'
    const start = align === 'left' ? px : align === 'right' ? px - labelWidth : px - labelWidth / 2
    const end = start + labelWidth
    const isLast = index === tickCount - 1
    if (isLast && drawnBounds.length > 0 && drawnBounds[drawnBounds.length - 1]!.end + minGap > start) {
      // Always keep the last tick clean by skipping if it collides with previous (rare on ultra-narrow screens)
      continue
    }
    if (!isLast && drawnBounds.length > 0 && drawnBounds[drawnBounds.length - 1]!.end + minGap > start) {
      continue
    }
    // Also ensure middle ticks don't collide with the reserved right-edge label
    if (index > 0 && !isLast) {
      const lastTick = data.value[data.value.length - 1]!
      const lastLabelWidth = context.measureText(lastTick.time.replace('T', ' ').slice(5, 16)).width
      const lastStart = x(lastTick.stamp) - lastLabelWidth
      if (end + minGap > lastStart) continue
    }
    context.textAlign = align
    context.fillText(label, px, bottom + 19)
    drawnBounds.push({ start, end })
  }

  // Split into contiguous valid segments
  const segments: { px: number; py: number }[][] = []
  let currentSegment: { px: number; py: number }[] = []
  let previous: number | undefined
  for (const point of data.value) {
    if (point.value === null || !Number.isFinite(point.stamp)) {
      if (currentSegment.length) segments.push(currentSegment)
      currentSegment = []
      previous = undefined
      continue
    }
    const disconnected = previous !== undefined && props.gapSeconds !== undefined && point.stamp - previous > props.gapSeconds * 1000
    if (disconnected && currentSegment.length) {
      segments.push(currentSegment)
      currentSegment = []
    }
    currentSegment.push({ px: x(point.stamp), py: y(point.value) })
    previous = point.stamp
  }
  if (currentSegment.length) segments.push(currentSegment)

  // Soft translucent teal fill under curve
  const gradient = context.createLinearGradient(0, top, 0, bottom)
  if (props.dark) {
    gradient.addColorStop(0, 'rgba(76, 224, 170, 0.18)')
    gradient.addColorStop(1, 'rgba(76, 224, 170, 0.0)')
  } else {
    gradient.addColorStop(0, 'rgba(1, 106, 113, 0.09)')
    gradient.addColorStop(1, 'rgba(1, 106, 113, 0.0)')
  }

  for (const segment of segments) {
    if (segment.length >= 2) {
      context.beginPath()
      context.moveTo(segment[0]!.px, bottom)
      for (const pt of segment) context.lineTo(pt.px, pt.py)
      context.lineTo(segment.at(-1)!.px, bottom)
      context.closePath()
      context.fillStyle = gradient
      context.fill()
    }
    context.beginPath()
    context.strokeStyle = line
    context.lineWidth = 2
    context.lineJoin = 'round'
    context.lineCap = 'round'
    segment.forEach((pt, idx) => {
      if (idx === 0) context.moveTo(pt.px, pt.py)
      else context.lineTo(pt.px, pt.py)
    })
    context.stroke()
  }

  // Subtle nodes when sparse
  if (usable.value.length <= 36) {
    context.fillStyle = surface
    context.strokeStyle = line
    context.lineWidth = 1.6
    for (const point of usable.value) {
      context.beginPath()
      context.arc(x(point.stamp), y(point.value!), 2.6, 0, 2 * Math.PI)
      context.fill()
      context.stroke()
    }
  }

  // Hover crosshair and focal ring
  const activePoint = usable.value[selected.value]
  if (activePoint?.value != null) {
    const ax = x(activePoint.stamp)
    const ay = y(activePoint.value)
    context.save()
    context.setLineDash([3, 3])
    context.strokeStyle = props.dark ? '#32b8c655' : '#d7dbdd'
    context.lineWidth = 1
    context.beginPath()
    context.moveTo(ax, top)
    context.lineTo(ax, bottom)
    context.stroke()
    context.restore()

    context.beginPath()
    context.arc(ax, ay, 5, 0, 2 * Math.PI)
    context.fillStyle = surface
    context.fill()
    context.lineWidth = 2.2
    context.strokeStyle = line
    context.stroke()
  }
}

function pointAt(event: PointerEvent) {
  if (!canvas.value || !usable.value.length) return
  const box = canvas.value.getBoundingClientRect()
  const ratio = Math.max(0, Math.min(1, (event.clientX - box.left - 52) / Math.max(1, box.width - 68)))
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
    <canvas
      v-show="usable.length"
      ref="canvas"
      role="img"
      :aria-label="`${label}趋势，共 ${usable.length} 个有效点`"
      @pointermove="pointAt"
      @pointerleave="selected = -1"
    />
    <p v-if="usable.length" class="chart-reading" aria-live="off">
      <template v-if="usable[selected]">
        <span class="reading-accent">{{ display(usable[selected]!.value) }} {{ unit }}</span>
        <span class="reading-sep">·</span>
        <span>{{ display(usable[selected]!.time) }}</span>
      </template>
      <template v-else>有效样本 {{ usable.length }} / {{ points.length }} · 移动光标查看各时刻数值</template>
    </p>
  </div>
</template>

<style scoped>
.chart-reading {
  margin-top: 6px;
  font-family: var(--ds-font-mono, ui-monospace, monospace);
  font-size: 12px;
  line-height: 16px;
  color: var(--ds-ink-subtle, #839297);
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 6px;
}

.reading-accent {
  color: var(--ds-accent, #016a71);
  font-weight: 500;
}

.reading-sep {
  opacity: 0.6;
}
</style>
