<template>
  <div v-loading="loading">
    <el-card shadow="never" style="margin-bottom: 16px">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="搜索商品名称" clearable style="width: 220px" @change="applyFilter" />
        <el-select v-model="query.auditStatus" placeholder="审核状态" clearable style="width: 140px" @change="load">
          <el-option label="待审核" :value="0" />
          <el-option label="已通过" :value="1" />
          <el-option label="已驳回" :value="2" />
        </el-select>
        <el-checkbox v-if="scoped && !isFarmer" v-model="mineOnly" @change="applyFilter">只看本店铺</el-checkbox>
        <el-button type="primary" @click="load">查询</el-button>
      </div>
      <div class="hint">
        本页由权限点 <code>merchant:product:manage</code> 打开，只负责上下架，不改商品资料与审核结论。
        <template v-if="isFarmer">农户账号是只读视图：商品表只有店铺维度（shopId），没有农户维度，所以这里不按「我的」过滤，也不能替店铺上下架——助农商品由所属店铺或平台维护。</template>
        <template v-else-if="scoped">当前账号的数据范围是「本店铺」，默认只列本店铺的商品；关闭勾选可查看全平台，用于核对上下架结果。过滤在前端完成，服务端尚未按店铺强制过滤。</template>
        <template v-else>当前账号的数据范围是「{{ store.dataScopeText }}」。</template>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table :data="pageRows" size="small" border>
        <el-table-column prop="productName" label="商品 / 服务" min-width="200" show-overflow-tooltip />
        <el-table-column label="类型" width="110">
          <template #default="{ row }">{{ typeName(row.productType) }}</template>
        </el-table-column>
        <el-table-column prop="shopId" label="店铺 ID" width="95" />
        <el-table-column prop="price" label="售价" width="90" />
        <el-table-column prop="stock" label="库存" width="80" />
        <el-table-column label="审核" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="['warning', 'success', 'danger'][row.auditStatus]">
              {{ ['待审核', '已通过', '已驳回'][row.auditStatus] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '在售' : '已下架' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="!isFarmer" label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button size="small" :type="row.status === 1 ? 'warning' : 'primary'" plain @click="toggleShelf(row)">
              {{ row.status === 1 ? '下架' : '上架' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination layout="total, prev, pager, next" :total="filtered.length" :page-size="pageSize"
                       v-model:current-page="page" background />
      </div>
      <el-empty v-if="!filtered.length && !loading" description="没有符合条件的商品" :image-size="60" />
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { merchantProducts, shelfProduct } from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const loading = ref(false)
const rows = ref([])
const filtered = ref([])
const page = ref(1)
const pageSize = 10
const query = reactive({ keyword: '', auditStatus: null })
// 商户/农户的数据范围是本店铺（dataScope=3），这里的过滤只影响展示；
// 服务端强制过滤属于后续迭代，本页在文案里如实说明。
const scoped = computed(() => store.dataScope === 3 && !!store.ownerId)
const isFarmer = computed(() => store.roleCode === 'FARMER')
const mineOnly = ref(true)

const PRODUCT_TYPE = { 1: '农特产品', 2: '民宿房型', 3: '餐饮套餐', 4: '乡村体验', 5: '景区门票', 6: '游玩项目' }
const typeName = (t) => PRODUCT_TYPE[t] || '其他'

const pageRows = computed(() => filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize))

function applyFilter() {
  const kw = (query.keyword || '').trim()
  filtered.value = rows.value.filter((row) => {
    if (mineOnly.value && scoped.value && !isFarmer.value && row.shopId !== store.ownerId) return false
    return !kw || (row.productName || '').includes(kw)
  })
  page.value = 1
}

async function load() {
  loading.value = true
  try {
    const res = await merchantProducts({ auditStatus: query.auditStatus === null ? undefined : query.auditStatus, page: 1, size: 200 })
    rows.value = res.records || []
    applyFilter()
  } finally {
    loading.value = false
  }
}

async function toggleShelf(row) {
  const target = row.status !== 1
  await shelfProduct(row.id, { onShelf: target, operatorId: store.user?.userId, operatorName: store.user?.nickname })
  ElMessage.success(target ? '已上架' : '已下架')
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.hint { font-size: 12.5px; color: #7b949b; margin-top: 10px; line-height: 1.7; }
.hint code { background: #eef4f3; padding: 1px 5px; border-radius: 4px; }
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
</style>
