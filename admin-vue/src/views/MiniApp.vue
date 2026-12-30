<template>
  <div v-loading="loading">
    <el-alert
      title="这里维护的内容会直接出现在微信小程序游客端，保存后小程序下拉刷新即可看到。"
      type="success" :closable="false" show-icon class="mb12" />

    <el-tabs v-model="tab" @tab-change="onTabChange">
      <!-- ============ 首页轮播与弹窗 ============ -->
      <el-tab-pane label="首页轮播与弹窗" name="banner">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>首页轮播图（配置键 mini.banner）</span>
              <el-button size="small" type="primary" :disabled="!canEdit" @click="addBanner">新增一屏</el-button>
            </div>
          </template>
          <el-table :data="banners" size="small" border>
            <el-table-column label="序号" type="index" width="70" />
            <el-table-column label="标题" min-width="200">
              <template #default="{ row }">
                <el-input v-model="row.title" size="small" placeholder="例如：桂林山水甲天下" />
              </template>
            </el-table-column>
            <el-table-column label="副标题 / 说明" min-width="220">
              <template #default="{ row }">
                <el-input v-model="row.sub" size="small" placeholder="例如：喀斯特峰林 · 漓江竹筏" />
              </template>
            </el-table-column>
            <el-table-column label="角标" width="140">
              <template #default="{ row }">
                <el-input v-model="row.tag" size="small" placeholder="城市名片" />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ $index }">
                <el-button size="small" type="danger" link @click="removeBanner($index)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="mt12">
            <el-button type="primary" size="small" :disabled="!canEdit" @click="saveBanners">保存轮播配置</el-button>
            <span class="hint">小程序轮播图使用渐变色占位（无图片依赖），标题与说明会按顺序展示。</span>
          </div>
        </el-card>

        <el-card shadow="never" class="mt12">
          <template #header><span>小程序首页弹窗预览（取置顶的景区公告 / 客流提示）</span></template>
          <el-empty v-if="!home.popupNotice" description="暂无置顶公告，去「景区资源管理 → 景区公告」把公告设为置顶即可弹窗" />
          <div v-else class="popup-preview">
            <el-tag size="small" type="warning">{{ categoryText(home.popupNotice.category) }}</el-tag>
            <div class="popup-title">{{ home.popupNotice.title }}</div>
            <div class="popup-body">{{ home.popupNotice.content || home.popupNotice.summary }}</div>
          </div>
        </el-card>

        <el-card shadow="never" class="mt12">
          <template #header><span>小程序首页当前内容</span></template>
          <el-row :gutter="12">
            <el-col :span="8">
              <div class="mini-block">
                <div class="mini-block-title">热门景区</div>
                <div v-for="s in home.hotSpots || []" :key="s.id" class="mini-line">
                  {{ s.spotName }}<span class="muted"> · {{ s.regionName }}</span>
                </div>
              </div>
            </el-col>
            <el-col :span="8">
              <div class="mini-block">
                <div class="mini-block-title">官方精选路线</div>
                <div v-for="r in home.officialRoutes || []" :key="r.routeNo" class="mini-line">
                  {{ r.routeName }}<span class="muted"> · 匹配度 {{ r.matchScore }}%</span>
                </div>
              </div>
            </el-col>
            <el-col :span="8">
              <div class="mini-block">
                <div class="mini-block-title">乡村打卡点</div>
                <div v-for="r in home.ruralSpots || []" :key="r.id" class="mini-line">
                  {{ r.resourceName }}<span class="muted"> · {{ r.county }}</span>
                </div>
              </div>
            </el-col>
          </el-row>
        </el-card>
      </el-tab-pane>

      <!-- ============ 连通性自检 ============ -->
      <el-tab-pane label="小程序连通性自检" name="health">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>游客端接口连通性（管理端配置 → 小程序展示的闭环）</span>
              <el-button size="small" type="primary" @click="runHealth">重新检测</el-button>
            </div>
          </template>
          <el-table :data="health" size="small" border>
            <el-table-column prop="name" label="链路" min-width="200" />
            <el-table-column prop="api" label="接口" min-width="240" />
            <el-table-column label="结果" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="row.ok ? 'success' : 'danger'">{{ row.ok ? '正常' : '异常' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="detail" label="返回摘要" min-width="260" />
          </el-table>
          <div class="hint mt12">
            自检直接调用小程序使用的 /api/v1/mini/** 接口，覆盖首页聚合、景点筛选、景区实时客流、官方路线与离线包。
          </div>
        </el-card>
      </el-tab-pane>

      <!-- ============ 官方路线 ============ -->
      <el-tab-pane label="官方精选路线" name="route">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>游览路线推荐到小程序首页</span>
              <div>
                <el-input v-model="routeKeyword" size="small" placeholder="路线名称" style="width:180px" />
                <el-button size="small" @click="loadRoutes">查询</el-button>
              </div>
            </div>
          </template>
          <el-table :data="routes" size="small" border>
            <el-table-column prop="routeNo" label="路线编号" width="170" />
            <el-table-column prop="routeName" label="路线名称" min-width="200" />
            <el-table-column label="来源" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="row.source === 2 ? 'warning' : 'info'">
                  {{ row.source === 2 ? '官方录入' : '游客算法生成' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="天数 / 预算" width="150">
              <template #default="{ row }">{{ row.dayCount }} 天 / ￥{{ row.budgetAmount }}</template>
            </el-table-column>
            <el-table-column label="小程序首页" width="130">
              <template #default="{ row }">
                <el-tag size="small" :type="row.isRecommended === 1 ? 'success' : 'info'">
                  {{ row.isRecommended === 1 ? '已推荐' : '未推荐' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="160" fixed="right">
              <template #default="{ row }">
                <el-button size="small" :disabled="!canEdit"
                  @click="toggleRecommend(row)">{{ row.isRecommended === 1 ? '取消推荐' : '推荐到首页' }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination class="mt12" small layout="total, prev, pager, next" :total="routeTotal"
            :page-size="routeSize" :current-page="routePage" @current-change="onRoutePage" />
        </el-card>
      </el-tab-pane>

      <!-- ============ 助农商品上架状态 ============ -->
      <el-tab-pane label="小程序助农货架" name="product">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>审核通过并上架的商品会出现在小程序「助农」专区</span>
              <el-button size="small" @click="loadProducts">刷新</el-button>
            </div>
          </template>
          <el-table :data="products" size="small" border>
            <el-table-column prop="productName" label="商品" min-width="180" />
            <el-table-column prop="shopName" label="店铺 / 农户" min-width="150" />
            <el-table-column label="类型" width="110">
              <template #default="{ row }">{{ productTypeText(row.productType) }}</template>
            </el-table-column>
            <el-table-column label="价格" width="100">
              <template #default="{ row }">￥{{ row.price }}</template>
            </el-table-column>
            <el-table-column prop="stock" label="库存" width="80" />
            <el-table-column prop="soldCount" label="已售" width="80" />
            <el-table-column label="小程序可见" width="120">
              <template #default="{ row }">
                <el-tag size="small" :type="row.auditStatus === 1 && row.status === 1 ? 'success' : 'info'">
                  {{ row.auditStatus === 1 && row.status === 1 ? '展示中' : '未展示' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination class="mt12" small layout="total, prev, pager, next" :total="productTotal"
            :page-size="productSize" :current-page="productPage" @current-change="onProductPage" />
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  listConfigs, saveConfig, miniHome, miniOfficialRoutes, miniSpotDetail, miniOfflinePackage,
  pageRoutes, recommendRoute, pageProducts
} from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const tab = ref('banner')
const loading = ref(false)
const home = ref({})
const banners = ref([])
const bannerKey = ref('mini.banner')
const configRow = ref(null)
const health = ref([])

const routes = ref([])
const routeTotal = ref(0)
const routePage = ref(1)
const routeSize = ref(10)
const routeKeyword = ref('')

const products = ref([])
const productTotal = ref(0)
const productPage = ref(1)
const productSize = ref(10)

// 只有具备系统管理/景区管理权限的账号才允许改动小程序配置
const canEdit = computed(() => store.has('system:manage') || store.has('scenic:manage'))

const CATEGORY = ['', '景区公告', '客流提示', '乡村文旅', '出行提示', '活动推广']
const PRODUCT_TYPE = { 1: '农特产品', 2: '民宿房型', 3: '餐饮套餐', 4: '乡村体验', 5: '景区门票', 6: '游玩项目' }
const categoryText = (c) => CATEGORY[c] || '出行提示'
const productTypeText = (t) => PRODUCT_TYPE[t] || '其它'

async function loadHome() {
  home.value = await miniHome({ bannerLimit: 6 })
}

/** 轮播配置存在 sys_config.mini.banner，值是一段 JSON 数组 */
async function loadBanners() {
  let list = []
  try {
    list = await listConfigs()
  } catch (e) {
    // 没有系统管理权限的账号只读不到配置，页面其余部分照常使用
    banners.value = []
    return
  }
  const row = (list || []).find((c) => c.configKey === bannerKey.value)
  configRow.value = row || null
  if (row && row.configValue) {
    try {
      banners.value = JSON.parse(row.configValue)
    } catch (e) {
      banners.value = []
      ElMessage.warning('现有 mini.banner 配置不是合法 JSON，已按空列表展示')
    }
  } else {
    banners.value = []
  }
}

function addBanner() {
  banners.value.push({ title: '', sub: '', tag: '平台推荐' })
}

function removeBanner(index) {
  banners.value.splice(index, 1)
}

async function saveBanners() {
  const clean = banners.value
    .filter((b) => (b.title || '').trim())
    .map((b) => ({ title: b.title.trim(), sub: (b.sub || '').trim(), tag: (b.tag || '').trim() }))
  if (!clean.length) {
    ElMessage.warning('至少保留一屏有效内容')
    return
  }
  await saveConfig({
    key: bannerKey.value,
    value: JSON.stringify(clean),
    updatedBy: store.user?.userId
  })
  ElMessage.success('轮播配置已保存，小程序下拉刷新即可看到')
  await Promise.all([loadBanners(), loadHome()])
}

/** 逐条链路调用小程序接口，验证「管理端配置 → 小程序展示」是否打通 */
async function runHealth() {
  loading.value = true
  const rows = []
  try {
    const h = await miniHome({ bannerLimit: 6 })
    home.value = h
    rows.push({
      name: '首页聚合数据（轮播 / 公告 / 官方路线 / 景区 / 打卡点）',
      api: 'GET /mini/home',
      ok: true,
      detail: `轮播 ${(h.banners || []).length} · 公告 ${(h.notices || []).length} · 官方路线 ${(h.officialRoutes || []).length} · 景区 ${(h.hotSpots || []).length}`
    })
  } catch (e) {
    rows.push({ name: '首页聚合数据', api: 'GET /mini/home', ok: false, detail: e.message })
  }
  try {
    const list = await miniOfficialRoutes()
    rows.push({
      name: '官方推荐路线（管理端标记 → 小程序展示）',
      api: 'GET /mini/official-routes',
      ok: true,
      detail: `共 ${(list || []).length} 条，小程序首页与路线页均可见`
    })
  } catch (e) {
    rows.push({ name: '官方推荐路线', api: 'GET /mini/official-routes', ok: false, detail: e.message })
  }
  try {
    const spots = (home.value.hotSpots || [])
    const spotId = spots.length ? spots[0].id : 1
    const d = await miniSpotDetail(spotId)
    rows.push({
      name: '景区详情与实时客流（硬件上报 → 小程序提示）',
      api: `GET /mini/spot/${spotId}`,
      ok: true,
      detail: `${d.spot?.spotName || ''} 当前在园 ${d.currentCount} 人 · 承载率 ${d.capacityRate}% · 景点 ${(d.attractions || []).length} 个`
    })
  } catch (e) {
    rows.push({ name: '景区详情', api: 'GET /mini/spot/{id}', ok: false, detail: e.message })
  }
  try {
    const pack = await miniOfflinePackage({})
    rows.push({
      name: '离线包（山区弱网缓存）',
      api: 'GET /mini/offline-package',
      ok: true,
      detail: `景区 ${(pack.spots || []).length} · 官方路线 ${(pack.officialRoutes || []).length} · 商品 ${(pack.products || []).length}`
    })
  } catch (e) {
    rows.push({ name: '离线包', api: 'GET /mini/offline-package', ok: false, detail: e.message })
  }
  health.value = rows
  loading.value = false
}

async function loadRoutes() {
  try {
    const page = await pageRoutes({ keyword: routeKeyword.value || undefined, page: routePage.value, size: routeSize.value })
    routes.value = page.records || []
    routeTotal.value = page.total || 0
  } catch (e) {
    routes.value = []
    routeTotal.value = 0
  }
}

function onRoutePage(p) {
  routePage.value = p
  loadRoutes()
}

async function toggleRecommend(row) {
  const next = row.isRecommended !== 1
  await recommendRoute(row.routeNo, { recommended: next })
  ElMessage.success(next ? '已推荐到小程序首页' : '已取消推荐')
  await Promise.all([loadRoutes(), loadHome()])
}

async function loadProducts() {
  try {
    const page = await pageProducts({ page: productPage.value, size: productSize.value })
    products.value = page.records || []
    productTotal.value = page.total || 0
  } catch (e) {
    products.value = []
    productTotal.value = 0
  }
}

function onProductPage(p) {
  productPage.value = p
  loadProducts()
}

function onTabChange(name) {
  if (name === 'route') loadRoutes()
  if (name === 'product') loadProducts()
  if (name === 'health' && !health.value.length) runHealth()
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([loadBanners(), loadHome()])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; }
.mb12 { margin-bottom: 12px; }
.mt12 { margin-top: 12px; }
.hint { font-size: 12px; color: #7b949b; margin-left: 10px; }
.muted { color: #7b949b; }
.popup-preview { border: 1px dashed #d5e5e1; border-radius: 10px; padding: 14px; max-width: 520px; }
.popup-title { font-size: 15px; font-weight: 600; margin-top: 8px; }
.popup-body { font-size: 13px; color: #3a5a63; margin-top: 8px; }
.mini-block { background: #f7faf9; border-radius: 10px; padding: 12px 14px; min-height: 150px; }
.mini-block-title { font-weight: 600; font-size: 13px; margin-bottom: 8px; }
.mini-line { font-size: 12.5px; line-height: 1.9; color: #12303a; }
</style>