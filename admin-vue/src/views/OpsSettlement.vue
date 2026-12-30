<template>
  <div v-loading="loading">
    <el-card shadow="never" style="margin-bottom: 16px">
      <div class="toolbar">
        <el-select v-model="query.ownerType" placeholder="结算对象" clearable style="width: 150px" :disabled="scoped" @change="load">
          <el-option label="商户" :value="1" />
          <el-option label="农户" :value="2" />
          <el-option label="平台" :value="3" />
        </el-select>
        <el-button type="primary" @click="load">查询</el-button>
        <span class="hint">
          只读视图：由权限点 <code>settlement:view</code> 打开。批次生成与打款属于财务动作，本页不提供入口。
        </span>
      </div>
    </el-card>

    <el-alert v-if="scoped" type="info" :closable="false" show-icon style="margin-bottom: 12px"
              :title="'数据范围：' + (ownerLabel ? '本' + ownerLabel : '本主体') + '（' + (store.user.ownerId ? 'ownerId=' + store.user.ownerId : '未绑定主体') + '）'"
              description="服务端 /settlement/batches 支持按 ownerType 过滤、不支持 ownerId，所以本页先按类型取回，再在前端按 ownerId 精确到本主体；批次总量很小，这样做的结果与「只查我的」一致。" />

    <el-card shadow="never">
      <el-table :data="rows" size="small" border>
        <el-table-column prop="batchNo" label="批次号" width="180" />
        <el-table-column label="对象" width="90">
          <template #default="{ row }">{{ OWNER_TYPE[row.ownerType] }}</template>
        </el-table-column>
        <el-table-column prop="ownerName" label="结算对象名称" min-width="160" show-overflow-tooltip />
        <el-table-column label="账期" width="200">
          <template #default="{ row }">{{ row.periodStart }} ~ {{ row.periodEnd }}</template>
        </el-table-column>
        <el-table-column prop="orderCount" label="订单数" width="90" />
        <el-table-column prop="totalAmount" label="订单总额" width="110" />
        <el-table-column prop="commissionAmount" label="平台佣金" width="110" />
        <el-table-column prop="settleAmount" label="应结算" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="['warning', 'primary', 'success', 'danger'][row.settleStatus]">
              {{ SETTLE_STATUS[row.settleStatus] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openDetail(row)">明细</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!scoped" class="pager">
        <el-pagination layout="total, prev, pager, next" :total="total" :page-size="query.size"
                       v-model:current-page="query.page" @current-change="load" background />
      </div>
    </el-card>

    <el-dialog v-model="detailVisible" :title="'结算明细 · ' + detailBatchNo" width="760px">
      <el-table :data="details" size="small" border>
        <el-table-column prop="orderNo" label="订单号" width="180" />
        <el-table-column label="业务类型" width="110">
          <template #default="{ row }">{{ BIZ_TYPE[row.bizType] || '其他' }}</template>
        </el-table-column>
        <el-table-column prop="orderAmount" label="订单金额" width="110" />
        <el-table-column prop="commissionRate" label="佣金比例" width="100" />
        <el-table-column prop="commissionAmount" label="佣金" width="100" />
        <el-table-column prop="settleAmount" label="应结算" width="110" />
      </el-table>
      <el-empty v-if="!details.length" description="该批次暂无明细" :image-size="60" />
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { batchDetails, pageBatches } from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const scoped = computed(() => store.dataScope === 3 && !!store.user.ownerId)
const myOwnerType = computed(() => (store.roleCode === 'MERCHANT' ? 1 : store.roleCode === 'FARMER' ? 2 : null))
const ownerLabel = computed(() => ({ 1: '店铺', 2: '农户' }[myOwnerType.value] || ''))

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const details = ref([])
const detailVisible = ref(false)
const detailBatchNo = ref('')
const query = reactive({ ownerType: null, page: 1, size: 10 })

const OWNER_TYPE = { 1: '商户', 2: '农户', 3: '平台' }
const SETTLE_STATUS = ['待结算', '结算中', '已结算', '已驳回']
const BIZ_TYPE = { 1: '门票', 2: '住宿', 3: '餐饮', 4: '体验', 5: '农特产品', 6: '游玩项目' }

async function load() {
  loading.value = true
  try {
    if (scoped.value) {
      // 商户 / 农户：服务端只支持 ownerType，本页再按 ownerId 精确到本主体
      const res = await pageBatches({ ownerType: myOwnerType.value, page: 1, size: 200 })
      const mine = (res.records || []).filter((r) => r.ownerId === store.user.ownerId)
      rows.value = mine
      total.value = mine.length
      return
    }
    const res = await pageBatches({ ownerType: query.ownerType === null ? undefined : query.ownerType, page: query.page, size: query.size })
    rows.value = res.records || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

async function openDetail(row) {
  detailBatchNo.value = row.batchNo
  detailVisible.value = true
  details.value = (await batchDetails(row.batchNo)) || []
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.hint { font-size: 12.5px; color: #7b949b; }
.hint code { background: #eef4f3; padding: 1px 5px; border-radius: 4px; }
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
</style>
