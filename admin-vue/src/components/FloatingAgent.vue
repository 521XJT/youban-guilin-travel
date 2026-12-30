<template>
  <!-- ============ 悬浮球（可自由拖动，带名字） ============ -->
  <div v-if="!open" class="fa-ball" :class="{ dragging: dragging }" :style="ballStyle"
       @pointerdown="onBallDown" @pointermove="onBallMove" @pointerup="onBallUp"
       @pointercancel="onBallUp">
    <div class="fa-ball-inner">
      <span class="fa-ball-icon">桂</span>
    </div>
    <div class="fa-ball-label" :class="labelSide">
      <span class="fa-name">{{ name }}</span>
      <span class="fa-sub">{{ tips }}</span>
    </div>
    <span class="fa-badge" v-if="alertCount > 0">{{ alertCount }}</span>
    <div class="fa-hint" v-if="showHint && !dragging">按住可拖动 · 点我提问</div>
  </div>

  <!-- ============ 对话框（可拖动，跟随悬浮球位置） ============ -->
  <div v-else class="fa-panel" :style="panelStyle">
    <div class="fa-head" @pointerdown="onPanelDown" @pointermove="onPanelMove" @pointerup="onPanelUp"
         @pointercancel="onPanelUp">
      <div class="fa-head-left">
        <span class="fa-avatar">桂</span>
        <div>
          <div class="fa-title">{{ name }}</div>
          <div class="fa-title-sub">
            {{ status.remoteEnabled ? ('大模型：' + status.provider) : '本地模板模式（离线可用）' }}
            · {{ permissionLabel }} · {{ geoText }}
          </div>
        </div>
      </div>
      <div class="fa-head-right">
        <span class="fa-btn" title="新对话" @click.stop="newSession">新对话</span>
        <span class="fa-btn" title="最小化" @click.stop="open = false">—</span>
        <span class="fa-btn fa-close" title="关闭" @click.stop="open = false">×</span>
      </div>
    </div>

    <div ref="listRef" class="fa-body">
      <!-- 今日简报：系统主动推给你的结论，而不是等你查 -->
      <div class="fa-brief" v-if="briefing">
        <div class="fa-brief-head">
          <span class="fa-brief-title">今日简报</span>
          <span class="fa-brief-src">{{ briefing.provider === 'rule-engine' ? '规则引擎' : briefing.provider }}</span>
          <span class="fa-brief-toggle" @click="briefOpen = !briefOpen">{{ briefOpen ? '收起' : '展开' }}</span>
        </div>
        <div class="fa-brief-summary">{{ briefing.summary }}</div>
        <div v-show="briefOpen" class="fa-brief-list">
          <div v-for="it in briefing.items" :key="it.code" class="fa-brief-item">
            <div class="fa-brief-line">
              <span class="fa-dot" :class="it.level"></span>
              <span class="fa-brief-t">{{ it.title }}</span>
              <span class="fa-brief-metric" v-if="it.metric">{{ it.metric }}</span>
            </div>
            <div class="fa-brief-detail">{{ it.detail }}</div>
            <div class="fa-brief-action" v-if="it.action">
              <el-button size="small" type="primary" plain @click="runAction(it)">{{ it.action.label }}</el-button>
            </div>
          </div>
        </div>
      </div>

      <div v-for="(m, i) in messages" :key="i" :class="['fa-line', m.role === 'user' ? 'me' : 'ai']">
        <div class="fa-bubble">{{ m.content }}</div>
        <div v-if="m.meta" class="fa-meta">
          <el-tag size="small" effect="plain">{{ m.meta.intentLabel }}</el-tag>
          <el-tag size="small" effect="plain" type="info" v-if="m.meta.provider">{{ m.meta.provider }}</el-tag>
          <el-tag size="small" :type="m.meta.grounded ? 'success' : 'warning'">
            {{ m.meta.grounded ? '有数据支撑' : '存在推测' }}
          </el-tag>
          <el-tag size="small" type="danger" v-if="m.meta.blocked">已拦截</el-tag>
          <span v-if="m.meta.fallback" class="fa-hint-text">（已降级为本地模板）</span>
        </div>
        <div v-if="m.meta && m.meta.columns && m.meta.columns.length" class="fa-table">
          <div class="fa-tr fa-th">
            <span v-for="c in m.meta.columns" :key="c">{{ c }}</span>
          </div>
          <div class="fa-tr" v-for="(row, ri) in m.meta.rows.slice(0, 4)" :key="ri">
            <span v-for="(cell, ci) in row" :key="ci">{{ cell }}</span>
          </div>
        </div>
        <div v-if="m.meta && m.meta.chart" class="fa-chart">
          <div class="fa-chart-title">{{ m.meta.chart.title }}</div>
          <SimpleChart :type="m.meta.chart.type" :labels="m.meta.chart.labels"
            :values="m.meta.chart.values" :unit="m.meta.chart.unit" />
        </div>
        <div v-if="m.meta && m.meta.sql" class="fa-sql">{{ m.meta.sql }}</div>

        <!-- 高危操作二次确认 -->
        <div v-if="m.meta && m.meta.pending" class="fa-confirm">
          <div class="fa-confirm-title">该操作会写入数据库，请确认</div>
          <div class="fa-confirm-row" v-for="(v, k) in visibleSlots(m.meta.pending)" :key="k">
            <span class="fa-k">{{ slotLabel(k) }}</span><span>{{ v }}</span>
          </div>
          <div class="fa-confirm-btns">
            <el-button size="small" @click="confirmAction(false)">取消</el-button>
            <el-button size="small" type="primary" @click="confirmAction(true)">确认执行</el-button>
          </div>
        </div>
      </div>
      <!-- 流式思考过程：真实阶段，不是装饰 -->
      <div v-if="streaming && currentSteps.length" class="fa-think">
        <div class="fa-think-title">思考过程</div>
        <div class="fa-think-step" v-for="(s, i) in currentSteps" :key="i">
          <span class="fa-think-ok">✓</span>
          <span class="fa-think-name">{{ s.step }}</span>
          <span class="fa-think-detail">{{ s.detail }}</span>
        </div>
      </div>

      <!-- 流式回答：逐段打出来 -->
      <div v-if="streaming && streamText" class="fa-line ai">
        <div class="fa-bubble">{{ streamText }}<span class="fa-caret">▍</span></div>
      </div>

      <div v-if="sending && !currentSteps.length" class="fa-typing">正在识别意图并查询平台数据…</div>
      <div v-if="!messages.length" class="fa-empty">
        我是 {{ name }}，可以帮你查景点票价、推荐景点、找民宿、看实时客流、规划行程，<br />
        也能做订单统计、游客画像、自然语言查数据库。
      </div>
    </div>

    <div class="fa-suggest">
      <span v-for="q in (lastSuggestions.length ? lastSuggestions : quick)" :key="q"
            class="fa-chip" @click="ask(q)">{{ q }}</span>
    </div>

    <div class="fa-input">
      <el-input v-model="input" size="default" placeholder="问点什么，例如：帮我统计本周所有订单"
                @keyup.enter="send" />
      <el-button type="primary" :loading="sending" @click="send">发送</el-button>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { agentChat, agentConfirm, agentStatus, dashboardInsights, agentQuickAction, agentChatStream } from '../api'
