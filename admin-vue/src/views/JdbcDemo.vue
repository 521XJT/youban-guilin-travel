<template>
  <div v-loading="loading">
    <!-- 第一屏：原生 JDBC 聚合出来的核心指标 -->
    <el-row :gutter="14" class="stat-row">
      <el-col :span="6" v-for="s in stats" :key="s.label">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">{{ s.label }}</div>
          <div class="stat-value">{{ s.value }}</div>
          <div class="stat-foot">{{ s.foot }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="14">
      <el-col :span="13">
        <el-card shadow="never" class="block">
          <template #header>
            <div class="card-head">
              <span>景区成交 TOP5 · 关联 + 分组 + 排序</span>
              <el-tag size="small" effect="plain" type="success">JOIN + GROUP BY + LIMIT 5</el-tag>
            </div>
          </template>
          <el-table :data="spotRank" size="small" border>
            <el-table-column type="index" label="#" width="52" />
            <el-table-column prop="spotName" label="景区" min-width="150" />
            <el-table-column prop="orderCount" label="订单数" width="90" align="right" />
            <el-table-column label="成交额" width="130" align="right">
              <template #default="{ row }">¥{{ money(row.amount) }}</template>
            </el-table-column>
            <el-table-column label="占比" min-width="150">
              <template #default="{ row }">
                <el-progress :percentage="percent(row.amount)" :stroke-width="9" color="#0d7f74" />
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
      <el-col :span="11">
        <el-card shadow="never" class="block">
          <template #header>
            <div class="card-head">
              <span>近 7 天订单趋势 · PreparedStatement 复用</span>
              <el-tag size="small" effect="plain" type="warning">{{ trendMillis }} ms / 7 次查询</el-tag>
            </div>
          </template>
          <SimpleChart type="line" :labels="trendLabels" :values="trendValues" title="近 7 天订单量" />
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="14">
      <el-col :span="12">
        <el-card shadow="never" class="block">
          <template #header>
            <div class="card-head">
              <span>连接信息 · DatabaseMetaData</span>
              <el-button size="small" text type="primary" @click="loadInfo">重新建连</el-button>
            </div>
          </template>
          <el-descriptions :column="1" size="small" border label-width="104px">
            <el-descriptions-item label="JDBC 驱动">{{ info.driverName }} {{ shortVersion(info.driverVersion) }}</el-descriptions-item>
            <el-descriptions-item label="数据库">{{ info.productName }} {{ info.productVersion }}</el-descriptions-item>
            <el-descriptions-item label="连接串"><span class="mono">{{ info.url }}</span></el-descriptions-item>
            <el-descriptions-item label="事务隔离级别">{{ info.transactionIsolation }}</el-descriptions-item>
            <el-descriptions-item label="建连耗时">
              <el-tag size="small" type="success">{{ info.connectMillis }} ms</el-tag>
              <span class="muted">（DriverManager 直接建连，未走连接池）</span>
            </el-descriptions-item>
            <el-descriptions-item label="库内表数量">{{ info.tableCount }} 张 · 服务器时间 {{ info.serverTime }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never" class="block">
          <template #header>
            <div class="card-head">
              <span>结果集元数据 · ResultSetMetaData</span>
              <el-select v-model="tableName" size="small" style="width: 150px" @change="loadColumns">
                <el-option v-for="t in tables" :key="t" :label="t" :value="t" />
              </el-select>
            </div>
          </template>
          <el-table :data="columns" size="small" border height="252">
            <el-table-column prop="index" label="#" width="46" />
            <el-table-column prop="name" label="列名" min-width="120" />
            <el-table-column prop="type" label="SQL 类型" min-width="110" />
            <el-table-column prop="javaType" label="Java 类型" min-width="140" show-overflow-tooltip />
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="block">
      <template #header>
        <div class="card-head">
          <span>事务演示 · 扣库存 + 建订单 + 写明细，要么全成功要么全回滚</span>
          <div class="tx-actions">
            <el-button size="small" type="primary" :loading="txLoading" @click="runTx(false)">正常提交</el-button>
            <el-button size="small" type="danger" plain :loading="txLoading" @click="runTx(true)">模拟失败并回滚</el-button>
          </div>
        </div>
      </template>
      <el-alert v-if="tx" :title="tx.committed ? '事务已提交：库存已扣减，订单与明细同时落库' : '事务已回滚：三步操作全部撤销，库存没变、订单表也没有新记录'"
                :type="tx.committed ? 'success' : 'error'" :closable="false" show-icon style="margin-bottom: 12px">
        <template #default>
          <span v-if="tx.committed">订单号 {{ tx.orderNo }} · 商品 {{ tx.productName }} · 库存 {{ tx.stockBefore }} → {{ tx.stockAfter }}</span>
          <span v-else>回滚原因：{{ tx.rollbackReason }}</span>
          <span class="muted"> · 共耗时 {{ tx.totalMillis }} ms</span>
        </template>
      </el-alert>
      <el-table :data="tx ? tx.steps : []" size="small" border empty-text="点击右上角按钮执行一次事务">
        <el-table-column type="index" label="步骤" width="70" />
        <el-table-column prop="action" label="操作" min-width="200" />
        <el-table-column prop="sql" label="执行的 SQL" min-width="380" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.sql }}</span></template>
        </el-table-column>
        <el-table-column prop="affected" label="影响行数" width="100" align="right" />
      </el-table>
      <div class="tx-note">
        事务边界写在 DAO 里：<code>setAutoCommit(false)</code> → 三步 DML → <code>commit()</code>；
        任何一步抛异常就在 <code>catch</code> 里 <code>rollback()</code>，最后 <code>finally</code> 恢复自动提交并关闭连接。
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import SimpleChart from '../components/SimpleChart.vue'
import { jdbcInfo, jdbcOverview, jdbcSpotRank, jdbcTrend, jdbcTableColumns, jdbcTables, jdbcTxDemo } from '../api'

