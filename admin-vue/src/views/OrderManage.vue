<template>
  <div v-loading="loading">
    <div class="kpi-row">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">订单总数</div><div class="kpi-value">{{ stats.total || 0 }}</div>
        <div class="kpi-desc">待付款 {{ stats.unpaid || 0 }} · 已完成 {{ stats.finished || 0 }}</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">交易总额（已支付）</div><div class="kpi-value">¥{{ stats.totalAmount || 0 }}</div>
        <div class="kpi-desc">平台佣金 ¥{{ stats.commissionAmount || 0 }}</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">助农订单实收</div><div class="kpi-value">¥{{ stats.farmerAmount || 0 }}</div>
        <div class="kpi-desc">助农订单 {{ stats.farmerOrders || 0 }} 笔，直接结算给农户</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">退款处理中</div>
        <div class="kpi-value" :style="{ color: stats.refunding > 0 ? '#cf4b3c' : '#12303a' }">{{ stats.refunding || 0 }}</div>
        <div class="kpi-desc">需要审核的退款申请</div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-bottom: 16px">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="订单号 / 联系人" clearable style="width: 200px" @change="load" />
        <el-select v-model="query.orderStatus" placeholder="订单状态" clearable style="width: 140px" @change="load">
          <el-option v-for="(n, i) in ORDER_STATUS" :key="i" :label="n" :value="i" />
        </el-select>
        <el-select v-model="query.payStatus" placeholder="支付状态" clearable style="width: 140px" @change="load">
          <el-option v-for="(n, i) in PAY_STATUS" :key="i" :label="n" :value="i" />
        </el-select>
        <el-checkbox v-model="query.farmerOnly" @change="load">只看助农订单</el-checkbox>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="exportCsv">导出 Excel 报表</el-button>
      </div>
    </el-card>

    <el-card shadow="never" style="margin-bottom: 16px">
      <el-table :data="orders" size="small" border>
        <el-table-column prop="orderNo" label="订单号" width="180" />
        <el-table-column label="类型" width="100">
          <template #default="{ row }">{{ ORDER_TYPE[row.orderType] || '其他' }}</template>
        </el-table-column>
        <el-table-column prop="payAmount" label="实付" width="90" />
        <el-table-column prop="commissionAmount" label="佣金" width="90" />
        <el-table-column prop="ownerAmount" label="经营者实收" width="110" />
        <el-table-column label="助农" width="70">
          <template #default="{ row }">
            <el-tag v-if="row.hasFarmerItem === 1" size="small" type="success">是</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="支付" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="['warning', 'success', 'danger', 'warning'][row.payStatus]">
              {{ PAY_STATUS[row.payStatus] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.orderStatus === 4 ? 'success' : row.orderStatus >= 5 ? 'info' : 'primary'">
              {{ ORDER_STATUS[row.orderStatus] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openDetail(row)">详情</el-button>
            <el-button size="small" type="success" plain @click="verifyChainAction(row)">区块链校验</el-button>
            <el-button v-if="row.refundStatus === 1" size="small" type="danger" @click="openRefund(row)">退款审核</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header><b>热门景区排行</b>（按订单数）</template>
        <SimpleChart v-if="topSpots.length" type="bar" :labels="topSpots.map(i => i.label)" :values="topSpots.map(i => i.value)" color="#2b7ea8" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>商品销售额排行</b></template>
        <SimpleChart v-if="topProducts.length" type="bar" :labels="topProducts.map(i => i.label)" :values="topProducts.map(i => i.value)" color="#0d7f74" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
    </div>

    <!-- 订单详情 -->
    <el-drawer v-model="detailDrawer" title="订单详情" size="620px">
      <div v-if="detail.order && detail.order.orderNo">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="订单号">{{ detail.order.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="类型">{{ ORDER_TYPE[detail.order.orderType] }}</el-descriptions-item>
          <el-descriptions-item label="实付金额">¥{{ detail.order.payAmount }}</el-descriptions-item>
          <el-descriptions-item label="平台佣金">¥{{ detail.order.commissionAmount }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ detail.order.contactName }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ detail.order.contactPhone }}</el-descriptions-item>
          <el-descriptions-item label="出行日期">{{ detail.order.travelDate }}</el-descriptions-item>
          <el-descriptions-item label="人数">{{ detail.order.visitorCount }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="sub">订单明细（按履约方拆分）</h4>
        <el-table :data="detail.items" size="small" border>
          <el-table-column prop="productName" label="商品" min-width="150" />
          <el-table-column prop="ownerName" label="履约方" width="140" />
          <el-table-column label="主体" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.ownerType === 2 ? 'success' : 'primary'">
                {{ row.ownerType === 2 ? '农户' : '商户' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="unitPrice" label="单价" width="80" />
          <el-table-column prop="quantity" label="数量" width="70" />
          <el-table-column prop="amount" label="小计" width="90" />
          <el-table-column prop="commissionRate" label="费率%" width="80" />
        </el-table>

        <h4 class="sub">支付与退款</h4>
        <el-descriptions v-if="detail.payment && detail.payment.payNo" :column="1" border size="small">
          <el-descriptions-item label="支付流水">{{ detail.payment.payNo }}</el-descriptions-item>
          <el-descriptions-item label="第三方交易号">{{ detail.payment.transactionId }}</el-descriptions-item>
          <el-descriptions-item label="支付时间">{{ fmtTime(detail.payment.payTime) }}</el-descriptions-item>
        </el-descriptions>
        <el-table v-if="detail.refunds && detail.refunds.length" :data="detail.refunds" size="small" border style="margin-top: 10px">
          <el-table-column prop="refundNo" label="退款单号" width="170" />
          <el-table-column prop="refundAmount" label="金额" width="90" />
          <el-table-column prop="refundReason" label="原因" min-width="140" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">{{ ['待处理', '处理中', '已退款', '已驳回'][row.refundStatus] }}</template>
          </el-table-column>
        </el-table>
        <div v-else class="muted" style="margin-top: 8px; font-size: 13px">无退款记录</div>
      </div>
      <el-empty v-else description="加载中" />
    </el-drawer>

    <!-- 区块链校验 -->
    <el-dialog v-model="chainDialog" title="区块链哈希校验" width="620px">
      <div v-if="chainResult">
        <el-alert :type="chainResult.dataMatched && chainResult.chainLinked ? 'success' : 'error'"
                  :title="chainResult.message" :closable="false" show-icon style="margin-bottom: 16px" />
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="业务单号">{{ chainResult.bizNo }}</el-descriptions-item>
          <el-descriptions-item label="是否已存证">{{ chainResult.chained ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="链上哈希"><span class="hash">{{ chainResult.storedHash || '—' }}</span></el-descriptions-item>
          <el-descriptions-item label="重算哈希"><span class="hash">{{ chainResult.recomputedHash || '—' }}</span></el-descriptions-item>
          <el-descriptions-item label="哈希是否一致">{{ chainResult.dataMatched ? '一致' : '不一致（数据可能被篡改）' }}</el-descriptions-item>
          <el-descriptions-item label="链式前驱校验">{{ chainResult.chainLinked ? '通过' : '不通过' }}</el-descriptions-item>
        </el-descriptions>
        <div class="muted" style="margin-top: 12px; font-size: 12.5px; line-height: 1.8">
          校验口径：用数据库中当前的订单号、实付金额、经营者实收、是否助农四个字段重新计算 SHA-256，
          与下单时写入链上的哈希比对。四个字段任何一个被改动，重算哈希都会变化。
        </div>
      </div>
      <el-empty v-else description="校验中" />
    </el-dialog>

    <!-- 退款审核 -->
    <el-dialog v-model="refundDialog" title="退款审核" width="520px">
      <el-form label-width="90px">
        <el-form-item label="订单号">{{ refundForm.orderNo }}</el-form-item>
        <el-form-item label="退款金额">¥{{ refundForm.amount }}</el-form-item>
        <el-form-item label="退款原因">{{ refundForm.reason }}</el-form-item>
        <el-form-item label="审核意见">
          <el-input v-model="refundForm.remark" type="textarea" :rows="3" placeholder="同意或驳回的说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="danger" plain @click="doRefund(false)">驳回退款</el-button>
        <el-button type="primary" @click="doRefund(true)">同意退款</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { pageOrders, orderDetail, orderStats, verifyOrderChain, auditRefund, downloadCsv } from '../api'
import SimpleChart from '../components/SimpleChart.vue'
import { useUserStore } from '../store/user'

const store = useUserStore()
const ORDER_STATUS = ['待付款', '待接单', '待出行', '服务中', '已完成', '已取消', '已退款']
const PAY_STATUS = ['待支付', '已支付', '已退款', '部分退款']
const ORDER_TYPE = { 1: '景区门票', 2: '民宿住宿', 3: '餐饮', 4: '乡村体验', 5: '农特产品', 6: '游玩项目' }

const loading = ref(false)
const orders = ref([])
const stats = ref({})
const topProducts = ref([])
const topSpots = ref([])
const query = reactive({ keyword: '', orderStatus: null, payStatus: null, farmerOnly: false, page: 1, size: 50 })

const detailDrawer = ref(false)
const detail = ref({})
const chainDialog = ref(false)
const chainResult = ref(null)
const refundDialog = ref(false)
const refundForm = reactive({ orderNo: '', amount: 0, reason: '', remark: '' })

const fmtTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '—')

async function load() {
  const page = await pageOrders({ ...query })
  orders.value = page.records || []
}

async function loadStats() {
  const data = await orderStats()
  stats.value = data.stats || {}
  topProducts.value = data.topProducts || []
  topSpots.value = data.topSpots || []
}

async function openDetail(row) {
  detailDrawer.value = true
  detail.value = await orderDetail(row.orderNo)
}

async function verifyChainAction(row) {
  chainResult.value = null
  chainDialog.value = true
  chainResult.value = await verifyOrderChain(row.orderNo)
}

function openRefund(row) {
  refundForm.orderNo = row.orderNo
  refundForm.amount = row.payAmount
  refundForm.reason = row.cancelReason || '用户申请退款'
  refundForm.remark = ''
  refundDialog.value = true
}

async function doRefund(approved) {
  await auditRefund(refundForm.orderNo, {
    approved, reason: refundForm.remark, operatorId: store.user?.userId, operatorName: store.user?.nickname
  })
  ElMessage.success(approved ? '退款已通过，订单转为已退款' : '退款已驳回')
  refundDialog.value = false
  load(); loadStats()
}

async function exportCsv() {
  await downloadCsv('/manage/orders/export',
    { orderStatus: query.orderStatus ?? '', payStatus: query.payStatus ?? '', farmerOnly: query.farmerOnly },
    '订单报表.csv')
  ElMessage.success('报表已导出，可直接用 Excel 打开')
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([load(), loadStats()])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.muted { color: #7b949b; }
.sub { margin: 20px 0 10px; font-size: 14px; }
.hash { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; color: #3a5a63; }
</style>