import SimpleChart from './SimpleChart.vue'
import { useUserStore } from '../store/user'
import { currentPosition } from '../utils/geo'

/* ---------------- 基础配置 ---------------- */
const NAME_KEY = 'glt_agent_name'
const POS_KEY = 'glt_agent_ball_pos'
const SESSION_KEY = 'glt_agent_session'
const name = ref(localStorage.getItem(NAME_KEY) || '桂小智')
const tips = 'AI 旅游助手'

const open = ref(false)
const sending = ref(false)
const input = ref('')
const messages = ref([])
const listRef = ref(null)
const sessionNo = ref(localStorage.getItem(SESSION_KEY) || null)
const status = reactive({ remoteEnabled: false, provider: '', permission: '' })
const dragging = ref(false)
const showHint = ref(true)
/** 今日简报（主动洞察） */
const briefing = ref(null)
const briefOpen = ref(true)
/** 流式思考过程 */
const streaming = ref(false)
const streamText = ref('')
const currentSteps = ref([])
const expandedSteps = ref({})
const alertCount = computed(() => {
  const b = briefing.value
  return b ? (b.dangerCount || 0) + (b.warnCount || 0) : 0
})

const quick = ['帮我统计本周所有订单', '分析一下游客画像', '查询本月订单金额最高的前5个商品', '我在哪？附近有什么景点']
const geo = ref(null)
const geoText = computed(() => {
  if (!geo.value) return '未定位'
  return geo.value.accuracy ? `定位 ±${geo.value.accuracy} 米` : '已定位'
})
const permissionLabel = computed(() => ({
  ADMIN: '平台管理员', OPERATOR: '运营人员', VISITOR: '游客'
}[status.permission] || ''))

