<template>
  <div class="chart-wrap">
    <svg :viewBox="`0 0 ${W} ${H}`" role="img" :aria-label="title || '图表'">
      <line v-if="type !== 'pie'" v-for="(t, i) in ticks" :key="'g' + i" class="grid-line"
            :x1="PL" :y1="y(t)" :x2="W - PR" :y2="y(t)" />
      <text v-if="type !== 'pie'" v-for="(t, i) in ticks" :key="'t' + i" class="axis" :x="PL - 8" :y="y(t) + 4" text-anchor="end">
        {{ format(t) }}
      </text>
      <template v-if="type === 'bar'">
        <rect v-for="(v, i) in values" :key="'b' + i" :x="barX(i)" :y="y(v)"
              :width="barW" :height="Math.max(2, y(0) - y(v))" rx="4" :fill="color" opacity="0.85">
          <title>{{ labels[i] }}：{{ v }}</title>
        </rect>
      </template>
      <template v-else-if="type === 'line'">
        <path :d="areaPath" :fill="color" opacity="0.14" />
        <path :d="linePath" fill="none" :stroke="color" stroke-width="2.2" stroke-linejoin="round" />
        <circle v-for="(v, i) in values" :key="'c' + i" :cx="x(i)" :cy="y(v)" r="3"
                fill="#fff" :stroke="color" stroke-width="2">
          <title>{{ labels[i] }}：{{ v }}</title>
        </circle>
      </template>
      <template v-else>
        <path v-for="(s, i) in pieSlices" :key="'p' + i" :d="s.d"
              :fill="pieColors[i % pieColors.length]" opacity="0.92" stroke="#fff" stroke-width="1.5">
          <title>{{ labels[i] }}：{{ values[i] }}（{{ s.percent.toFixed(1) }}%）</title>
        </path>
        <text v-for="(s, i) in pieSlices" :key="'pl' + i" class="axis"
              :x="CX + R + 20" :y="56 + i * 22" text-anchor="start">
          <tspan :fill="pieColors[i % pieColors.length]">■</tspan>
          <tspan fill="#3a5a63"> {{ labels[i] }} {{ s.percent.toFixed(1) }}%</tspan>
        </text>
      </template>
      <text v-if="type !== 'pie'" v-for="(l, i) in labelPositions" :key="'x' + i" class="axis"
            :x="type === 'bar' ? barX(i) + barW / 2 : x(i)" :y="H - 8" text-anchor="middle">{{ type === 'bar' ? shortLabel(l) : l }}</text>
    </svg>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  type: { type: String, default: 'line' },   // line | bar
  labels: { type: Array, default: () => [] },
  values: { type: Array, default: () => [] },
  color: { type: String, default: '#0d7f74' },
  title: { type: String, default: '' },
  unit: { type: String, default: '' }
})

/* 饼图：中心与半径，切片由累计角度算出来 */
const CX = 170
const CY = 120
const R = 92

const pieColors = ['#0d7f74', '#2b7ea8', '#e0b467', '#7fb6a8', '#c98b28', '#4f9dc7', '#9a6fb0', '#c1503c']

const pieSlices = computed(() => {
  const list = props.values.map((v) => Number(v) || 0)
  const total = list.reduce((a, b) => a + b, 0) || 1
  let start = -Math.PI / 2
  return list.map((v) => {
    const angle = (v / total) * Math.PI * 2
    const end = start + angle
    const x1 = CX + R * Math.cos(start)
    const y1 = CY + R * Math.sin(start)
    const x2 = CX + R * Math.cos(end)
    const y2 = CY + R * Math.sin(end)
    const large = angle > Math.PI ? 1 : 0
    // 只画一个值时不画扇区，直接画整圆
    const d = list.length === 1
      ? `M ${CX - R} ${CY} A ${R} ${R} 0 1 1 ${CX + R} ${CY} A ${R} ${R} 0 1 1 ${CX - R} ${CY}`
      : `M ${CX} ${CY} L ${x1} ${y1} A ${R} ${R} 0 ${large} 1 ${x2} ${y2} Z`
    const slice = { d, percent: (v / total) * 100 }
    start = end
    return slice
  })
})

const W = 720
const H = 240
const PL = 54
const PR = 16
const PT = 16
const PB = 30
const TICKS = 4

const maxValue = computed(() => {
  const max = Math.max(1, ...props.values)
  const raw = max * 1.1 / TICKS
  const mag = Math.pow(10, Math.floor(Math.log10(raw)))
  const n = raw / mag
  const step = (n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10) * mag
  return step * TICKS
})
const ticks = computed(() => Array.from({ length: TICKS + 1 }, (_, i) => maxValue.value * i / TICKS))
const x = (i) => PL + (W - PL - PR) * (props.values.length <= 1 ? 0.5 : i / (props.values.length - 1))
const y = (v) => PT + (H - PT - PB) * (1 - v / maxValue.value)
const barW = computed(() => Math.min(48, (W - PL - PR) / Math.max(1, props.values.length) * 0.55))
const barX = (i) => PL + (W - PL - PR) / Math.max(1, props.values.length) * (i + 0.5) - barW.value / 2
const linePath = computed(() => props.values.map((v, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)} ${y(v).toFixed(1)}`).join(' '))
const areaPath = computed(() => props.values.length
  ? `${linePath.value} L${x(props.values.length - 1).toFixed(1)} ${y(0)} L${x(0).toFixed(1)} ${y(0)} Z` : '')
const shortLabel = (l) => {
  const maxChars = Math.max(3, Math.floor(barW.value / 7))
  const s = String(l || '')
  return s.length > maxChars ? s.slice(0, maxChars) + '…' : s
}
const labelPositions = computed(() => {
  const step = Math.ceil(props.labels.length / 8) || 1
  return props.labels.map((l, i) => (i % step === 0 || i === props.labels.length - 1) ? l : '')
})
const format = (v) => (v >= 10000 ? (v / 10000).toFixed(1) + '万' : Math.round(v))
</script>

<style scoped>
.chart-wrap { width: 100%; }
svg { width: 100%; height: auto; }
.grid-line { stroke: #eaf1f0; stroke-width: 1; }
.axis { font-size: 11px; fill: #7b949b; }
</style>