<template>
  <div v-loading="loading">
    <el-card shadow="never" style="margin-bottom: 16px">
      <div class="toolbar">
        <el-select v-model="query.orderStatus" placeholder="订单状态" clearable style="width: 150px" @change="load">
          <el-option v-for="(name, idx) in ORDER_STATUS" :key="idx" :label="name" :value="idx" />
        </el-select>
        <el-button type="primary" @click="load">查询</el-button>
        <span class="hint">只读视图：由权限点 <code>order:view</code> 打开，不提供退款、改价等写操作。</span>
      </div>
    </el-card>

    <el-alert v-if="scoped" type="warning" :closable="false" show-icon style="margin-bottom: 12px"
              title="数据范围提示：后端 /trade/orders 目前只校验 order:view 权限，尚未按商户/农户主体过滤，本页展示的是全量订单快照；按主体过滤需要服务端增加 ownerId 维度，已列入下一迭代。"
              description="订单表本身不存 ownerId（归属由订单明细决定），所以前端也无法可靠地筛出「我的订单」——这里选择如实标注，而不是做一次看起来像过滤的隐藏。" />

    <el-card shadow="never">
      <el-table :data="rows" size="small" border>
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
            <el-tag size="small" :type="['warning', 'success', 'danger', 'warning'][row.payStatus]">{{ PAY_STATUS[row.payStatus] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.orderStatus === 4 ? 'success' : row.orderStatus >= 5 ? 'info' : 'primary'">{{ ORDER_STATUS[row.orderStatus] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination layout="total, prev, pager, next" :total="total" :page-size="query.size"
                       v-model:current-page="query.page" @current-change="load" background />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { tradeOrders } from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const scoped = computed(() => store.dataScope === 3)

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ orderStatus: null, page: 1, size: 10 })

const ORDER_STATUS = ['待付款', '待接单', '待出行', '服务中', '已完成', '已取消', '已退款']
const PAY_STATUS = ['待支付', '已支付', '已退款', '部分退款']
const ORDER_TYPE = { 1: '景区门票', 2: '民宿住宿', 3: '餐饮', 4: '乡村体验', 5: '农特产品', 6: '游玩项目' }
const fmtTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '—')

async function load() {
  loading.value = true
  try {
    const res = await tradeOrders({ orderStatus: query.orderStatus === null ? undefined : query.orderStatus, page: query.page, size: query.size })
    rows.value = res.records || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.hint { font-size: 12.5px; color: #7b949b; }
.hint code { background: #eef4f3; padding: 1px 5px; border-radius: 4px; }
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
</style>