/* ---------------- 拖动逻辑（球与面板共用） ---------------- */
const ball = reactive({ x: window.innerWidth - 190, y: window.innerHeight - 220 })
const panel = reactive({ x: Math.max(20, window.innerWidth - 460), y: 90 })
const PANEL_W = 420
const PANEL_H = 560

function clamp(v, min, max) { return Math.min(Math.max(v, min), max) }

function loadPos() {
  try {
    const saved = JSON.parse(localStorage.getItem(POS_KEY) || 'null')
    if (saved && typeof saved.x === 'number') {
      ball.x = clamp(saved.x, 8, window.innerWidth - 150)
      ball.y = clamp(saved.y, 8, window.innerHeight - 90)
    }
  } catch (e) { /* 忽略损坏的本地记录 */ }
}
function savePos() {
  localStorage.setItem(POS_KEY, JSON.stringify({ x: ball.x, y: ball.y }))
}

const ballStyle = computed(() => ({ left: ball.x + 'px', top: ball.y + 'px' }))
const labelSide = computed(() => (ball.x > window.innerWidth / 2 ? 'left' : 'right'))
const panelStyle = computed(() => ({
  left: clamp(panel.x, 8, window.innerWidth - PANEL_W - 8) + 'px',
  top: clamp(panel.y, 8, window.innerHeight - PANEL_H - 8) + 'px'
}))

let shiftX = 0, shiftY = 0, moved = 0, target = null, origin = null, lastX = 0, lastY = 0

function beginDrag(e, which) {
  target = which
  origin = which === 'ball' ? ball : panel
  shiftX = e.clientX - origin.x
  shiftY = e.clientY - origin.y
  moved = 0
  lastX = e.clientX
  lastY = e.clientY
  dragging.value = true
  showHint.value = false
  // 指针捕获在部分环境（含合成事件）会抛错，失败不影响拖动
  try {
    if (e.currentTarget.setPointerCapture) e.currentTarget.setPointerCapture(e.pointerId)
  } catch (err) { /* 忽略 */ }
}
function moveDrag(e) {
  if (!dragging.value || !origin) return
  // 用两次事件的坐标差累计位移：比 movementX 更可靠（合成事件里 movementX 常为 0）
  moved += Math.abs(e.clientX - lastX) + Math.abs(e.clientY - lastY)
  lastX = e.clientX
  lastY = e.clientY
  const maxX = target === 'ball' ? window.innerWidth - 120 : window.innerWidth - PANEL_W - 8
  const maxY = target === 'ball' ? window.innerHeight - 60 : window.innerHeight - PANEL_H - 8
  origin.x = clamp(e.clientX - shiftX, 8, Math.max(8, maxX))
  origin.y = clamp(e.clientY - shiftY, 8, Math.max(8, maxY))
}
function endDrag() {
  if (dragging.value && target === 'ball') savePos()
  dragging.value = false
  origin = null
  target = null
}

function onBallDown(e) { beginDrag(e, 'ball') }
function onBallMove(e) { moveDrag(e) }
function onBallUp() {
  const wasDrag = moved > 6
  endDrag()
  if (!wasDrag) openPanel()
}
function onPanelDown(e) {
  if (e.target.closest('.fa-btn')) return
  beginDrag(e, 'panel')
}
function onPanelMove(e) { moveDrag(e) }
function onPanelUp() { endDrag() }

