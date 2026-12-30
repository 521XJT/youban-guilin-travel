<template>
  <div>
    <el-card shadow="never" class="banner">
      <div class="banner-left">
        <div class="banner-title">AJAX 异步请求现场演示</div>
        <div class="banner-sub">
          同一个接口 <span class="mono">GET /api/v1/jdbc/overview</span>，用三种浏览器原生方式各请求一次，
          页面不会整页刷新，只更新下方卡片里的数字。
        </div>
      </div>
      <div class="banner-right">
        <div class="counter-label">本次会话内整页刷新次数</div>
        <div class="counter-value">{{ reloadCount }}</div>
        <div class="counter-foot">页面自 {{ bootTime }} 起未重新加载</div>
      </div>
    </el-card>

    <el-row :gutter="14">
      <el-col :span="8" v-for="m in methods" :key="m.key">
        <el-card shadow="never" class="way-card" :class="{ active: lastKey === m.key }">
          <div class="way-head">
            <div>
              <div class="way-name">{{ m.name }}</div>
              <div class="way-sub">{{ m.desc }}</div>
            </div>
            <el-tag size="small" effect="plain" :type="m.tagType">{{ m.tag }}</el-tag>
          </div>
          <el-button type="primary" size="small" :loading="busy === m.key" @click="send(m.key)">{{ m.action }}</el-button>
          <div class="way-result">
            <template v-if="results[m.key]">
              <div class="kv"><span>HTTP 状态</span><b>{{ results[m.key].status }}</b></div>
              <div class="kv"><span>耗时</span><b>{{ results[m.key].ms }} ms</b></div>
              <div class="kv"><span>业务码 / 订单量</span><b>{{ results[m.key].code }} / {{ results[m.key].totalOrders }} 笔</b></div>
              <div class="kv"><span>解析方式</span><b>{{ results[m.key].parse }}</b></div>
              <div class="snippet">{{ results[m.key].snippet }}</div>
            </template>
            <div v-else class="empty">尚未发起请求</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="14">
      <el-col :span="14">
        <el-card shadow="never" class="block">
          <template #header>
            <div class="card-head">
              <span>局部刷新 · 只重画这一块卡片</span>
              <el-radio-group v-model="days" size="small" @change="loadTrend">
                <el-radio-button :value="3">近 3 天</el-radio-button>
                <el-radio-button :value="7">近 7 天</el-radio-button>
                <el-radio-button :value="14">近 14 天</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <div v-loading="trendLoading">
            <SimpleChart type="bar" :labels="trendLabels" :values="trendValues" title="订单量" color="#2b7ea8" />
            <el-table :data="trendRows" size="small" border max-height="150" style="margin-top: 8px">
              <el-table-column prop="date" label="日期" width="130" />
              <el-table-column prop="orderCount" label="订单量" width="100" align="right" />
              <el-table-column label="成交额" align="right">
                <template #default="{ row }">¥{{ money(row.amount) }}</template>
              </el-table-column>
            </el-table>
          </div>
          <div class="hint">
            切换天数时只替换本卡片内的图表与表格 DOM，地址栏、侧边栏、其它卡片都不动——
            这就是「无刷新更新局部页面」的直观效果。本次查询耗时 {{ trendMillis }} ms。
          </div>
        </el-card>
      </el-col>

      <el-col :span="10">
        <el-card shadow="never" class="block">
          <template #header>
            <div class="card-head">
              <span>请求日志 · 每次异步调用的时间线</span>
              <el-button size="small" text type="primary" @click="logs = []">清空</el-button>
            </div>
          </template>
          <el-timeline style="padding-left: 6px; max-height: 330px; overflow: auto">
            <el-timeline-item v-for="(log, i) in logs" :key="i" :timestamp="log.time" placement="top"
                              :type="log.ok ? 'success' : 'danger'" size="normal">
              <div class="log-title">{{ log.via }} · {{ log.url }}</div>
              <div class="log-sub">状态 {{ log.status }} · 用时 {{ log.ms }} ms · {{ log.note }}</div>
            </el-timeline-item>
            <el-empty v-if="!logs.length" description="点击上方按钮发起请求" :image-size="50" />
          </el-timeline>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="block">
      <template #header>
        <div class="card-head"><span>为什么叫 AJAX · 与同步提交表单的区别</span></div>
      </template>
      <el-row :gutter="16">
        <el-col :span="12">
          <el-alert type="warning" :closable="false" show-icon title="传统同步提交" description="表单 submit → 浏览器等待 → 服务器返回一整张新页面 → 整页重绘，滚动位置和输入内容全部丢失。" />
        </el-col>
        <el-col :span="12">
          <el-alert type="success" :closable="false" show-icon title="本系统实际做法（AJAX）" description="前端 JS 用 XMLHttpRequest / fetch / axios 发请求 → 后端只返回 JSON → 前端把 JSON 渲染进局部区域，页面其余部分保持不变。" />
        </el-col>
      </el-row>
      <pre class="code">{{ codeSample }}</pre>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import SimpleChart from '../components/SimpleChart.vue'
