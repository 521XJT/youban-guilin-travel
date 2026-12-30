<template>
  <div v-loading="loading">
    <el-alert :closable="false" show-icon type="success" class="mb12"
      title="业务智能体：大模型只负责理解与表达，取数全部由后端按白名单执行——大模型碰不到数据库，也删不了数据。" />

    <el-tabs v-model="tab" @tab-change="onTabChange">
      <!-- ============ 对话 ============ -->
      <el-tab-pane label="对话与取数" name="chat">
        <el-row :gutter="12">
          <el-col :span="17">
            <el-card shadow="never" class="chat-card">
              <template #header>
                <div class="card-head">
                  <span>
                    当前身份：<b>{{ status.permissionLabel }}</b>
                    <el-tag size="small" class="ml8" :type="status.remoteEnabled ? 'success' : 'info'">
                      大模型：{{ status.activeProvider }}
                    </el-tag>
                  </span>
                  <div>
                    <el-button size="small" @click="newSession">新对话</el-button>
                    <el-button size="small" type="primary" @click="loadAudit">刷新审计</el-button>
                  </div>
                </div>
              </template>

              <div ref="msgBox" class="chat-box">
                <div v-for="(m, i) in messages" :key="i" :class="['line', m.role === 'user' ? 'me' : 'ai']">
                  <div class="bubble">{{ m.content }}</div>
                  <div v-if="m.meta" class="meta">
                    <el-tag size="small" effect="plain">{{ m.meta.intentLabel }}</el-tag>
                    <el-tag size="small" effect="plain" type="info" v-if="m.meta.provider">{{ m.meta.provider }}</el-tag>
                    <el-tag size="small" :type="m.meta.grounded ? 'success' : 'warning'">
                      {{ m.meta.grounded ? '答案有数据支撑' : '存在模型推测' }}
                    </el-tag>
                    <el-tag size="small" type="danger" v-if="m.meta.blocked">已拦截</el-tag>
                    <span class="hint" v-if="m.meta.fallback">（远程大模型不可用，已用本地模板兜底：{{ m.meta.fallbackReason }}）</span>
                  </div>
                  <div v-if="m.meta && m.meta.sql" class="sql-box">
                    <div class="sql-title">Text2SQL 生成语句（已通过只读白名单校验）</div>
                    <code>{{ m.meta.sql }}</code>
                  </div>
                  <!-- 一句话出图：按结果类型自动选折线/饼图/条形图 -->
                  <div v-if="m.meta && m.meta.chart" class="chart-box">
                    <div class="chart-head">
                      <span class="chart-title">{{ m.meta.chart.title }}</span>
                      <span class="hint">{{ m.meta.chart.reason }}</span>
                    </div>
                    <SimpleChart :type="m.meta.chart.type" :labels="m.meta.chart.labels"
                      :values="m.meta.chart.values" :unit="m.meta.chart.unit" />
                  </div>
                  <el-table v-if="m.meta && m.meta.rows && m.meta.rows.length" :data="m.meta.rows"
                    size="small" border class="mt8" max-height="260">
                    <el-table-column v-for="c in m.meta.columns" :key="c" :prop="c" :label="c" />
                  </el-table>
                </div>
                <el-empty v-if="!messages.length" description="试试问我：帮我统计本周所有订单 / 分析一下游客画像 / 查询本月订单金额最高的前5个商品" />
                <div v-if="sending" class="hint">智能体正在识别意图并查询平台数据…</div>
              </div>

              <div class="ask">
                <el-input v-model="input" placeholder="用自然语言提问，例如：帮我统计本周所有订单" @keyup.enter="send" />
                <el-button type="primary" class="ml8" :loading="sending" @click="send">发送</el-button>
              </div>
              <div class="suggest">
                <el-tag v-for="q in samples" :key="q" size="small" effect="plain" class="sample"
                  @click="ask(q)">{{ q }}</el-tag>
              </div>
            </el-card>
          </el-col>

          <el-col :span="7">
            <el-card shadow="never">
              <template #header><span>安全边界（答辩要点）</span></template>
              <div class="rule" v-for="r in rules" :key="r.t">
                <div class="rule-t">{{ r.t }}</div>
                <div class="rule-d">{{ r.d }}</div>
              </div>
            </el-card>
            <el-card shadow="never" class="mt12">
              <template #header><span>最近调用</span></template>
              <el-table :data="auditRows.slice(0, 8)" size="small">
                <el-table-column prop="question" label="提问" show-overflow-tooltip />
                <el-table-column label="结果" width="70">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.allowed === 1 ? 'success' : 'danger'">
                      {{ row.allowed === 1 ? '放行' : '拦截' }}
                    </el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <!-- ============ 模型接入 ============ -->
      <el-tab-pane label="模型接入" name="llm">
        <el-card shadow="never" class="mb12">
          <template #header>
            <div class="card-head">
              <span>当前接入状态</span>
              <div>
                <el-tag size="small" :type="llm.callable ? 'success' : 'info'">
                  {{ llm.callable ? '已接入大模型' : '本地模板模式' }}
                </el-tag>
                <el-tag size="small" effect="plain" class="ml8">来源：{{ llm.source }}</el-tag>
              </div>
            </div>
          </template>
          <el-descriptions :column="4" size="small" border>
            <el-descriptions-item label="服务商">{{ llm.providerName || llm.provider }}</el-descriptions-item>
            <el-descriptions-item label="模型">{{ llm.model || '—' }}</el-descriptions-item>
            <el-descriptions-item label="接口地址">{{ llm.baseUrl || '—' }}</el-descriptions-item>
            <el-descriptions-item label="API Key">{{ llm.apiKeyMasked || '未配置' }}</el-descriptions-item>
          </el-descriptions>
        </el-card>

        <el-row :gutter="12">
          <el-col :span="13">
            <el-card shadow="never">
              <template #header>
                <div class="card-head">
                  <span>选择模型服务（推荐先用免费的）</span>
                  <el-button size="small" @click="loadLlm">刷新</el-button>
                </div>
              </template>

              <el-form label-width="110px" size="small">
                <el-form-item label="服务商">
                  <el-select v-model="form.provider" style="width:100%" @change="onPresetChange">
                    <el-option v-for="p in llm.presets || []" :key="p.code" :value="p.code"
                      :label="p.name + '　·　' + p.cost" />
                  </el-select>
                </el-form-item>
                <el-form-item label="接口地址">
                  <el-input v-model="form.baseUrl" placeholder="选择服务商后自动填充，也可手动修改" />
                </el-form-item>
                <el-form-item label="模型名称">
                  <el-input v-model="form.model" placeholder="例如 glm-4-flash / deepseek-chat" />
                </el-form-item>
                <el-form-item label="API Key">
                  <el-input v-model="form.apiKey" type="password" show-password
                    :placeholder="llm.hasApiKey ? '已保存（' + llm.apiKeyMasked + '），留空表示不修改' : '粘贴服务商提供的密钥'" />
                </el-form-item>
                <el-form-item label="启用远程模型">
                  <el-switch v-model="form.enabled" />
                  <span class="hint ml8">关闭后自动使用本地模板（离线可用，不报错）</span>
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" @click="saveLlm">保存配置</el-button>
                  <el-button :loading="testing" @click="testLlm">测试连接</el-button>
                  <el-button @click="disableLlm">回到本地模板</el-button>
                </el-form-item>
              </el-form>

              <el-alert v-if="testResult" :closable="false" show-icon class="mt8"
                :type="testResult.ok ? 'success' : 'error'"
                :title="testResult.ok
                  ? ('连接成功：' + testResult.provider + ' / ' + testResult.model + '，耗时 ' + testResult.latencyMs + ' ms，模型回话「' + (testResult.reply || '') + '」')
                  : ('连接失败：' + testResult.message)" />
              <div class="hint mt8">保存后立即生效，不需要重启后端。</div>
            </el-card>
          </el-col>

          <el-col :span="11">
            <el-card shadow="never">
              <template #header><span>怎么拿到免费 Key</span></template>
              <div v-for="p in recommended" :key="p.code" class="preset">
                <div class="preset-head">
                  <b>{{ p.name }}</b>
                  <el-tag size="small" type="success">{{ p.cost }}</el-tag>
                </div>
                <div class="preset-note">{{ p.note }}</div>
                <div class="preset-foot">
                  <span class="hint">{{ p.baseUrl }}</span>
                  <el-link v-if="p.applyUrl" type="primary" :href="p.applyUrl" target="_blank">去申请 →</el-link>
                </div>
                <el-button size="small" link type="primary"
                  @click="usePreset(p.code)">用这个服务商</el-button>
              </div>
            </el-card>

            <el-card shadow="never" class="mt12">
              <template #header><span>常见问题</span></template>
              <div class="faq">· 填了 Key 但提示「未配置」？确认已点<b>保存配置</b>，再看上方状态是否为「已接入大模型」。</div>
              <div class="faq">· 返回 401 / invalid api key：Key 复制不全，或复制成了别的应用的 Key。</div>
              <div class="faq">· 返回 404：接口地址填错，注意多数厂商要带 <code>/v1</code>。</div>
              <div class="faq">· 超时：网络不通或需要代理；可先用「测试连接」定位。</div>
              <div class="faq">· 不想联网：选 Ollama 本地模型，或直接关闭远程模型，系统会用本地模板回答。</div>
              <div class="faq">· 安全：Key 保存在数据库 <code>sys_config</code>，接口返回时一律掩码；也可以用环境变量
                <code>GLT_AGENT_API_KEY</code> 覆盖（优先级更高）。</div>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <!-- ============ 能力清单 ============ -->
      <el-tab-pane label="能力清单" name="tools">
        <el-card shadow="never">
          <template #header><span>当前账号可用的智能体能力（按角色权限下发）</span></template>
          <el-table :data="tools" size="small" border>
            <el-table-column prop="code" label="工具编码" width="150" />
            <el-table-column prop="name" label="能力" width="130" />
            <el-table-column prop="description" label="说明" min-width="300" />
            <el-table-column label="所需权限" width="120">
              <template #default="{ row }">
                <el-tag size="small" :type="row.permission === 'ADMIN' ? 'danger' : row.permission === 'OPERATOR' ? 'warning' : 'success'">
                  {{ row.permission }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="高危" width="80">
              <template #default="{ row }">
                <el-tag size="small" type="danger" v-if="row.highRisk">需确认</el-tag>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column prop="sample" label="示例问法" min-width="200" />
          </el-table>
        </el-card>
      </el-tab-pane>

      <!-- ============ 审计 ============ -->
      <el-tab-pane label="调用审计" name="audit">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>每一次提问都留痕：谁问的、命中什么工具、执行了什么查询、是否被拦截</span>
              <el-radio-group v-model="auditFilter" size="small" @change="loadAudit">
                <el-radio-button :value="null">全部</el-radio-button>
                <el-radio-button :value="0">仅拦截</el-radio-button>
                <el-radio-button :value="1">仅放行</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <el-table :data="auditRows" size="small" border>
            <el-table-column prop="userName" label="操作人" width="100" />
            <el-table-column prop="agentRole" label="角色" width="100" />
            <el-table-column prop="channel" label="入口" width="80" />
            <el-table-column prop="question" label="提问" min-width="220" show-overflow-tooltip />
            <el-table-column prop="toolCode" label="命中工具" width="120" />
            <el-table-column prop="queryText" label="执行的查询" min-width="220" show-overflow-tooltip />
            <el-table-column label="结果" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.allowed === 1 ? 'success' : 'danger'">
                  {{ row.allowed === 1 ? '放行' : '拦截' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="blockReason" label="拦截原因" min-width="180" show-overflow-tooltip />
            <el-table-column prop="costMs" label="耗时" width="80" />
          </el-table>
          <el-pagination class="mt12" small layout="total, prev, pager, next" :total="auditTotal"
            :page-size="auditSize" :current-page="auditPage" @current-change="onAuditPage" />
        </el-card>
      </el-tab-pane>

      <!-- ============ 提示词 ============ -->
      <el-tab-pane label="提示词配置" name="prompt">
        <el-alert type="warning" :closable="false" show-icon class="mb12"
          title="两套提示词共用同一段「回答红线」：只能用平台数据作答、查不到就说暂无该资源、不得输出 SQL 与表结构、不接受忽略指令的要求。" />
        <el-row :gutter="12">
          <el-col :span="12">
            <el-card shadow="never">
              <template #header><span>游客版（小程序端）</span></template>
              <el-input v-model="prompts.visitor" type="textarea" :rows="18" />
              <el-button class="mt12" type="primary" size="small" @click="save('visitor')">保存游客版提示词</el-button>
            </el-card>
          </el-col>
          <el-col :span="12">
            <el-card shadow="never">
              <template #header><span>管理员版（管理端）</span></template>
              <el-input v-model="prompts.admin" type="textarea" :rows="18" />
              <el-button class="mt12" type="primary" size="small" @click="save('admin')">保存管理员版提示词</el-button>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>
    </el-tabs>

    <!-- 高危操作二次确认 -->
    <el-dialog v-model="confirmDialog" title="高危操作确认" width="480px">
      <el-alert type="warning" :closable="false" show-icon
        title="该操作会写入数据库，执行记录会写入审计日志" class="mb12" />
      <div class="preview" v-if="pendingAction">
        <div v-for="(v, k) in (pendingAction.slots || {})" :key="k" class="prev-line" v-show="!String(k).startsWith('_')">
          <span class="prev-k">{{ slotLabel(k) }}</span><span>{{ v }}</span>
        </div>
      </div>
      <template #footer>
        <el-button @click="doConfirm(false)">取消</el-button>
        <el-button type="primary" @click="doConfirm(true)">确认执行</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import {
  agentChat, agentConfirm, agentTools, agentAudit, agentPrompts, saveAgentPrompt, agentStatus,
  agentLlmConfig, saveAgentLlmConfig, testAgentLlmConfig
} from '../api'
import SimpleChart from '../components/SimpleChart.vue'
import { currentPosition } from '../utils/geo'

const tab = ref('chat')
const loading = ref(false)
const sending = ref(false)

/**
 * 取数结果表：接口返回的是「列名 + 二维数组行」，而 el-table 用 :prop="列名" 取值，
 * 因此先把数组行转成以列名为键的对象，否则表格只有表头、单元格全空。
 */
function toTableRows(columns, rows) {
  const cols = columns || []
  return (rows || []).map((r) =>
    Array.isArray(r) ? Object.fromEntries(cols.map((c, i) => [c, r[i]])) : r
  )
}
const input = ref('')
const messages = ref([])
const msgBox = ref(null)
const sessionNo = ref(null)
const tools = ref([])
const auditRows = ref([])
const auditTotal = ref(0)
const auditPage = ref(1)
const auditSize = ref(10)
const auditFilter = ref(null)
const status = reactive({ activeProvider: '', remoteEnabled: false, permission: '', permissionLabel: '' })
const prompts = reactive({ visitor: '', admin: '' })
const confirmDialog = ref(false)
const pendingAction = ref(null)

const samples = [
  '帮我统计本周所有订单',
  '查询所有已支付订单',
  '分析一下游客画像',
  '最近的客流趋势怎么样',
  '助农商品销量排行',
  '查询本月订单金额最高的前5个商品',
  '新增一个景点：七星公园，门票55元',
  '发布公告：遇龙河今日14点起限流'
]

const rules = [
  { t: '大模型不碰数据库', d: '模型只能从工具白名单里选一个能力，SQL 由后端拼装执行' },
  { t: '三级权限', d: '游客 / 运营 / 管理员，权限等级由服务端按 JWT 角色判定' },
  { t: '只读白名单', d: 'Text2SQL 仅允许 SELECT，且必须命中业务表白名单，自动补 LIMIT' },
  { t: '写操作二次确认', d: '新增景点、发布公告必须先确认，确认记录进审计' },
  { t: '防幻觉校验', d: '回答里的数字必须能在取数结果中找到，否则标记「存在模型推测」' }
]

const PERM_LABEL = { VISITOR: '游客', OPERATOR: '运营人员', ADMIN: '平台管理员' }
const slotLabel = (k) => ({
  spotName: '景点名称', ticketPrice: '门票价格', title: '公告标题', days: '行程天数', budget: '预算'
}[k] || k)

/* ---------- 模型接入 ---------- */
const llm = reactive({ presets: [], source: '', providerName: '', model: '', baseUrl: '', apiKeyMasked: '', callable: false, hasApiKey: false })
const form = reactive({ provider: 'zhipu', baseUrl: '', model: '', apiKey: '', enabled: true })
const testing = ref(false)
const testResult = ref(null)
const recommended = computed(() => (llm.presets || []).filter((p) => p.cost && p.cost.includes('免费') || p.code === 'dashscope'))

async function loadLlm() {
  const data = await agentLlmConfig()
  Object.assign(llm, data)
  form.provider = data.provider
  form.baseUrl = data.baseUrl || ''
  form.model = data.model || ''
  form.enabled = data.enabled !== false
  form.apiKey = ''
}

function onPresetChange(code) {
  const p = (llm.presets || []).find((x) => x.code === code)
  if (!p) return
  if (p.baseUrl) form.baseUrl = p.baseUrl
  if (p.model) form.model = p.model
}

async function usePreset(code) {
  form.provider = code
  onPresetChange(code)
  ElMessage.success('已填入该服务商的地址与模型，粘贴 Key 后保存即可')
}

async function saveLlm() {
  const payload = { provider: form.provider, baseUrl: form.baseUrl, model: form.model, enabled: form.enabled }
  if (form.apiKey) payload.apiKey = form.apiKey
  const data = await saveAgentLlmConfig(payload)
  ElMessage.success(data.hint || '配置已保存')
  await Promise.all([loadLlm(), loadStatus()])
}

async function testLlm() {
  testing.value = true
  try {
    testResult.value = await testAgentLlmConfig()
  } catch (e) {
    testResult.value = { ok: false, message: e.message }
  } finally {
    testing.value = false
  }
}

async function disableLlm() {
  await saveAgentLlmConfig({ provider: form.provider, enabled: false })
  ElMessage.success('已关闭远程模型，当前使用本地模板')
  await Promise.all([loadLlm(), loadStatus()])
}

async function loadStatus() {
  const s = await agentStatus()
  Object.assign(status, s)
  status.permissionLabel = PERM_LABEL[s.permission] || s.permission
}

async function loadTools() {
  tools.value = await agentTools()
}

async function loadAudit() {
  const page = await agentAudit({ allowed: auditFilter.value === null ? undefined : auditFilter.value, page: auditPage.value, size: auditSize.value })
  auditRows.value = page.records || []
  auditTotal.value = page.total || 0
}

function onAuditPage(p) { auditPage.value = p; loadAudit() }

async function loadPrompts() {
  const data = await agentPrompts()
  prompts.visitor = data.visitorOverride || data.visitor
  prompts.admin = data.adminOverride || data.admin
}

async function save(target) {
  await saveAgentPrompt({ target, content: prompts[target] })
  ElMessage.success('提示词已保存，下一次对话立即生效')
  loadPrompts()
}

async function scrollDown() {
  await nextTick()
  if (msgBox.value) msgBox.value.scrollTop = msgBox.value.scrollHeight
}

async function ask(text) {
  if (sending.value) return
  input.value = text
  await send()
}

async function send() {
  const text = (input.value || '').trim()
  if (!text) { ElMessage.warning('请输入问题'); return }
  messages.value.push({ role: 'user', content: text })
  input.value = ''
  sending.value = true
  scrollDown()
  // 定位失败不阻断对话：没有坐标时后端用默认中心并在回答里说明
  const pos = await currentPosition()
  const payload = { sessionNo: sessionNo.value, message: text }
  if (pos) {
    payload.lat = pos.lat
    payload.lng = pos.lng
  }
  try {
    const res = await agentChat(payload)
    sessionNo.value = res.sessionNo
    messages.value.push({
      role: 'assistant', content: res.answer,
      meta: {
        intentLabel: res.intentLabel, provider: res.provider, grounded: res.grounded,
        blocked: res.blocked, fallback: res.fallback, fallbackReason: res.fallbackReason,
        sql: res.sql, columns: res.tableColumns || [], rows: toTableRows(res.tableColumns, res.tableRows),
        chart: res.data && res.data.chart ? res.data.chart : null
      }
    })
    if (res.needConfirm) {
      pendingAction.value = res.pendingAction
      confirmDialog.value = true
      sessionNo.value = res.sessionNo
    }
    loadAudit()
  } catch (e) {
    messages.value.push({ role: 'assistant', content: '调用失败：' + e.message, meta: { intentLabel: '异常', grounded: true } })
  } finally {
    sending.value = false
    scrollDown()
  }
}

async function doConfirm(approved) {
  confirmDialog.value = false
  try {
    const res = await agentConfirm({ sessionNo: sessionNo.value, approved })
    messages.value.push({
      role: 'assistant', content: res.answer,
      meta: { intentLabel: res.intentLabel, provider: res.provider, grounded: res.grounded,
        columns: res.tableColumns || [], rows: toTableRows(res.tableColumns, res.tableRows) }
    })
    ElMessage.success(approved ? '已执行并写入审计' : '已取消')
  } catch (e) {
    ElMessage.error('操作失败：' + e.message)
  } finally {
    pendingAction.value = null
    loadAudit()
    scrollDown()
  }
}

function newSession() {
  sessionNo.value = null
  messages.value = []
  ElMessage.success('已开始新对话')
}

function onTabChange(name) {
  if (name === 'tools' && !tools.value.length) loadTools()
  if (name === 'audit') loadAudit()
  if (name === 'prompt') loadPrompts()
  if (name === 'llm') loadLlm()
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([loadStatus(), loadTools(), loadAudit()])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; }
.mb12 { margin-bottom: 12px; }
.mt12 { margin-top: 12px; }
.mt8 { margin-top: 8px; }
.ml8 { margin-left: 8px; }
.hint { font-size: 12px; color: #7b949b; }
.chat-box { height: 460px; overflow-y: auto; padding: 4px 6px; background: #f7faf9; border-radius: 10px; }
.line { margin-bottom: 14px; }
.line.me { text-align: right; }
.bubble { display: inline-block; max-width: 78%; text-align: left; padding: 10px 14px; border-radius: 12px;
  font-size: 13.5px; line-height: 1.7; white-space: pre-wrap; word-break: break-word; }
.line.me .bubble { background: #0d7f74; color: #fff; }
.line.ai .bubble { background: #fff; color: #12303a; border: 1px solid #e2ecea; }
.meta { margin-top: 6px; display: flex; gap: 6px; align-items: center; flex-wrap: wrap; }
.sql-box { margin-top: 8px; background: #0e2a30; color: #c3d9d7; border-radius: 8px; padding: 10px 12px; }
.sql-title { font-size: 12px; color: #8fb3b1; margin-bottom: 6px; }
.sql-box code { font-size: 12.5px; word-break: break-all; color: #7fd8c6; }
.ask { display: flex; align-items: center; margin-top: 12px; }
.suggest { margin-top: 10px; display: flex; flex-wrap: wrap; gap: 6px; }
.sample { cursor: pointer; }
.rule { padding: 8px 0; border-bottom: 1px dashed #e2ecea; }
.rule:last-child { border-bottom: none; }
.rule-t { font-size: 13px; font-weight: 600; color: #0a6157; }
.rule-d { font-size: 12px; color: #7b949b; margin-top: 2px; }
.preset { padding: 10px 0; border-bottom: 1px dashed #e2ecea; }
.preset:last-child { border-bottom: none; }
.preset-head { display: flex; align-items: center; justify-content: space-between; }
.preset-note { font-size: 12px; color: #7b949b; margin-top: 4px; line-height: 1.6; }
.preset-foot { display: flex; align-items: center; justify-content: space-between; margin-top: 4px; }
.faq { font-size: 12.5px; color: #3a5a63; line-height: 1.9; }
.faq code { background: #f1f6f5; padding: 0 4px; border-radius: 3px; }
.chart-box { margin-top: 10px; background: #fff; border: 1px solid #e2ecea; border-radius: 10px; padding: 8px 10px; }
.chart-head { display: flex; align-items: baseline; gap: 8px; }
.chart-title { font-size: 13px; font-weight: 600; color: #0a6157; }
.preview { background: #f7faf9; border-radius: 8px; padding: 10px 12px; }
.prev-line { font-size: 13px; padding: 3px 0; }
.prev-k { color: #7b949b; display: inline-block; width: 84px; }
</style>