/* ---------------- 打开 / 关闭 ---------------- */
function openPanel() {
  // 面板出现在球附近，避免遮挡被点内容
  panel.x = ball.x > window.innerWidth / 2 ? ball.x - PANEL_W - 12 : ball.x + 96
  panel.y = clamp(ball.y - 80, 70, window.innerHeight - PANEL_H - 16)
  open.value = true
  if (!messages.value.length) greet()
  scrollDown()
}

/* ---------------- 对话 ---------------- */
function greet() {
  messages.value.push({
    role: 'assistant',
    content: '你好，我是 ' + name.value + '，桂林智慧旅游平台的智能助手。\n'
      + '我可以查景点门票、推荐景点、找民宿、看实时客流、帮你规划行程；管理端还能做订单统计、游客画像，'
      + '以及用自然语言查平台数据库。\n数据全部来自平台自己的库，查不到我会如实告诉你。',
    meta: { intentLabel: '能力引导', grounded: true, provider: '系统' }
  })
}

async function loadStatus() {
  try {
    const s = await agentStatus()
    Object.assign(status, s)
  } catch (e) { /* 未登录或接口不可用时静默 */ }
}

/** 主动洞察简报：进页面就拉一次，悬浮球上的红点据此显示 */
async function loadBriefing() {
  // 简报接口要求 dashboard:view，没有该权限的角色（商户/农户/景区管理员）不要发起请求，
  // 否则每条页面加载都会弹一次「没有该操作权限」的红条
  if (!useUserStore().has('dashboard:view')) return
  try {
    briefing.value = await dashboardInsights()
  } catch (e) {
    // 权限不足或接口异常时静默，不影响对话
  }
}

/** 简报里的一键执行：先二次确认，再调用后端白名单动作 */
async function runAction(item) {
  const action = item.action
  if (!action) return
  try {
    await ElMessageBox.confirm(
      '即将执行：' + action.label + '\n\n' + item.title + '\n' + item.detail,
      '确认执行建议动作', { type: 'warning', confirmButtonText: '确认执行', cancelButtonText: '取消' })
  } catch (e) {
    return
  }
  try {
    const res = await agentQuickAction({ code: action.code, params: action.params, message: '一键操作' })
    messages.value.push({
      role: 'assistant', content: res.answer,
      meta: { intentLabel: '一键执行', provider: res.provider, grounded: true,
        columns: res.tableColumns || [], rows: res.tableRows || [] }
    })
    open.value = true
    ElMessage.success('已执行并记入审计')
    loadBriefing()
    scrollDown()
  } catch (e) {
    ElMessage.error('执行失败：' + e.message)
  }
}

async function ask(text) {
  input.value = text
  await send()
}

/** 把一次回答的公共元信息抽出来，流式与普通路径共用 */
function metaOf(res) {
  return {
    intentLabel: res.intentLabel, provider: res.provider, grounded: res.grounded,
    blocked: res.blocked, fallback: res.fallback, sql: res.sql,
    columns: res.tableColumns || [], rows: res.tableRows || [],
    pending: res.needConfirm ? res.pendingAction : null,
    suggestions: res.suggestions || [], steps: currentSteps.value.slice(),
    chart: res.data && res.data.chart ? res.data.chart : null
  }
}

async function send() {
  const text = (input.value || '').trim()
  if (!text || sending.value) return
  // 定位只在提问时取一次（浏览器会记住授权），失败就按「没坐标」继续，不阻断对话
  const pos = await currentPosition()
  geo.value = pos
  const payload = { sessionNo: sessionNo.value, message: text }
  if (pos) {
    payload.lat = pos.lat
    payload.lng = pos.lng
  }
  messages.value.push({ role: 'user', content: text })
  input.value = ''
  sending.value = true
  streaming.value = true
  streamText.value = ''
  currentSteps.value = []
  scrollDown()

  // 优先走流式：能实时看到「识别意图 → 查询数据 → 生成回答」的过程
  try {
    let streamed = false
    let streamError = null
    await agentChatStream(
      payload,
      {
        onStep: (s) => {
          streamed = true
          currentSteps.value.push(s)
          scrollDown()
        },
        onChunk: (piece) => { streamed = true; streamText.value += piece; scrollDown() },
        onDone: (res) => { finishStream(res, text) }
      }
    )
    if (streamed) {
      sending.value = false
      streaming.value = false
      return
    }
  } catch (e) {
    // 流式不可用（浏览器/代理/网络）时回退到普通请求，功能不降级
    streaming.value = false
    streamText.value = ''
  }

  try {
    const res = await agentChat(payload)
    sessionNo.value = res.sessionNo
    localStorage.setItem(SESSION_KEY, res.sessionNo || '')
    messages.value.push({ role: 'assistant', content: res.answer, meta: metaOf(res) })
  } catch (e) {
    messages.value.push({ role: 'assistant', content: '调用失败：' + e.message, meta: { intentLabel: '异常', grounded: true } })
  } finally {
    sending.value = false
    currentSteps.value = []
    scrollDown()
  }
}

