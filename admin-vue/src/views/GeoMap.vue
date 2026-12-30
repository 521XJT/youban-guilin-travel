<template>
  <div class="geo-page">
    <div class="geo-toolbar">
      <div class="geo-title">
        <h2>地图与定位</h2>
        <p>景区与景点的真实坐标（WGS-84）· 以你当前位置为中心算直线距离 · 不依赖第三方地图 Key</p>
      </div>
      <div class="geo-actions">
        <el-tag :type="me ? 'success' : 'info'" effect="plain">{{ geoText }}</el-tag>
        <el-select v-model="radiusKm" size="default" style="width: 120px" @change="reload">
          <el-option v-for="r in [2, 5, 10, 20, 50]" :key="r" :label="r + ' 公里'" :value="r" />
        </el-select>
        <el-button @click="locate">重新定位</el-button>
        <el-button type="primary" plain :loading="loading" @click="reload">刷新</el-button>
      </div>
    </div>

    <div class="geo-body">
      <div class="geo-canvas">
        <svg viewBox="0 0 1000 640" class="geo-svg">
          <defs>
            <radialGradient id="meGlow" cx="50%" cy="50%" r="50%">
              <stop offset="0%" stop-color="#409eff" stop-opacity="0.35" />
              <stop offset="100%" stop-color="#409eff" stop-opacity="0" />
            </radialGradient>
          </defs>
          <rect x="0" y="0" width="1000" height="640" fill="#f7fbff" />
          <g stroke="#e3edf7" stroke-width="1">
            <line v-for="gx in gridX" :key="'x' + gx" :x1="gx" y1="0" :x2="gx" y2="640" />
            <line v-for="gy in gridY" :key="'y' + gy" x1="0" :y1="gy" x2="1000" :y2="gy" />
          </g>

          <!-- 以我为中心的等距圈：半径按当前投影比例换算，仅示意 -->
          <g v-if="mePoint">
            <circle :cx="mePoint.x" :cy="mePoint.y" :r="ringPx(radiusKm)" fill="none" stroke="#90c4f7"
                    stroke-width="1.2" stroke-dasharray="6 6" />
            <circle :cx="mePoint.x" :cy="mePoint.y" :r="ringPx(radiusKm / 2)" fill="none" stroke="#bcd9f6"
                    stroke-width="1" stroke-dasharray="4 6" />
            <circle :cx="mePoint.x" :cy="mePoint.y" r="46" fill="url(#meGlow)" />
            <circle :cx="mePoint.x" :cy="mePoint.y" r="7" fill="#1677ff" stroke="#fff" stroke-width="2.5" />
            <text :x="mePoint.x + 12" :y="mePoint.y - 10" class="geo-me-text">我的位置</text>
          </g>

          <!-- 景点：小圆点，命中半径内的高亮 -->
          <g v-for="p in attrPoints" :key="'a' + p.id" class="geo-attr" @click="pick({ kind: 'attr', item: p.raw })">
            <circle :cx="p.x" :cy="p.y" :r="p.inRange ? 5 : 3.4"
                    :fill="p.inRange ? '#67c23a' : '#b7c6d8'" stroke="#fff" stroke-width="1.3" />
            <title>{{ p.raw.attrName }}</title>
          </g>

          <!-- 景区：按承载量定半径，带名称 -->
          <g v-for="s in spotPoints" :key="'s' + s.id" class="geo-spot" @click="pick({ kind: 'spot', item: s.raw })">
            <circle :cx="s.x" :cy="s.y" :r="s.r" :fill="s.inRange ? 'rgba(64,158,255,0.22)' : 'rgba(144,147,153,0.16)'"
                    :stroke="s.inRange ? '#409eff' : '#c0c4cc'" stroke-width="2" />
            <circle :cx="s.x" :cy="s.y" r="4.5" :fill="s.inRange ? '#1677ff' : '#909399'" />
            <text :x="s.x" :y="s.labelY" text-anchor="middle"
                  class="geo-spot-text" :class="{ below: s.below }">{{ s.raw.spotName }}</text>
          </g>
        </svg>
        <div class="geo-legend">
          <span><i class="dot spot" />景区（圆大小＝最大承载量）</span>
          <span><i class="dot attr" />景点</span>
          <span><i class="dot near" />在半径内</span>
          <span class="muted">等距投影示意，非真实底图；坐标 WGS-84</span>
        </div>
      </div>

      <div class="geo-side">
        <div class="geo-side-head">
          <span>附近景区 · {{ nearSpots.length }} 个</span>
          <span class="muted" v-if="me">半径 {{ radiusKm }} 公里</span>
          <span class="muted" v-else>未定位，按默认中心排序</span>
        </div>
        <div class="geo-list">
          <div v-for="s in nearSpots" :key="s.id" class="geo-row" @click="pick({ kind: 'spot', item: s })">
            <div class="geo-row-main">
              <div class="geo-row-name">{{ s.spotName }}</div>
              <div class="geo-row-sub">{{ s.regionName }} · {{ s.spotLevel }} · 承载 {{ s.maxCapacity || '-' }} 人</div>
            </div>
            <div class="geo-row-right">
              <div class="geo-dist">{{ s.distanceText }}</div>
              <a :href="navLink(s)" target="_blank" class="geo-nav" @click.stop>导航</a>
            </div>
          </div>
          <el-empty v-if="!nearSpots.length" description="半径内没有景区，换个半径试试" :image-size="70" />
        </div>
      </div>
    </div>

    <el-dialog v-model="detailOpen" :title="detailTitle" width="440px">
      <div v-if="detail" class="geo-detail">
        <div class="geo-detail-row"><span>类型</span><b>{{ detail.kind === 'spot' ? '景区' : '景点' }}</b></div>
        <div class="geo-detail-row"><span>所属</span><b>{{ detail.region }}</b></div>
        <div class="geo-detail-row"><span>坐标</span><b>{{ detail.lat }}, {{ detail.lng }}</b></div>
        <div class="geo-detail-row"><span>距我</span><b>{{ detail.distanceText }}</b></div>
        <div class="geo-detail-row" v-if="detail.extra"><span>承载</span><b>{{ detail.extra }}</b></div>
      </div>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
        <el-button type="primary" @click="openNav">在高德打开</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { geoPoints } from '../api'
