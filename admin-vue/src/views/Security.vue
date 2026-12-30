<template>
  <div v-loading="loading">
    <div class="kpi-row">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">存证记录</div>
        <div class="kpi-value">{{ chainTotal }}</div>
        <div class="kpi-desc">仅哈希摘要上链，不落明文</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">审计日志</div>
        <div class="kpi-value">{{ auditTotal }}</div>
        <div class="kpi-desc">敏感操作全部留痕</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">结算批次</div>
        <div class="kpi-value">{{ batchTotal }}</div>
        <div class="kpi-desc">含农户分成批次</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">链上状态</div>
        <div class="kpi-value" style="font-size: 20px">已验证</div>
        <div class="kpi-desc">prev_hash 链式校验</div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-bottom: 16px">
      <template #header><b>区块链存证记录</b></template>
      <el-table :data="chains" size="small">
        <el-table-column prop="recordNo" label="存证编号" width="180" />
        <el-table-column label="业务类型" width="110">
          <template #default="{ row }">
            {{ ['', '订单交易', '游客身份', '农户资质', '分成结算', '路线版权', '操作审计'][row.bizType] }}
          </template>
        </el-table-column>
        <el-table-column prop="dataSummary" label="数据摘要" show-overflow-tooltip />
        <el-table-column label="哈希" width="200">
          <template #default="{ row }"><span class="hash-text">{{ (row.dataHash || '').slice(0, 16) }}…</span></template>
        </el-table-column>
        <el-table-column prop="blockHeight" label="区块高度" width="130" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="verify(row)">校验</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header><b>操作审计日志</b></template>
        <el-table :data="audits" size="small" max-height="320">
          <el-table-column prop="userName" label="操作人" width="100" />
          <el-table-column prop="module" label="模块" width="100" />
          <el-table-column label="动作" width="90">
            <template #default="{ row }">
              {{ ['', '新增', '修改', '删除', '审核', '导出', '登录', '下发指令'][row.action] }}
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="说明" show-overflow-tooltip />
        </el-table>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div style="display: flex; justify-content: space-between; align-items: center">
            <b>分成结算批次</b>
            <el-button size="small" type="primary" @click="generate">生成结算批次</el-button>
          </div>
        </template>
        <el-table :data="batches" size="small" max-height="320">
          <el-table-column prop="batchNo" label="批次号" width="170" />
          <el-table-column prop="ownerName" label="结算主体" show-overflow-tooltip />
          <el-table-column label="类型" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.ownerType === 2 ? 'success' : 'primary'">
                {{ row.ownerType === 2 ? '农户' : '商户' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="settleAmount" label="结算金额" width="120" />
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { pageChainRecords, verifyChain, pageAuditLogs, pageBatches, generateSettlement } from '../api'

const chains = ref([])
const audits = ref([])
const batches = ref([])
const chainTotal = ref(0)
const auditTotal = ref(0)
const batchTotal = ref(0)
const loading = ref(false)

async function load() {
  const [c, a, b] = await Promise.all([
    pageChainRecords({ page: 1, size: 10 }),
    pageAuditLogs({ page: 1, size: 10 }),
    pageBatches({ page: 1, size: 10 })
  ])
  chains.value = c.records || []
  chainTotal.value = c.total
  audits.value = a.records || []
  auditTotal.value = a.total
  batches.value = b.records || []
  batchTotal.value = b.total
}

async function verify(row) {
  const r = await verifyChain(row.recordNo)
  if (r.valid) {
    ElMessage.success(`校验通过：${r.chainTip} 链式哈希一致`)
  } else {
    ElMessage.error('校验失败：记录可能被篡改')
  }
}

async function generate() {
  const r = await generateSettlement({})
  ElMessage.success(`生成 ${r.batchCount} 个结算批次，合计结算 ¥${r.totalSettleAmount}`)
  load()
}

onMounted(async () => {
  loading.value = true
  try { await load() } finally { loading.value = false }
})
</script>