/** 流式完成：把完整结果落成一条助手消息 */
function finishStream(res, question) {
  streaming.value = false
  streamText.value = ''
  sessionNo.value = res.sessionNo
  localStorage.setItem(SESSION_KEY, res.sessionNo || '')
  messages.value.push({ role: 'assistant', content: res.answer, meta: metaOf(res) })
  if (res.needConfirm) {
    pendingAction.value = res.pendingAction
    confirmDialog.value = true
  }
  sending.value = false
}

const lastSuggestions = computed(() => {
  const last = [...messages.value].reverse().find((m) => m.meta && m.meta.suggestions && m.meta.suggestions.length)
  return last ? last.meta.suggestions : []
})

async function confirmAction(approved) {
  const last = [...messages.value].reverse().find((m) => m.meta && m.meta.pending)
  if (last) last.meta.pending = null
  try {
    const res = await agentConfirm({ sessionNo: sessionNo.value, approved })
    messages.value.push({
      role: 'assistant', content: res.answer,
      meta: { intentLabel: res.intentLabel, provider: res.provider, grounded: res.grounded,
        columns: res.tableColumns || [], rows: res.tableRows || [] }
    })
    ElMessage.success(approved ? '已执行并写入审计' : '已取消')
  } catch (e) {
    ElMessage.error('操作失败：' + e.message)
  }
  scrollDown()
}

function newSession() {
  sessionNo.value = null
  localStorage.removeItem(SESSION_KEY)
  messages.value = []
  greet()
}

async function scrollDown() {
  await nextTick()
  if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}

/* ---------------- 键盘快捷键 ---------------- */
function onKey(e) {
  if (e.altKey && (e.key === 'z' || e.key === 'Z')) {
    e.preventDefault()
    open.value ? (open.value = false) : openPanel()
  }
}

onMounted(() => {
  loadPos()
  loadStatus()
  loadBriefing()
  window.addEventListener('keydown', onKey)
  window.addEventListener('resize', () => { ball.x = clamp(ball.x, 8, window.innerWidth - 150) })
  setTimeout(() => { showHint.value = false }, 6000)
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKey)
  savePos()
})

const SLOT_LABEL = { spotName: '景点名称', ticketPrice: '门票价格', title: '公告标题', days: '行程天数', budget: '预算' }
const slotLabel = (k) => SLOT_LABEL[k] || k
function visibleSlots(pending) {
  const out = {}
  Object.keys(pending.slots || {}).forEach((k) => { if (!k.startsWith('_')) out[k] = pending.slots[k] })
  return out
}
</script>