const loading = ref(false)
const info = ref({})
const overview = ref({})
const spotRank = ref([])
const trendRows = ref([])
const trendMillis = ref(0)
const tables = ref([])
const tableName = ref('biz_order')
const columns = ref([])
const tx = ref(null)
const txLoading = ref(false)

const money = (v) => Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const shortVersion = (v) => (v ? String(v).split(' ')[0] : '—')
const percent = (amount) => {
  const total = spotRank.value.reduce((sum, r) => sum + Number(r.amount || 0), 0) || 1
  return Math.round((Number(amount || 0) / total) * 100)
}

const farmerRate = computed(() => {
  const total = Number(overview.value.totalOrders || 0)
  return total ? ((Number(overview.value.farmerOrders || 0) / total) * 100).toFixed(1) : '0.0'
})

const stats = computed(() => [
  { label: '订单总量', value: Number(overview.value.totalOrders || 0).toLocaleString('zh-CN'), foot: '已支付 ' + (overview.value.paidOrders || 0) + ' 笔' },
  { label: '成交总额', value: '¥' + money(overview.value.totalAmount), foot: '客单价 ¥' + money(overview.value.avgAmount) },
  { label: '今日订单', value: Number(overview.value.todayOrders || 0), foot: '今日成交 ¥' + money(overview.value.todayAmount) },
  { label: '助农订单占比', value: farmerRate.value + '%', foot: overview.value.farmerOrders + ' / ' + overview.value.totalOrders + ' 笔' }
])

const trendLabels = computed(() => trendRows.value.map((r) => String(r.date).slice(5)))
const trendValues = computed(() => trendRows.value.map((r) => Number(r.orderCount || 0)))

async function loadInfo() {
  info.value = await jdbcInfo()
}

async function loadAll() {
  loading.value = true
  try {
    const [ov, rank, trend] = await Promise.all([jdbcOverview(), jdbcSpotRank({ limit: 5 }), jdbcTrend({ days: 7 })])
    overview.value = ov || {}
    spotRank.value = rank || []
    trendRows.value = (trend && trend.rows) || []
    trendMillis.value = (trend && trend.queryMillis) || 0
  } finally {
    loading.value = false
  }
}

async function loadColumns() {
  const res = await jdbcTableColumns({ table: tableName.value })
  columns.value = (res && res.columns) || []
}

async function runTx(simulateFailure) {
  txLoading.value = true
  try {
    tx.value = await jdbcTxDemo({ simulateFailure })
    // 提交成功后库存与销量变了，顺手刷新指标
    await loadAll()
  } finally {
    txLoading.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadInfo(), loadAll()])
  tables.value = await jdbcTables()
  await loadColumns()
})
</script>

<style scoped>
.stat-row { margin-bottom: 0; }
.stat-card { border-radius: 10px; }
.stat-label { font-size: 12.5px; color: #6b828a; }
.stat-value { font-size: 26px; font-weight: 650; color: #12333b; margin: 6px 0 2px; letter-spacing: 0.5px; }
.stat-foot { font-size: 12px; color: #8aa0a7; }
.block { margin-top: 14px; border-radius: 10px; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: 14px; color: #23454d; }
.tx-actions { display: flex; gap: 8px; }
.mono { font-family: 'JetBrains Mono', Consolas, monospace; font-size: 12px; color: #2f5d66; word-break: break-all; line-height: 1.6; }
.muted { color: #8aa0a7; font-size: 12px; margin-left: 6px; }
.tx-note { margin-top: 10px; font-size: 12.5px; color: #6b828a; line-height: 1.9; }
.tx-note code { background: #eef4f3; padding: 1px 5px; border-radius: 4px; color: #0d7f74; }
</style>