import { currentPosition, resetPosition, navUrl } from '../utils/geo'

const DEFAULT_CENTER = { lat: 25.273566, lng: 110.290063 }
const spots = ref([])
const attrs = ref([])
const me = ref(null)
const radiusKm = ref(10)
const loading = ref(false)
const detailOpen = ref(false)
const detail = ref(null)

const geoText = computed(() => {
  if (!me.value) return '未定位（用默认中心）'
  return '已定位' + (me.value.accuracy ? '+/- ' + me.value.accuracy + ' 米' : '')
})

const center = computed(() => me.value || DEFAULT_CENTER)

function toRad(d) { return (d * Math.PI) / 180 }
function haversine(a, b) {
  const R = 6371000
  const dLat = toRad(b.lat - a.lat)
  const dLng = toRad(b.lng - a.lng)
  const s = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * Math.sin(dLng / 2) ** 2
  return 2 * R * Math.asin(Math.sqrt(s))
}
function distanceText(meter) {
  if (meter == null) return '--'
  return meter < 1000 ? Math.round(meter) + ' 米' : (meter / 1000).toFixed(1) + ' 公里'
}

/* ---------------- 投影：把经纬度按包围盒铺到 1000x640 ---------------- */
const PAD = 70
const bounds = computed(() => {
  const pts = [...spots.value, ...attrs.value].filter((p) => p.latitude && p.longitude)
  const all = pts.map((p) => ({ lat: Number(p.latitude), lng: Number(p.longitude) }))
  if (me.value) all.push(me.value)
  if (!all.length) all.push(DEFAULT_CENTER)
  const lats = all.map((p) => p.lat)
  const lngs = all.map((p) => p.lng)
  const minLat = Math.min(...lats), maxLat = Math.max(...lats)
  const minLng = Math.min(...lngs), maxLng = Math.max(...lngs)
  // 单点或极窄范围时给一个最小跨度，避免除零
  const spanLat = Math.max(maxLat - minLat, 0.05)
  const spanLng = Math.max(maxLng - minLng, 0.05)
  return { minLat, maxLat, minLng, maxLng, spanLat, spanLng }
})

