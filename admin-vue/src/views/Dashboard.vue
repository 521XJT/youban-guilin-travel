<template>
  <div v-loading="loading">
    <!-- 主动洞察：系统找人，而不是等人查 -->
    <el-card v-if="briefing" class="brief-card" shadow="never">
      <div class="brief-head">
        <div class="brief-title">
          <span class="brief-badge">今日简报</span>
          <span class="brief-date">{{ briefing.statDate }}</span>
          <el-tag size="small" effect="plain" round class="brief-src">
            {{ briefing.provider === 'rule-engine' ? '规则引擎生成' : ('由 ' + briefing.provider + ' 润色') }}
          </el-tag>
        </div>
        <div class="brief-meta">
          <span class="brief-chip danger" v-if="briefing.dangerCount">立即处理 {{ briefing.dangerCount }} 项</span>
          <span class="brief-chip warn" v-if="briefing.warnCount">建议关注 {{ briefing.warnCount }} 项</span>
          <span class="brief-chip ok" v-if="!briefing.dangerCount && !briefing.warnCount">暂无需要干预的指标</span>
          <el-button link type="primary" size="small" @click="loadBriefing">刷新</el-button>
        </div>
      </div>

      <div class="brief-summary">
        <span class="brief-summary-bar"></span>
        <span>{{ briefing.summary }}</span>
      </div>

      <div class="brief-grid">
        <div v-for="it in briefing.items" :key="it.code" class="brief-item" :class="'lv-' + (it.level || 'info')">
          <div class="brief-item-head">
            <span class="brief-dot" :class="it.level"></span>
            <span class="brief-cat">{{ it.category }}</span>
            <span class="brief-item-title">{{ it.title }}</span>
            <span class="brief-item-metric" v-if="it.metric">{{ it.metric }}</span>
          </div>
          <div class="brief-item-detail">{{ it.detail }}</div>
          <div class="brief-item-action" v-if="it.action">
            <span class="brief-item-hint">建议动作</span>
            <el-button size="small" type="primary" plain @click="runAction(it)">{{ it.action.label }}</el-button>
          </div>
        </div>
      </div>
      <el-empty v-if="!(briefing.items || []).length" description="今日没有需要关注的指标" :image-size="60" />
    </el-card>

    <!-- 核心统计 -->
    <div class="kpi-row kpi-7">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">总注册游客数</div>
        <div class="kpi-value">{{ d.visitorCount || 0 }}</div>
        <div class="kpi-desc">小程序注册账号</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">今日入园人次</div>
        <div class="kpi-value">{{ (d.todayVisits || 0).toLocaleString() }}</div>
        <div class="kpi-desc">{{ d.statDate }} · 硬件采集汇总</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">在线小程序用户</div>
        <div class="kpi-value">{{ d.onlineUsers || 0 }}</div>
        <div class="kpi-desc">今日有活跃记录的游客</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">入驻商户 / 农户</div>
        <div class="kpi-value">{{ d.merchantCount || 0 }} <small style="font-size:15px">/</small> {{ d.farmerCount || 0 }}</div>
        <div class="kpi-desc">商户家数 / 农户户数</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">今日订单总额</div>
        <div class="kpi-value">¥{{ d.todayAmount || 0 }}</div>
        <div class="kpi-desc">{{ d.todayOrders || 0 }} 笔 · 佣金 ¥{{ d.todayCommission || 0 }}</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">助农产品销售额</div>
        <div class="kpi-value">¥{{ d.farmerAmount || 0 }}</div>
        <div class="kpi-desc">助农订单 {{ d.farmerOrders || 0 }} 笔，全额结算农户</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">硬件设备在线率</div>
        <div class="kpi-value">{{ d.deviceOnlineRate || 0 }}%</div>
        <div class="kpi-desc">{{ d.deviceOnline }}/{{ d.deviceTotal }} 台 · 存证 {{ d.chainRecords }} 条</div>
      </el-card>
    </div>

    <!-- 客流实时看板 -->
    <el-card shadow="never" style="margin-bottom: 16px">
      <template #header>
        <div class="row-between">
          <b>客流实时看板</b>
          <span class="muted small">数据来源：摄像头 + 定位基站，超过最大承载量自动预警</span>
        </div>
      </template>
      <div class="spots">
        <div v-for="s in d.spotTraffic || []" :key="s.spotName" class="spot-item">
          <div class="spot-name">{{ s.spotName }}</div>
          <div class="spot-value">{{ s.peakCount.toLocaleString() }} <span>人</span></div>
          <el-progress :percentage="Math.min(100, Math.round(s.peakCount / 12000 * 100))"
                       :status="s.peakCount / 12000 >= 0.85 ? 'exception' : 'success'" :show-text="false" />
        </div>
        <el-empty v-if="!(d.spotTraffic || []).length" description="暂无客流数据" :image-size="60" />
      </div>
    </el-card>

    <div class="grid-2" style="margin-bottom: 16px">
      <el-card shadow="never">
        <template #header><b>近 7 天客流趋势</b>（峰值在园人数）</template>
        <SimpleChart v-if="trend.labels.length" type="line" :labels="trend.labels" :values="trend.values" color="#0d7f74" />
        <el-empty v-else description="暂无客流数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>热门景区排行</b>（按订单数）</template>
        <SimpleChart v-if="spots.labels.length" type="bar" :labels="spots.labels" :values="spots.values" color="#2b7ea8" />
        <el-empty v-else description="暂无订单数据" :image-size="60" />
      </el-card>
    </div>

    <div class="grid-2" style="margin-bottom: 16px">
      <el-card shadow="never">
        <template #header><b>订单商品排行</b>（销售额）</template>
        <SimpleChart v-if="products.labels.length" type="bar" :labels="products.labels" :values="products.values" color="#3f9e6b" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>热门路线排行</b>（生成 / 收藏次数）</template>
        <SimpleChart v-if="routes.labels.length" type="bar" :labels="routes.labels" :values="routes.values" color="#c98b28" />
        <el-empty v-else description="暂无路线数据" :image-size="60" />
      </el-card>
    </div>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header>
          <div class="row-between"><b>待办提醒</b>
            <el-tag type="warning" size="small">{{ todoTotal }} 项待处理</el-tag></div>
        </template>
        <div class="todo" v-for="t in todos" :key="t.label" :class="{ zero: t.count === 0 }">
          <span class="todo-icon" :class="t.cls"></span>
          <div class="grow">
            <div class="todo-title">{{ t.label }}</div>
            <div class="todo-desc">{{ t.desc }}</div>
          </div>
          <b class="todo-count">{{ t.count }}</b>
          <el-button v-if="t.count > 0" size="small" @click="t.go">去处理</el-button>
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="row-between"><b>客流预警</b><span class="muted small">超过承载率阈值自动生成</span></div>
        </template>
        <el-table :data="d.alerts || []" size="small">
          <el-table-column prop="alertTitle" label="预警" show-overflow-tooltip />
          <el-table-column label="等级" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.alertLevel >= 3 ? 'danger' : 'warning'">
                {{ ['', '蓝色', '黄色', '橙色', '红色'][row.alertLevel] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.handleStatus === 0 ? 'warning' : 'success'">
                {{ row.handleStatus === 0 ? '待处理' : '已处理' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!(d.alerts || []).length" description="暂无预警" :image-size="60" />
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { dashboardOverview, dashboardInsights, agentQuickAction } from '../api'
import { ElMessage, ElMessageBox } from 'element-plus'
import SimpleChart from '../components/SimpleChart.vue'

const router = useRouter()
const d = ref({})
const loading = ref(false)
const briefing = ref(null)

/** 主动洞察简报：进页面就由系统给出结论，而不是等人去看图表 */
async function loadBriefing() {
  try {
    briefing.value = await dashboardInsights()
  } catch (e) {
    // 无权限或接口异常时静默降级，不影响原有看板
  }
}

/** 简报里的一键执行：二次确认后走后端白名单动作 */
async function runAction(item) {
  const action = item.action
  if (!action) return
  try {
    await ElMessageBox.confirm('即将执行：' + action.label + '\n\n' + item.title + '\n' + item.detail,
      '确认执行建议动作', { type: 'warning', confirmButtonText: '确认执行', cancelButtonText: '取消' })
  } catch (e) { return }
  try {
    await agentQuickAction({ code: action.code, params: action.params, message: '一键操作' })
    ElMessage.success('已执行并记入审计')
    loadBriefing()
  } catch (e) {
    ElMessage.error('执行失败：' + e.message)
  }
}

const trend = computed(() => ({
  labels: (d.value.trafficTrend || []).map((t) => String(t.statDate).slice(5)),
  values: (d.value.trafficTrend || []).map((t) => t.peakCount)
}))
/** 轴标签过长会把刻度挤掉，统一截断 */
const cut = (s, n = 9) => {
  const t = String(s || '')
  return t.length > n ? t.slice(0, n) + '…' : t
}
const spots = computed(() => ({
  labels: (d.value.topSpots || []).map((i) => cut(i.label, 7)),
  values: (d.value.topSpots || []).map((i) => i.value || 0)
}))
const products = computed(() => ({
  labels: (d.value.topProducts || []).map((i) => cut(i.label, 9)),
  values: (d.value.topProducts || []).map((i) => Math.round(i.value || 0))
}))
const routes = computed(() => ({
  labels: (d.value.topRoutes || []).map((i) => cut(i.label, 9)),
  values: (d.value.topRoutes || []).map((i) => i.value || 0)
}))

const todos = computed(() => [
  { label: '待审核商户', desc: '民宿、餐饮等商家入驻申请', count: d.value.pendingMerchants || 0, cls: 'ic-blue', go: () => router.push('/merchant') },
  { label: '待审核农户', desc: '乡村农户资质与产地信息审核', count: d.value.pendingFarmers || 0, cls: 'ic-green', go: () => router.push('/merchant') },
  { label: '待审核商品', desc: '助农产品上架前审核', count: d.value.pendingProducts || 0, cls: 'ic-gold', go: () => router.push('/product') },
  { label: '退款申请', desc: '游客提交的退款待处理', count: d.value.refundingOrders || 0, cls: 'ic-red', go: () => router.push('/order') },
  { label: '客流预警', desc: '承载率超阈值或设备离线', count: d.value.pendingAlerts || 0, cls: 'ic-red', go: () => router.push('/flow') }
])
const todoTotal = computed(() => todos.value.reduce((a, t) => a + t.count, 0))

onMounted(async () => {
  loadBriefing()
  loading.value = true
  try {
    d.value = await dashboardOverview()
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.brief-card { margin-bottom: 16px; border: 1px solid #d9ece7; border-radius: 14px;
  background: linear-gradient(165deg, #f6fcfa 0%, #eef7fb 100%); }
.brief-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.brief-title { display: flex; align-items: center; gap: 10px; }
.brief-badge { font-size: 15px; font-weight: 700; color: #0a6157; letter-spacing: 0.5px; }
.brief-badge::before { content: ''; display: inline-block; width: 4px; height: 16px; border-radius: 2px;
  background: linear-gradient(180deg, #16a394, #2b7ea8); margin-right: 8px; vertical-align: -3px; }
.brief-date { font-size: 12.5px; color: #7b949b; font-variant-numeric: tabular-nums; }
.brief-src { color: #4d7d76; background: #eefaf6; border-color: #cbe8df; }
.brief-meta { display: flex; align-items: center; gap: 10px; font-size: 12.5px; color: #7b949b; }
.brief-chip { padding: 2px 10px; border-radius: 999px; font-size: 12px; line-height: 20px; border: 1px solid transparent; }
.brief-chip.danger { color: #b3321f; background: #fdeeeb; border-color: #f6d3cc; }
.brief-chip.warn { color: #96631a; background: #fdf5e6; border-color: #f3e2bf; }
.brief-chip.ok { color: #1f7a5e; background: #eaf8f1; border-color: #cdeade; }
.brief-summary { display: flex; gap: 10px; align-items: flex-start; font-size: 13.5px; color: #12303a;
  line-height: 1.8; background: #ffffffcc; border: 1px solid #e2f0ec; border-radius: 10px;
  padding: 10px 14px; margin: 12px 0 14px; }
.brief-summary-bar { flex: none; width: 3px; align-self: stretch; border-radius: 2px;
  background: linear-gradient(180deg, #16a394, #9fd7cb); }
.brief-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(460px, 1fr)); gap: 12px; align-items: stretch; }
.brief-item { display: flex; flex-direction: column; background: #fff; border: 1px solid #e4efec;
  border-left: 3px solid #cfe3de; border-radius: 10px; padding: 12px 14px; transition: box-shadow .2s; }
.brief-item:hover { box-shadow: 0 4px 14px rgba(10, 97, 87, .08); }
.brief-item.lv-warn { border-left-color: #e2ab4a; }
.brief-item.lv-danger { border-left-color: #d8452f; }
.brief-item.lv-info { border-left-color: #9fd0c7; }
.brief-item-head { display: flex; align-items: baseline; gap: 8px; }
.brief-cat { flex: none; font-size: 11.5px; color: #0a6157; background: #eef8f5;
  border-radius: 4px; padding: 1px 6px; }
.brief-item-title { flex: 1; min-width: 0; font-size: 13px; font-weight: 600; color: #12303a;
  line-height: 1.5; }
.brief-item-metric { flex: none; font-size: 12.5px; font-weight: 600; color: #0a6157;
  font-variant-numeric: tabular-nums; background: #f2faf8; border-radius: 999px; padding: 1px 9px; }
.brief-item-detail { flex: 1; font-size: 12px; color: #5b747c; line-height: 1.72; margin-top: 7px;
  white-space: pre-wrap; }
.brief-item-action { display: flex; align-items: center; justify-content: space-between;
  gap: 8px; margin-top: 10px; padding-top: 9px; border-top: 1px dashed #edf3f1; }
.brief-item-hint { font-size: 11.5px; color: #9aadb2; }
.brief-dot { flex: none; width: 7px; height: 7px; border-radius: 50%; background: #159c8d; display: inline-block; }
.brief-dot.warn { background: #dfa034; }
.brief-dot.danger { background: #d8452f; }
.kpi-7 { grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); }
.row-between { display: flex; align-items: center; justify-content: space-between; }
.muted { color: #7b949b; }
.small { font-size: 12.5px; }
.spots { display: grid; gap: 14px; grid-template-columns: repeat(auto-fill, minmax(330px, 1fr)); }
.spot-item { padding: 10px 12px; background: #f7faf9; border-radius: 10px; }
.spot-name { font-size: 13px; color: #3a5a63; }
.spot-value { font-size: 20px; font-weight: 600; margin: 4px 0 6px; font-variant-numeric: tabular-nums; }
.spot-value span { font-size: 12px; color: #7b949b; font-weight: 400; }
.todo { display: flex; align-items: center; gap: 12px; padding: 12px 0; border-bottom: 1px dashed #e2ecea; }
.todo:last-child { border-bottom: none; }
.todo.zero { opacity: 0.5; }
.todo-icon { width: 10px; height: 10px; border-radius: 3px; background: #7b949b; flex: none; }
.ic-blue { background: #2b7ea8; } .ic-green { background: #3f9e6b; }
.ic-gold { background: #c98b28; } .ic-red { background: #cf4b3c; }
.todo-title { font-size: 13.5px; font-weight: 600; }
.todo-desc { font-size: 12px; color: #7b949b; }
.todo-count { font-size: 18px; font-variant-numeric: tabular-nums; }
</style>