import { jdbcOverview, jdbcTrend } from '../api'

const reloadCount = ref(0)
const bootTime = ref(new Date().toLocaleTimeString('zh-CN'))
const busy = ref('')
const lastKey = ref('')
const results = reactive({})
const logs = ref([])
const days = ref(7)
const trendRows = ref([])
const trendMillis = ref(0)
const trendLoading = ref(false)

const methods = [
  { key: 'xhr', name: 'XMLHttpRequest', desc: '最早的原生写法，监听 onreadystatechange', action: '用 XHR 发一次', tag: '原生', tagType: 'info' },
  { key: 'fetch', name: 'fetch / Promise', desc: 'ES6 之后的标准 API，返回 Promise', action: '用 fetch 发一次', tag: 'Promise', tagType: 'warning' },
  { key: 'axios', name: 'axios（工程封装）', desc: '本项目 request.js 用的就是它，带拦截器', action: '用 axios 发一次', tag: '项目在用', tagType: 'success' }
]

const codeSample = [
  '// 1) 原生 XMLHttpRequest：四步走',
  'const xhr = new XMLHttpRequest()',
  "xhr.open('GET', '/api/v1/jdbc/overview')",
  "xhr.setRequestHeader('Authorization', 'Bearer ' + localStorage.getItem('glt_token'))",
  'xhr.onreadystatechange = () => {',
  '  if (xhr.readyState === 4 && xhr.status === 200) {',
  '    const body = JSON.parse(xhr.responseText)',
  '    overview.value = body.data   // 只改这一块数据，页面不跳转',
  '  }',
  '}',
  'xhr.send()',
  '',
  '// 2) 同一件事用 fetch，写起来少一半代码',
  "const res = await fetch('/api/v1/jdbc/overview', { headers: { Authorization: 'Bearer ' + token } })",
  'const body = await res.json()',
  'overview.value = body.data'
].join('\n')

const money = (v) => Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const trendLabels = computed(() => trendRows.value.map((r) => String(r.date).slice(5)))
const trendValues = computed(() => trendRows.value.map((r) => Number(r.orderCount || 0)))

function pushLog(via, url, status, ms, note, ok) {
  logs.value.unshift({ time: new Date().toLocaleTimeString('zh-CN'), via, url, status, ms, note, ok })
  if (logs.value.length > 30) {
    logs.value.pop()
  }
}

function token() {
  return localStorage.getItem('glt_token') || ''
}

/* 方式一：原生 XMLHttpRequest */
function viaXhr() {
  return new Promise((resolve, reject) => {
    const started = performance.now()
    const xhr = new XMLHttpRequest()
    xhr.open('GET', '/api/v1/jdbc/overview')
    xhr.setRequestHeader('Authorization', 'Bearer ' + token())
    xhr.onreadystatechange = () => {
      if (xhr.readyState !== 4) {
        return
      }
      const ms = Math.round(performance.now() - started)
      if (xhr.status === 200) {
        const body = JSON.parse(xhr.responseText)
        resolve({ status: xhr.status, ms, body, parse: 'JSON.parse(responseText)' })
      } else {
        reject(new Error('HTTP ' + xhr.status))
      }
    }
    xhr.send()
  })
}

/* 方式二：fetch */
async function viaFetch() {
  const started = performance.now()
  const res = await fetch('/api/v1/jdbc/overview', { headers: { Authorization: 'Bearer ' + token() } })
  const body = await res.json()
  return { status: res.status, ms: Math.round(performance.now() - started), body, parse: 'await res.json()' }
}

