<template>
  <div v-loading="loading">
    <div class="kpi-row">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">商品总数</div>
        <div class="kpi-value">{{ total }}</div>
        <div class="kpi-desc">含农产、体验、餐饮、民宿等</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">待审核</div>
        <div class="kpi-value" :style="{ color: pending > 0 ? '#d1892b' : '#12303a' }">{{ pending }}</div>
        <div class="kpi-desc">农户提交后需审核才能上架</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">在售商品</div>
        <div class="kpi-value">{{ onShelf }}</div>
        <div class="kpi-desc">小程序游客端可见</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">农户直供</div>
        <div class="kpi-value">{{ farmerDirect }}</div>
        <div class="kpi-desc">助农板块核心商品</div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-bottom: 16px">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="搜索商品名称" clearable style="width: 200px" @change="load" />
        <el-select v-model="query.auditStatus" placeholder="审核状态" clearable style="width: 140px" @change="load">
          <el-option label="待审核" :value="0" /><el-option label="已通过" :value="1" /><el-option label="已驳回" :value="2" />
        </el-select>
        <el-select v-model="query.productType" placeholder="商品类型" clearable style="width: 150px" @change="load">
          <el-option v-for="t in [1,2,3,4,5,6]" :key="t" :label="typeName(t)" :value="t" />
        </el-select>
        <el-select v-model="query.farmerDirect" placeholder="是否助农" clearable style="width: 130px" @change="load">
          <el-option label="农户直供" :value="1" />
        </el-select>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="exportCsv">导出报表</el-button>
      </div>
    </el-card>

    <el-card shadow="never" style="margin-bottom: 16px">
      <el-table :data="products" size="small" border>
        <el-table-column prop="productName" label="商品 / 服务" min-width="200" />
        <el-table-column label="类型" width="110">
          <template #default="{ row }">{{ typeName(row.productType) }}</template>
        </el-table-column>
        <el-table-column prop="price" label="售价" width="90" />
        <el-table-column prop="stock" label="库存" width="80" />
        <el-table-column prop="soldCount" label="销量" width="90" />
        <el-table-column label="农户直供" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.isFarmerDirect === 1" size="small" type="success">是</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="originPlace" label="产地" width="170" show-overflow-tooltip />
        <el-table-column label="审核状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="['warning', 'success', 'danger'][row.auditStatus]">
              {{ ['待审核', '已通过', '已驳回'][row.auditStatus] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="上下架" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '在售' : '已下架' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <template v-if="row.auditStatus === 0">
              <el-button size="small" type="primary" @click="approve(row)">通过</el-button>
              <el-button size="small" type="warning" plain @click="reject(row)">驳回</el-button>
            </template>
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" @click="openStock(row)">库存</el-button>
            <el-button size="small" plain @click="toggleShelf(row)">{{ row.status === 1 ? '下架' : '上架' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header><b>商品销量排行 TOP10</b></template>
        <SimpleChart v-if="sales.length" type="bar" :labels="sales.map(i => i.label)" :values="sales.map(i => i.value)" color="#0d7f74" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>助农商品销售额排行（售价×销量）</b></template>
        <SimpleChart v-if="amount.length" type="bar" :labels="amount.map(i => i.label)" :values="amount.map(i => i.value)" color="#c98b28" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
    </div>

    <div class="grid-2" style="margin-top: 16px">
      <el-card shadow="never">
        <template #header><b>商品类型分布</b>（当前筛选结果 {{ products.length }} 条）</template>
        <SimpleChart v-if="typeChart.labels.length" type="pie" :labels="typeChart.labels" :values="typeChart.values" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>库存预警</b>（库存最少的 8 个商品）</template>
        <SimpleChart v-if="stockChart.labels.length" type="bar" :labels="stockChart.labels" :values="stockChart.values" color="#c1503c" />
        <el-empty v-else description="暂无数据" :image-size="60" />
      </el-card>
    </div>

    <!-- 编辑对话框 -->
    <el-dialog v-model="editDialog" title="编辑商品" width="600px">
      <el-form :model="editForm" label-width="100px">
        <el-form-item label="商品名称"><el-input v-model="editForm.productName" /></el-form-item>
        <el-form-item label="售价"><el-input-number v-model="editForm.price" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="市场价"><el-input-number v-model="editForm.marketPrice" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="规格单位"><el-input v-model="editForm.unit" style="width: 200px" /></el-form-item>
        <el-form-item label="产地"><el-input v-model="editForm.originPlace" /></el-form-item>
        <el-form-item label="发货说明"><el-input v-model="editForm.deliveryNote" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editDialog = false">取消</el-button>
        <el-button type="primary" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 库存对话框 -->
    <el-dialog v-model="stockDialog" title="库存调整" width="460px">
      <el-form label-width="110px">
        <el-form-item label="当前库存">{{ stockForm.current }}</el-form-item>
        <el-form-item label="盘点后库存"><el-input-number v-model="stockForm.stock" :min="0" /></el-form-item>
        <el-form-item label="或增量调整"><el-input-number v-model="stockForm.delta" :step="50" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="stockDialog = false">取消</el-button>
        <el-button type="primary" @click="saveStock">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  pageProducts, auditProduct, updateProduct, updateProductStock, changeProductStatus,
  productStats, downloadCsv
} from '../api'
import SimpleChart from '../components/SimpleChart.vue'
import { useUserStore } from '../store/user'

const store = useUserStore()
const loading = ref(false)
const products = ref([])
const total = ref(0)
const sales = ref([])
const amount = ref([])
const query = reactive({ keyword: '', auditStatus: null, productType: null, farmerDirect: null, page: 1, size: 50 })

const editDialog = ref(false)
const stockDialog = ref(false)
const editForm = reactive({})
const stockForm = reactive({ current: 0, stock: null, delta: 0 })

const pending = computed(() => products.value.filter((p) => p.auditStatus === 0).length)
const onShelf = computed(() => products.value.filter((p) => p.status === 1).length)
const farmerDirect = computed(() => products.value.filter((p) => p.isFarmerDirect === 1).length)

const typeName = (t) => ['', '农特产品', '民宿房型', '餐饮套餐', '乡村体验', '景区门票', '游玩项目'][t] || '其他'

const typeChart = computed(() => {
  const map = {}
  products.value.forEach((p) => { const k = typeName(p.productType); map[k] = (map[k] || 0) + 1 })
  return { labels: Object.keys(map), values: Object.values(map) }
})
const stockChart = computed(() => {
  const list = [...products.value].sort((a, b) => (a.stock || 0) - (b.stock || 0)).slice(0, 8)
  return {
    labels: list.map((p) => (p.productName.length > 9 ? p.productName.slice(0, 9) + '…' : p.productName)),
    values: list.map((p) => p.stock || 0)
  }
})

async function load() {
  const page = await pageProducts({ ...query })
  products.value = page.records || []
  total.value = page.total
}

async function loadStats() {
  const data = await productStats()
  sales.value = data.salesRanking || []
  amount.value = data.amountRanking || []
}

async function approve(row) {
  await auditProduct(row.id, { approved: true, remark: '资料齐全，审核通过', auditorId: store.user?.userId })
  ElMessage.success('审核通过，商品已上架')
  load()
}

async function reject(row) {
  const r = await ElMessageBox.prompt('请填写修改意见，会同步退回给农户', '驳回商品', {
    inputValue: '商品图片不清晰，请重新上传实拍图'
  })
  await auditProduct(row.id, { approved: false, remark: r.value, auditorId: store.user?.userId })
  ElMessage.success('已驳回并退回农户修改')
  load()
}

function openEdit(row) {
  Object.keys(editForm).forEach((k) => delete editForm[k])
  Object.assign(editForm, { ...row })
  editDialog.value = true
}

async function saveEdit() {
  await updateProduct(editForm.id, { ...editForm })
  ElMessage.success('商品信息已保存')
  editDialog.value = false
  load()
}

function openStock(row) {
  stockForm.current = row.stock
  stockForm.stock = row.stock
  stockForm.delta = 0
  stockForm.id = row.id
  stockDialog.value = true
}

async function saveStock() {
  await updateProductStock(stockForm.id, { stock: stockForm.stock, delta: stockForm.delta })
  ElMessage.success('库存已更新')
  stockDialog.value = false
  load()
}

async function toggleShelf(row) {
  const next = row.status !== 1
  await changeProductStatus(row.id, { onShelf: next })
  ElMessage.success(next ? '商品已上架' : '商品已下架')
  load()
}

async function exportCsv() {
  await downloadCsv('/manage/products/export',
    { productType: query.productType || '', auditStatus: query.auditStatus ?? '', farmerDirect: query.farmerDirect || '' },
    '助农商品报表.csv')
  ElMessage.success('报表已导出')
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
</style>