<style scoped>
/* ---------- 悬浮球 ---------- */
.fa-ball {
  position: fixed;
  z-index: 3000;
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: grab;
  user-select: none;
  touch-action: none;
  transition: transform .15s ease;
}
.fa-ball:hover { transform: scale(1.04); }
.fa-ball.dragging { cursor: grabbing; transition: none; }
.fa-ball-inner {
  width: 56px; height: 56px; border-radius: 50%;
  display: grid; place-items: center;
  background: linear-gradient(140deg, #159c8d, #2b7ea8);
  box-shadow: 0 6px 18px rgba(13, 127, 116, .38);
  position: relative;
  flex-shrink: 0;
}
.fa-ball-inner::after {
  content: ''; position: absolute; inset: -4px; border-radius: 50%;
  border: 2px solid rgba(21, 156, 141, .45);
  animation: fa-pulse 2.4s ease-out infinite;
}
@keyframes fa-pulse {
  0% { transform: scale(.9); opacity: .8; }
  70% { transform: scale(1.25); opacity: 0; }
  100% { opacity: 0; }
}
.fa-ball-icon { color: #fff; font-size: 22px; font-weight: 600; }
.fa-ball-label {
  background: #fff; border-radius: 12px; padding: 6px 12px;
  box-shadow: 0 4px 14px rgba(18, 48, 58, .12);
  border: 1px solid #e2ecea; white-space: nowrap;
}
.fa-ball-label.left { order: -1; }
.fa-name { display: block; font-size: 13.5px; font-weight: 600; color: #0a6157; }
.fa-sub { display: block; font-size: 11px; color: #7b949b; }
.fa-hint {
  position: absolute; top: 64px; left: 4px;
  background: rgba(14, 42, 48, .9); color: #fff;
  font-size: 11.5px; padding: 5px 10px; border-radius: 8px; white-space: nowrap;
}

/* ---------- 对话框 ---------- */
.fa-panel {
  position: fixed; z-index: 3001;
  width: 420px; height: 560px;
  background: #fff; border-radius: 14px;
  box-shadow: 0 12px 40px rgba(18, 48, 58, .24);
  display: flex; flex-direction: column; overflow: hidden;
  border: 1px solid #e2ecea;
}
.fa-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 10px 12px; cursor: grab; user-select: none; touch-action: none;
  background: linear-gradient(120deg, #0d7f74, #2b7ea8); color: #fff;
}
.fa-head:active { cursor: grabbing; }
.fa-head-left { display: flex; align-items: center; gap: 9px; }
.fa-avatar {
  width: 32px; height: 32px; border-radius: 10px; background: rgba(255,255,255,.22);
  display: grid; place-items: center; font-weight: 600;
}
.fa-title { font-size: 14px; font-weight: 600; }
.fa-title-sub { font-size: 11px; opacity: .88; }
.fa-head-right { display: flex; align-items: center; gap: 6px; }
.fa-btn {
  padding: 3px 9px; border-radius: 8px; background: rgba(255,255,255,.18);
  font-size: 12px; cursor: pointer;
}
.fa-btn:hover { background: rgba(255,255,255,.32); }
.fa-close { font-size: 15px; line-height: 1; }

.fa-body { flex: 1; overflow-y: auto; padding: 12px; background: #f7faf9; }
.fa-line { margin-bottom: 12px; }
.fa-line.me { text-align: right; }
.fa-bubble {
  display: inline-block; max-width: 84%; text-align: left;
  padding: 9px 12px; border-radius: 11px; font-size: 13px; line-height: 1.7;
  white-space: pre-wrap; word-break: break-word;
}
.fa-line.me .fa-bubble { background: #0d7f74; color: #fff; }
.fa-line.ai .fa-bubble { background: #fff; color: #12303a; border: 1px solid #e2ecea; }
.fa-meta { display: flex; flex-wrap: wrap; gap: 5px; align-items: center; margin-top: 5px; }
.fa-hint-text { font-size: 11px; color: #7b949b; }
.fa-table { margin-top: 6px; border: 1px solid #e2ecea; border-radius: 8px; overflow: hidden; font-size: 11.5px; }
.fa-tr { display: flex; border-bottom: 1px solid #f1f6f5; }
.fa-tr:last-child { border-bottom: none; }
.fa-th { background: #eaf4f2; font-weight: 600; }
.fa-tr span { flex: 1; padding: 5px 8px; color: #12303a; word-break: break-all; }
.fa-chart { margin-top: 6px; background: #fff; border: 1px solid #e2ecea; border-radius: 8px; padding: 6px 8px; }
.fa-chart-title { font-size: 12px; font-weight: 600; color: #0a6157; margin-bottom: 2px; }
.fa-sql {
  margin-top: 6px; background: #0e2a30; color: #7fd8c6;
  font-size: 11.5px; padding: 7px 9px; border-radius: 7px; word-break: break-all;
}
.fa-confirm { margin-top: 8px; border: 1px dashed #dfa034; border-radius: 8px; padding: 9px 10px; background: #fffdf7; }
.fa-confirm-title { font-size: 12.5px; color: #95631a; font-weight: 600; margin-bottom: 5px; }
.fa-confirm-row { font-size: 12.5px; padding: 2px 0; }
.fa-k { color: #7b949b; display: inline-block; width: 76px; }
.fa-confirm-btns { margin-top: 7px; }
.fa-typing { font-size: 12px; color: #7b949b; padding: 4px 2px; }
.fa-empty { font-size: 13px; color: #7b949b; line-height: 2; }

.fa-suggest {
  display: flex; flex-wrap: wrap; gap: 6px; padding: 8px 12px 0;
  background: #fff; border-top: 1px solid #f1f6f5; max-height: 76px; overflow-y: auto;
}
.fa-chip {
  font-size: 11.5px; padding: 4px 10px; border-radius: 999px;
  background: #f1f6f5; color: #0a6157; cursor: pointer; white-space: nowrap;
}
.fa-chip:hover { background: #e3f3f0; }
.fa-input { display: flex; gap: 8px; padding: 10px 12px 12px; background: #fff; }

/* ---------- 洞察红点 ---------- */
.fa-badge {
  position: absolute; top: -4px; right: -2px;
  min-width: 20px; height: 20px; line-height: 20px; padding: 0 5px;
  border-radius: 999px; background: #e5493a; color: #fff;
  font-size: 11.5px; text-align: center; font-weight: 600;
  box-shadow: 0 0 0 2px #fff;
}

/* ---------- 今日简报 ---------- */
.fa-brief {
  background: linear-gradient(160deg, #f2fbf9, #eef6fb);
  border: 1px solid #d6ebe6; border-radius: 12px;
  padding: 10px 12px; margin-bottom: 12px;
}
.fa-brief-head { display: flex; align-items: center; gap: 8px; }
.fa-brief-title { font-size: 13.5px; font-weight: 600; color: #0a6157; }
.fa-brief-src {
  font-size: 10.5px; color: #4b7f78; background: #e2f2ee;
  padding: 1px 7px; border-radius: 999px;
}
.fa-brief-toggle { margin-left: auto; font-size: 11.5px; color: #2b7ea8; cursor: pointer; }
.fa-brief-summary { font-size: 12.5px; color: #12303a; line-height: 1.7; margin-top: 6px; }
.fa-brief-list { margin-top: 8px; border-top: 1px dashed #cfe6e1; padding-top: 8px; }
.fa-brief-item { padding: 6px 0; border-bottom: 1px dashed #e2f0ec; }
.fa-brief-item:last-child { border-bottom: none; }
.fa-brief-line { display: flex; align-items: center; gap: 6px; }
.fa-dot { width: 7px; height: 7px; border-radius: 50%; background: #159c8d; flex-shrink: 0; }
.fa-dot.warn { background: #dfa034; }
.fa-dot.danger { background: #d8452f; }
.fa-brief-t { font-size: 12.5px; font-weight: 600; color: #12303a; }
.fa-brief-metric { margin-left: auto; font-size: 11.5px; color: #0a6157; }
.fa-brief-detail { font-size: 11.5px; color: #5b747c; line-height: 1.65; margin-top: 3px; padding-left: 13px; }
.fa-brief-action { margin-top: 6px; padding-left: 13px; }

/* ---------- 思考过程 ---------- */
.fa-think {
  background: #0e2a30; border-radius: 10px; padding: 9px 11px; margin-bottom: 10px;
}
.fa-think-title {
  font-size: 11px; color: #7fd8c6; letter-spacing: .5px; margin-bottom: 5px;
}
.fa-think-step { display: flex; align-items: baseline; gap: 6px; padding: 2px 0; }
.fa-think-ok { color: #57c8a8; font-size: 11px; }
.fa-think-name { color: #e8f6f2; font-size: 11.5px; font-weight: 600; flex-shrink: 0; }
.fa-think-detail { color: #8fb3b1; font-size: 11px; }
.fa-caret { animation: fa-blink 1s steps(1) infinite; color: #0d7f74; }
@keyframes fa-blink { 50% { opacity: 0; } }
</style>