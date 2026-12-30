<template>
  <div v-loading="loading">
    <el-tabs v-model="tab" @tab-change="onTab">
      <el-tab-pane label="入驻审核" name="apply">
        <el-table :data="applies" size="small">
          <el-table-column prop="applyNo" label="申请单号" width="180" />
          <el-table-column prop="subjectName" label="申请主体" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.applyType === 1 ? 'primary' : 'success'">
                {{ row.applyType === 1 ? '商户' : '农户' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="county" label="所在地" width="160" />
          <el-table-column prop="mainCategory" label="主营类目" width="160" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="['warning', 'success', 'danger', 'info'][row.status]">
                {{ ['待审核', '已通过', '已驳回', '材料补充'][row.status] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="170" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 0">
                <el-button size="small" type="primary" @click="audit(row, true)">通过</el-button>
                <el-button size="small" @click="audit(row, false)">驳回</el-button>
              </template>
              <span v-else style="color: #7b949b; font-size: 12px">已处理</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="农户与商户" name="owner">
        <div class="kpi-row">
          <el-card class="kpi-card" shadow="never">
            <div class="kpi-label">农户 / 合作社</div>
            <div class="kpi-value">{{ farmers.length }}</div>
            <div class="kpi-desc">已建档，含 {{ countyCount }} 个县</div>
          </el-card>
          <el-card class="kpi-card" shadow="never">
            <div class="kpi-label">商户</div>
            <div class="kpi-value">{{ merchants.length }}</div>
            <div class="kpi-desc">民宿 · 餐饮 · 景区运营</div>
          </el-card>
          <el-card class="kpi-card" shadow="never">
            <div class="kpi-label">累计订单</div>
            <div class="kpi-value">{{ totalOrders.toLocaleString() }}</div>
            <div class="kpi-desc">农户与商户历史订单合计</div>
          </el-card>
          <el-card class="kpi-card" shadow="never">
            <div class="kpi-label">平均分成比例</div>
            <div class="kpi-value">{{ avgCommission }}%</div>
            <div class="kpi-desc">平台佣金，助农订单全额结算农户</div>
          </el-card>
        </div>

        <div class="grid-2" style="margin-bottom: 16px">
          <el-card shadow="never">
            <template #header><b>商户类型分布</b>（家）</template>
            <SimpleChart v-if="merchantTypeChart.labels.length" type="pie" :labels="merchantTypeChart.labels" :values="merchantTypeChart.values" />
            <el-empty v-else description="暂无商户" :image-size="60" />
          </el-card>
          <el-card shadow="never">
            <template #header><b>订单量排行</b>（农户 + 商户 TOP 8）</template>
            <SimpleChart v-if="orderChart.labels.length" type="bar" :labels="orderChart.labels" :values="orderChart.values" color="#3f9e6b" />
            <el-empty v-else description="暂无订单" :image-size="60" />
          </el-card>
        </div>

        <div class="grid-2">
          <el-card shadow="never">
            <template #header><b>农户 / 合作社</b>（{{ farmers.length }} 户）</template>
            <el-table :data="farmers" size="small" max-height="360">
              <el-table-column prop="farmerName" label="农户" />
              <el-table-column prop="county" label="所在地" width="150" />
              <el-table-column prop="commissionRate" label="分成" width="80" />
              <el-table-column prop="orderCount" label="订单" width="80" />
            </el-table>
          </el-card>
          <el-card shadow="never">
            <template #header><b>商户</b>（{{ merchants.length }} 家）</template>
            <el-table :data="merchants" size="small" max-height="360">
              <el-table-column prop="merchantName" label="商户" />
              <el-table-column label="类型" width="100">
                <template #default="{ row }">{{ ['', '民宿', '餐饮', '景区运营', '其他'][row.merchantType] }}</template>
              </el-table-column>
              <el-table-column prop="commissionRate" label="分成" width="80" />
              <el-table-column prop="orderCount" label="订单" width="80" />
            </el-table>
          </el-card>
        </div>
      </el-tab-pane>

      <el-tab-pane label="商品管理" name="product">
        <el-table :data="products" size="small">
          <el-table-column prop="productName" label="商品 / 服务" />
          <el-table-column label="类型" width="110">
            <template #default="{ row }">
              {{ ['', '农特产品', '民宿房型', '餐饮套餐', '乡村体验', '景区门票', '游玩项目'][row.productType] }}
            </template>
          </el-table-column>
          <el-table-column prop="price" label="售价" width="100" />
          <el-table-column prop="stock" label="库存" width="80" />
          <el-table-column prop="soldCount" label="销量" width="90" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '在售' : '已下架' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="shelf(row)">{{ row.status === 1 ? '下架' : '上架' }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SimpleChart from '../components/SimpleChart.vue'
import { pageApplies, auditApply, listFarmers, listMerchants, pageProducts, shelfProduct } from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const tab = ref('owner')
const applies = ref([])
const farmers = ref([])
const merchants = ref([])
const products = ref([])
const loading = ref(false)

const MERCHANT_TYPE = ['', '民宿', '餐饮', '景区运营', '其他']

const countyCount = computed(() => new Set(farmers.value.map((f) => f.county).filter(Boolean)).size)
const totalOrders = computed(() => [...farmers.value, ...merchants.value].reduce((a, x) => a + (x.orderCount || 0), 0))
const avgCommission = computed(() => {
  const list = [...farmers.value, ...merchants.value]
  if (!list.length) return '0.0'
  return (list.reduce((a, x) => a + Number(x.commissionRate || 0), 0) / list.length).toFixed(1)
})
const merchantTypeChart = computed(() => {
  const map = {}
  merchants.value.forEach((m) => { const k = MERCHANT_TYPE[m.merchantType] || '其他'; map[k] = (map[k] || 0) + 1 })
  return { labels: Object.keys(map), values: Object.values(map) }
})
const orderChart = computed(() => {
  const list = [
    ...merchants.value.map((m) => ({ name: m.merchantName, n: m.orderCount || 0 })),
    ...farmers.value.map((f) => ({ name: f.farmerName, n: f.orderCount || 0 }))
  ].sort((a, b) => b.n - a.n).slice(0, 8)
  return {
    labels: list.map((i) => (i.name.length > 9 ? i.name.slice(0, 9) + '…' : i.name)),
    values: list.map((i) => i.n)
  }
})

async function loadApplies() {
  const page = await pageApplies({ page: 1, size: 20 })
  applies.value = page.records || []
}
async function loadOwners() {
  const [f, m] = await Promise.all([listFarmers(), listMerchants()])
  farmers.value = f || []
  merchants.value = m || []
}
async function loadProducts() {
  const page = await pageProducts({ page: 1, size: 20 })
  products.value = page.records || []
}

async function audit(row, approved) {
  let reason = null
  if (!approved) {
    const r = await ElMessageBox.prompt('请输入驳回原因', '驳回申请', { inputValue: '材料不符合要求' })
    reason = r.value
  }
  const res = await auditApply(row.id, {
    approved,
    rejectReason: reason,
    auditorId: store.user?.userId,
    auditorName: store.user?.nickname
  })
  ElMessage.success(approved
    ? `审核通过，已建档：${res.merchant?.merchantName || res.farmer?.farmerName || ''}，并完成资质存证`
    : '已驳回该申请')
  loadApplies()
  loadOwners()
}

async function shelf(row) {
  const onShelf = row.status !== 1
  await shelfProduct(row.id, { onShelf, operatorId: store.user?.userId, operatorName: store.user?.nickname })
  ElMessage.success(onShelf ? '商品已上架' : '商品已下架')
  loadProducts()
}

function onTab() {
  if (tab.value === 'owner' && !farmers.value.length) loadOwners()
  if (tab.value === 'product' && !products.value.length) loadProducts()
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([loadApplies(), loadOwners(), loadProducts()])
  } finally {
    loading.value = false
  }
})
</script>