function project(lat, lng) {
  const b = bounds.value
  const x = PAD + ((Number(lng) - b.minLng) / b.spanLng) * (1000 - PAD * 2)
  const y = PAD + ((b.maxLat - Number(lat)) / b.spanLat) * (640 - PAD * 2)
  return { x: Math.round(x * 10) / 10, y: Math.round(y * 10) / 10 }
}

/** 每像素代表多少公里：用于把半径画成圆，只是示意 */
const kmPerPx = computed(() => {
  const b = bounds.value
  const heightKm = b.spanLat * 111
  return heightKm / (640 - PAD * 2)
})
function ringPx(km) {
  const r = km / (kmPerPx.value || 1)
  return Math.max(6, Math.min(r, 620))
}

const gridX = [100, 200, 300, 400, 500, 600, 700, 800, 900]
const gridY = [80, 160, 240, 320, 400, 480, 560]

function spotDistance(s) {
  if (!s.latitude || !s.longitude) return null
  return haversine(center.value, { lat: Number(s.latitude), lng: Number(s.longitude) })
}

const nearSpots = computed(() => {
  const max = radiusKm.value * 1000
  return spots.value
    .map((s) => {
      const d = spotDistance(s)
      return { ...s, distance: d, distanceText: distanceText(d), inRange: d != null && d <= max }
    })
    .filter((s) => s.distance != null)
    .sort((a, b) => a.distance - b.distance)
})

const spotPoints = computed(() => {
  const max = radiusKm.value * 1000
  const pts = nearSpots.value.map((s) => {
    const p = project(s.latitude, s.longitude)
    const cap = Number(s.maxCapacity || 5000)
    const r = Math.max(11, Math.min(26, 9 + Math.sqrt(cap) / 12))
    return { id: s.id, raw: s, x: p.x, y: p.y, r, inRange: s.distance <= max, below: false }
  })
  // 阳朔一带点位密集：按名称宽度做一次标签矩形避让，先上后下、再上下偏移
  const placed = []
  pts.slice().sort((a, b) => a.y - b.y).forEach((p) => {
    const name = String(p.raw.spotName || '')
    const halfW = (name.length * 7 + 10) / 2
    const candidates = [
      { y: p.y - p.r - 8, below: false },
      { y: p.y + p.r + 16, below: true },
      { y: p.y - p.r - 26, below: false },
      { y: p.y + p.r + 34, below: true }
    ]
    let picked = null
    for (const c of candidates) {
      const rect = { x1: p.x - halfW, x2: p.x + halfW, y1: c.y - 10, y2: c.y + 4 }
      const hit = placed.some((r) => !(rect.x2 < r.x1 || rect.x1 > r.x2 || rect.y2 < r.y1 || rect.y1 > r.y2))
      if (!hit) {
        picked = { ...c, rect }
        break
      }
    }
    if (!picked) {
      picked = { y: p.y - p.r - 8, below: false, rect: { x1: p.x - halfW, x2: p.x + halfW, y1: p.y - p.r - 18, y2: p.y - p.r - 4 } }
    }
    p.labelY = picked.y
    p.below = picked.below
    placed.push(picked.rect)
  })
  return pts
})

const attrPoints = computed(() => {
  const max = radiusKm.value * 1000
  return attrs.value
    .filter((a) => a.latitude && a.longitude)
    .map((a) => {
      const p = project(a.latitude, a.longitude)
      const d = haversine(center.value, { lat: Number(a.latitude), lng: Number(a.longitude) })
      return { id: a.id, raw: a, x: p.x, y: p.y, inRange: d <= max, distance: d }
    })
})

function navLink(s) {
  return navUrl(Number(s.latitude), Number(s.longitude), s.spotName)
}