/* 方式三：axios（项目统一封装） */
async function viaAxios() {
  const started = performance.now()
  const data = await jdbcOverview()
  return { status: 200, ms: Math.round(performance.now() - started), body: { code: 200, data }, parse: 'axios 响应拦截器' }
}

async function send(key) {
  busy.value = key
  lastKey.value = key
  try {
    let r
    if (key === 'xhr') {
      r = await viaXhr()
    } else if (key === 'fetch') {
      r = await viaFetch()
    } else {
      r = await viaAxios()
    }
    const data = r.body.data || {}
    results[key] = {
      status: r.status,
      ms: r.ms,
      code: r.body.code,
      totalOrders: data.totalOrders,
      parse: r.parse,
      snippet: JSON.stringify(r.body).slice(0, 96) + '…'
    }
    pushLog(methods.find((m) => m.key === key).name, '/api/v1/jdbc/overview', r.status, r.ms, '订单 ' + data.totalOrders + ' 笔', true)
  } catch (e) {
    ElMessage.error('请求失败：' + e.message)
    pushLog(key, '/api/v1/jdbc/overview', 0, 0, e.message, false)
  } finally {
    busy.value = ''
  }
}

async function loadTrend() {
  trendLoading.value = true
  const started = performance.now()
  try {
    const res = await jdbcTrend({ days: days.value })
    trendRows.value = res.rows || []
    trendMillis.value = res.queryMillis || Math.round(performance.now() - started)
    pushLog('axios', '/api/v1/jdbc/trend?days=' + days.value, 200, Math.round(performance.now() - started), '局部刷新 ' + days.value + ' 天', true)
  } finally {
    trendLoading.value = false
  }
}

onMounted(loadTrend)
</script>

<style scoped>
.banner { border-radius: 10px; margin-bottom: 14px; background: linear-gradient(120deg, #0e2a30 0%, #10474a 60%, #0d7f74 100%); border: 0; }
.banner :deep(.el-card__body) { display: flex; justify-content: space-between; align-items: center; color: #eaf4f2; }
.banner-title { font-size: 18px; font-weight: 600; letter-spacing: 0.5px; }
.banner-sub { font-size: 12.5px; color: #b9d6d3; margin-top: 6px; line-height: 1.7; max-width: 720px; }
.banner-right { text-align: right; }
.counter-label { font-size: 12px; color: #b9d6d3; }
.counter-value { font-size: 34px; font-weight: 700; line-height: 1.1; color: #ffffff; }
.counter-foot { font-size: 11.5px; color: #9fc4c1; }
.way-card { border-radius: 10px; height: 100%; }
.way-card.active { border-color: #0d7f74; box-shadow: 0 4px 14px rgba(13, 127, 116, 0.12); }
.way-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 8px; margin-bottom: 10px; }
.way-name { font-size: 14.5px; font-weight: 600; color: #12333b; }
.way-sub { font-size: 12px; color: #8aa0a7; margin-top: 3px; }
.way-result { margin-top: 12px; border-top: 1px dashed #e4ecec; padding-top: 10px; min-height: 132px; }
.kv { display: flex; justify-content: space-between; font-size: 12.5px; color: #6b828a; padding: 2px 0; }
.kv b { color: #12333b; font-weight: 600; }
.snippet { margin-top: 8px; background: #f5f9f9; border-radius: 6px; padding: 6px 8px; font-family: Consolas, monospace; font-size: 11px; color: #55808a; word-break: break-all; }
.empty { font-size: 12.5px; color: #a8bcc1; text-align: center; padding-top: 30px; }
.block { margin-top: 14px; border-radius: 10px; }
.card-head { display: flex; align-items: center; justify-content: space-between; font-size: 14px; color: #23454d; }
.hint { margin-top: 8px; font-size: 12.5px; color: #7b949b; line-height: 1.8; }
.mono { font-family: Consolas, monospace; font-size: 12px; color: #cfe6e3; }
.log-title { font-size: 12.5px; color: #23454d; }
.log-sub { font-size: 11.5px; color: #8aa0a7; margin-top: 2px; }
.code { background: #0e2a30; color: #cfe6e3; border-radius: 8px; padding: 12px 14px; font-size: 12px; line-height: 1.75; overflow: auto; margin: 12px 0 0; }
</style>