function pick(payload) {
  const it = payload.item
  const isSpot = payload.kind === 'spot'
  const d = isSpot ? it.distance : haversine(center.value, { lat: Number(it.latitude), lng: Number(it.longitude) })
  const spotName = isSpot ? it.spotName : (spots.value.find((s) => s.id === it.spotId) || {}).spotName
  detail.value = {
    kind: payload.kind,
    name: isSpot ? it.spotName : it.attrName,
    region: isSpot ? (it.regionName || '-') : (spotName || '-'),
    lat: Number(it.latitude).toFixed(6),
    lng: Number(it.longitude).toFixed(6),
    rawLat: Number(it.latitude),
    rawLng: Number(it.longitude),
    distanceText: distanceText(d),
    extra: isSpot ? (it.maxCapacity || '-') + ' 人 / 预警 ' + (it.warnCapacity || '-') : (it.ticketPrice ? it.ticketPrice + ' 元' : null)
  }
  detailTitle.value = detail.value.name
  detailOpen.value = true
}
const detailTitle = ref('')

function openNav() {
  if (!detail.value) return
  window.open(navUrl(detail.value.rawLat, detail.value.rawLng, detail.value.name), '_blank')
}

async function locate() {
  resetPosition()
  const pos = await currentPosition()
  me.value = pos
  if (!pos) ElMessage.warning('浏览器未授权定位，已回退到默认中心（象鼻山）')
}

async function reload() {
  loading.value = true
  try {
    const view = await geoPoints()
    spots.value = (view && view.spots) || []
    attrs.value = (view && view.attractions) || []
  } catch (e) {
    ElMessage.error('加载地图数据失败：' + e.message)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  me.value = await currentPosition()
  await reload()
})
</script>

<style scoped>
.geo-page { padding: 4px 2px 20px; }
.geo-toolbar { display: flex; justify-content: space-between; align-items: flex-end; gap: 16px; margin-bottom: 14px; }
.geo-title h2 { margin: 0 0 4px; font-size: 20px; }
.geo-title p { margin: 0; color: #7a8899; font-size: 12.5px; }
.geo-actions { display: flex; align-items: center; gap: 10px; }
.geo-body { display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: 14px; align-items: start; }
.geo-canvas { background: #fff; border: 1px solid #e6eef7; border-radius: 10px; padding: 8px 8px 0; }
.geo-svg { width: 100%; height: auto; display: block; border-radius: 8px; }
.geo-spot { cursor: pointer; }
.geo-attr { cursor: pointer; }
.geo-spot-text { font-size: 13px; fill: #1f2d3d; font-weight: 600; }
.geo-spot-cap { font-size: 10px; fill: #409eff; }
.geo-me-text { font-size: 12px; fill: #1677ff; font-weight: 600; }
.geo-legend { display: flex; flex-wrap: wrap; gap: 14px; padding: 8px 6px 10px; color: #6b7a8c; font-size: 12px; }
.geo-legend .dot { display: inline-block; width: 10px; height: 10px; border-radius: 50%; margin-right: 5px; }
.geo-legend .dot.spot { background: rgba(64, 158, 255, 0.35); border: 1.5px solid #409eff; }
.geo-legend .dot.attr { background: #67c23a; }
.geo-legend .dot.near { background: #1677ff; }
.geo-legend .muted { color: #a3aebd; }
.geo-side { background: #fff; border: 1px solid #e6eef7; border-radius: 10px; overflow: hidden; }
.geo-side-head { display: flex; justify-content: space-between; align-items: center; padding: 12px 14px; font-size: 13px; font-weight: 600; border-bottom: 1px solid #eef3f9; }
.geo-side-head .muted { font-weight: 400; color: #94a1b2; font-size: 12px; }
.geo-list { max-height: 620px; overflow: auto; }
.geo-row { display: flex; justify-content: space-between; gap: 10px; padding: 11px 14px; border-bottom: 1px dashed #eef3f9; cursor: pointer; }
.geo-row:hover { background: #f5faff; }
.geo-row-name { font-size: 13.5px; font-weight: 600; color: #1f2d3d; }
.geo-row-sub { font-size: 11.5px; color: #94a1b2; margin-top: 3px; }
.geo-row-right { text-align: right; white-space: nowrap; }
.geo-dist { font-size: 12.5px; color: #1677ff; font-weight: 600; }
.geo-nav { font-size: 11.5px; color: #409eff; text-decoration: none; }
.geo-detail-row { display: flex; justify-content: space-between; padding: 8px 0; border-bottom: 1px dashed #eef3f9; font-size: 13px; }
.geo-detail-row span { color: #7a8899; }
@media (max-width: 1180px) { .geo-body { grid-template-columns: minmax(0, 1fr); } }
</style>
