<template>
  <div v-loading="loading">
    <el-tabs v-model="tab">
      <!-- ============ 景区信息 ============ -->
      <el-tab-pane label="景区信息" name="spot">
        <div class="grid-2" style="margin-bottom: 16px">
          <el-card shadow="never">
            <template #header><b>各景区最大承载量</b>（人，遗传算法的人流硬约束）</template>
            <SimpleChart v-if="capChart.labels.length" type="bar" :labels="capChart.labels" :values="capChart.values" color="#2b7ea8" />
            <el-empty v-else description="暂无景区" :image-size="60" />
          </el-card>
          <el-card shadow="never">
            <template #header><b>景区等级分布</b>（个）</template>
            <SimpleChart v-if="levelChart.labels.length" type="pie" :labels="levelChart.labels" :values="levelChart.values" />
            <el-empty v-else description="暂无景区" :image-size="60" />
          </el-card>
        </div>
        <div class="toolbar">
          <el-input v-model="spotQuery.keyword" placeholder="搜索景区名称" clearable style="width: 220px" @change="loadSpots" />
          <el-button type="primary" @click="openSpotDialog()">新增景区</el-button>
          <el-tag type="info" effect="plain">共 {{ spotTotal }} 个景区，承载量用于遗传算法的人流约束</el-tag>
        </div>
        <el-table :data="spots" size="small" border>
          <el-table-column prop="spotCode" label="编码" width="150" />
          <el-table-column prop="spotName" label="景区名称" min-width="150" />
          <el-table-column prop="regionName" label="所在区县" width="140" />
          <el-table-column prop="spotLevel" label="等级" width="80" />
          <el-table-column prop="maxCapacity" label="最大承载" width="100" />
          <el-table-column prop="warnCapacity" label="预警阈值" width="100" />
          <el-table-column prop="terrainDesc" label="地形特征" min-width="180" show-overflow-tooltip />
          <el-table-column label="试点" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.isPilot === 1 ? 'success' : 'info'">{{ row.isPilot === 1 ? '试点' : '—' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '运营中' : '已停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openSpotDialog(row)">编辑</el-button>
              <el-button size="small" type="danger" plain :disabled="row.status !== 1" @click="disable(row)">停用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 景区公告 ============ -->
      <el-tab-pane label="景区公告" name="notice">
        <el-card shadow="never" style="margin-bottom: 16px">
          <template #header><b>公告阅读量排行</b>（TOP 8，小程序端阅读计数）</template>
          <SimpleChart v-if="noticeChart.labels.length" type="bar" :labels="noticeChart.labels" :values="noticeChart.values" color="#0d7f74" />
          <el-empty v-else description="暂无公告" :image-size="60" />
        </el-card>
        <div class="toolbar">
          <el-select v-model="noticeQuery.category" placeholder="公告分类" clearable style="width: 160px" @change="loadNotices">
            <el-option v-for="c in NOTICE_CATEGORIES" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
          <el-button type="primary" @click="openNoticeDialog()">发布公告</el-button>
          <el-tag type="info" effect="plain">公告会同步展示在小程序游客端</el-tag>
        </div>
        <el-table :data="notices" size="small" border>
          <el-table-column prop="title" label="标题" min-width="220" />
          <el-table-column label="分类" width="120">
            <template #default="{ row }">{{ categoryName(row.category) }}</template>
          </el-table-column>
          <el-table-column label="发布时间" width="170">
            <template #default="{ row }">{{ fmtTime(row.publishedAt) }}</template>
          </el-table-column>
          <el-table-column prop="viewCount" label="阅读量" width="90" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.publishStatus === 1 ? 'success' : 'warning'">
                {{ row.publishStatus === 1 ? '已发布' : '草稿' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="danger" plain @click="removeNotice(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 游览路线 ============ -->
      <el-tab-pane label="游览路线" name="route">
        <el-card shadow="never" style="margin-bottom: 16px">
          <template #header><b>路线来源分布</b>（算法生成 vs 官方推荐）</template>
          <SimpleChart v-if="routeChart.labels.length" type="pie" :labels="routeChart.labels" :values="routeChart.values" />
          <el-empty v-else description="暂无路线" :image-size="60" />
        </el-card>
        <div class="toolbar">
          <el-input v-model="routeQuery.keyword" placeholder="搜索路线名称" clearable style="width: 220px" @change="loadRoutes" />
          <el-select v-model="routeQuery.source" placeholder="来源" clearable style="width: 150px" @change="loadRoutes">
            <el-option label="游客算法生成" :value="1" />
            <el-option label="官方推荐线路" :value="2" />
          </el-select>
          <el-button type="primary" @click="officialDialog = true">录入官方线路</el-button>
          <el-tag type="info" effect="plain">标记推荐的线路会出现在小程序首页</el-tag>
        </div>
        <el-table :data="routes" size="small" border>
          <el-table-column prop="routeNo" label="路线编号" width="180" />
          <el-table-column prop="routeName" label="路线名称" min-width="220" />
          <el-table-column label="来源" width="130">
            <template #default="{ row }">
              <el-tag size="small" :type="row.source === 2 ? 'warning' : 'info'">
                {{ row.source === 2 ? '官方线路' : '游客生成' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="totalHours" label="时长(h)" width="90" />
          <el-table-column prop="totalCost" label="人均(元)" width="100" />
          <el-table-column prop="matchScore" label="匹配度" width="90" />
          <el-table-column label="首页推荐" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.isRecommended === 1 ? 'success' : 'info'">
                {{ row.isRecommended === 1 ? '已推荐' : '未推荐' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button size="small" :type="row.isRecommended === 1 ? 'warning' : 'primary'" plain
                         @click="toggleRecommend(row)">
                {{ row.isRecommended === 1 ? '取消推荐' : '推荐' }}
              </el-button>
              <el-button size="small" type="danger" plain @click="removeRoute(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 景区编辑对话框 -->
    <el-dialog v-model="spotDialog" :title="spotForm.id ? '编辑景区' : '新增景区'" width="640px">
      <el-form :model="spotForm" label-width="110px">
        <el-form-item label="景区名称" required><el-input v-model="spotForm.spotName" /></el-form-item>
        <el-form-item label="所在区县"><el-input v-model="spotForm.regionName" placeholder="如 阳朔县" /></el-form-item>
        <el-form-item label="景区等级">
          <el-select v-model="spotForm.spotLevel" style="width: 160px">
            <el-option v-for="l in ['5A', '4A', '3A', '2A']" :key="l" :label="l" :value="l" />
          </el-select>
        </el-form-item>
        <el-form-item label="最大承载量"><el-input-number v-model="spotForm.maxCapacity" :min="0" :step="500" /></el-form-item>
        <el-form-item label="预警阈值">
          <el-input-number v-model="spotForm.warnCapacity" :min="0" :step="500" />
          <span class="hint">建议设置为承载量的 85%</span>
        </el-form-item>
        <el-form-item label="地形特征"><el-input v-model="spotForm.terrainDesc" placeholder="如 台阶山路，累计爬升 620m" /></el-form-item>
        <el-form-item label="是否试点"><el-switch v-model="spotForm.isPilot" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="spotForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="spotDialog = false">取消</el-button>
        <el-button type="primary" @click="saveSpot">保存</el-button>
      </template>
    </el-dialog>

    <!-- 公告对话框 -->
    <el-dialog v-model="noticeDialog" title="发布景区公告" width="640px">
      <el-form :model="noticeForm" label-width="90px">
        <el-form-item label="标题" required><el-input v-model="noticeForm.title" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="noticeForm.category" style="width: 200px">
            <el-option v-for="c in NOTICE_CATEGORIES" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="摘要"><el-input v-model="noticeForm.summary" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="noticeDialog = false">取消</el-button>
        <el-button type="primary" @click="saveNotice">发布</el-button>
      </template>
    </el-dialog>

    <!-- 官方线路对话框 -->
    <el-dialog v-model="officialDialog" title="录入官方推荐线路" width="560px">
      <el-form :model="officialForm" label-width="110px">
        <el-form-item label="路线名称" required><el-input v-model="officialForm.routeName" placeholder="如 漓江山水精华一日线" /></el-form-item>
        <el-form-item label="行程天数"><el-input-number v-model="officialForm.dayCount" :min="0.5" :step="0.5" /></el-form-item>
        <el-form-item label="预算参考"><el-input-number v-model="officialForm.budget" :min="0" :step="50" /></el-form-item>
        <el-form-item label="预计耗时(h)"><el-input-number v-model="officialForm.totalHours" :min="1" :step="0.5" /></el-form-item>
        <el-form-item label="人均费用"><el-input-number v-model="officialForm.totalCost" :min="0" :step="50" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="officialDialog = false">取消</el-button>
        <el-button type="primary" @click="saveOfficial">保存并推荐</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SimpleChart from '../components/SimpleChart.vue'
import {
  pageSpots, createSpot, updateSpot, disableSpot,
  pageNotices, saveNotice as saveNoticeApi, deleteNotice,
  pageRoutes, createOfficialRoute, recommendRoute, deleteRoute
} from '../api'

const NOTICE_CATEGORIES = [
  { value: 1, label: '景区公告' }, { value: 2, label: '客流提示' },
  { value: 3, label: '乡村文旅' }, { value: 4, label: '出行提示' }, { value: 5, label: '活动推广' }
]

const tab = ref('spot')
const loading = ref(false)
const spots = ref([])
const spotTotal = ref(0)
const notices = ref([])
const routes = ref([])
const spotQuery = reactive({ keyword: '', page: 1, size: 50 })
const noticeQuery = reactive({ category: null, page: 1, size: 50 })
const routeQuery = reactive({ keyword: '', source: null, page: 1, size: 50 })

const spotDialog = ref(false)
const noticeDialog = ref(false)
const officialDialog = ref(false)
const spotForm = reactive({})
const noticeForm = reactive({ category: 1 })
const officialForm = reactive({ routeName: '', dayCount: 1, budget: 500, totalHours: 7.5, totalCost: 400 })

/** 图表：承载量、等级分布、公告阅读量、路线来源 */
const capChart = computed(() => {
  const list = [...spots.value].sort((a, b) => (b.maxCapacity || 0) - (a.maxCapacity || 0))
  return { labels: list.map((s) => s.spotName), values: list.map((s) => s.maxCapacity || 0) }
})
const levelChart = computed(() => {
  const map = {}
  spots.value.forEach((s) => { const k = s.spotLevel || '未评级'; map[k] = (map[k] || 0) + 1 })
  return { labels: Object.keys(map), values: Object.values(map) }
})
const noticeChart = computed(() => {
  const list = [...notices.value].sort((a, b) => (b.viewCount || 0) - (a.viewCount || 0)).slice(0, 8)
  return { labels: list.map((n) => (n.title.length > 10 ? n.title.slice(0, 10) + '…' : n.title)), values: list.map((n) => n.viewCount || 0) }
})
const routeChart = computed(() => {
  const g = { '算法生成': 0, '官方推荐': 0 }
  routes.value.forEach((r) => { if (r.source === 1) g['算法生成'] += 1; else if (r.source === 2) g['官方推荐'] += 1 })
  return { labels: Object.keys(g), values: Object.values(g) }
})

const categoryName = (c) => (NOTICE_CATEGORIES.find((x) => x.value === c) || {}).label || '其他'
const fmtTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '—')

async function loadSpots() {
  const page = await pageSpots({ ...spotQuery })
  spots.value = page.records || []
  spotTotal.value = page.total
}
async function loadNotices() {
  const page = await pageNotices({ ...noticeQuery })
  notices.value = page.records || []
}
async function loadRoutes() {
  const page = await pageRoutes({ ...routeQuery })
  routes.value = page.records || []
}

function openSpotDialog(row) {
  Object.keys(spotForm).forEach((k) => delete spotForm[k])
  Object.assign(spotForm, row ? { ...row } : { status: 1, isPilot: 0, maxCapacity: 10000, warnCapacity: 8500 })
  spotDialog.value = true
}

async function saveSpot() {
  if (!spotForm.spotName) {
    ElMessage.warning('请填写景区名称')
    return
  }
  if (spotForm.id) {
    await updateSpot({ ...spotForm })
    ElMessage.success('景区信息已更新')
  } else {
    await createSpot({ ...spotForm })
    ElMessage.success('景区已新增')
  }
  spotDialog.value = false
  loadSpots()
}

async function disable(row) {
  await ElMessageBox.confirm(`确定停用「${row.spotName}」吗？停用后小程序不再展示该景区。`, '停用景区', { type: 'warning' })
  await disableSpot(row.id)
  ElMessage.success('景区已停用')
  loadSpots()
}

function openNoticeDialog() {
  Object.keys(noticeForm).forEach((k) => delete noticeForm[k])
  Object.assign(noticeForm, { category: 1, publishStatus: 1 })
  noticeDialog.value = true
}

async function saveNotice() {
  if (!noticeForm.title) {
    ElMessage.warning('请填写公告标题')
    return
  }
  await saveNoticeApi({ ...noticeForm, publishStatus: 1 })
  ElMessage.success('公告已发布')
  noticeDialog.value = false
  loadNotices()
}

async function removeNotice(row) {
  await ElMessageBox.confirm(`确定删除公告「${row.title}」吗？`, '删除公告', { type: 'warning' })
  await deleteNotice(row.id)
  ElMessage.success('公告已删除')
  loadNotices()
}

async function toggleRecommend(row) {
  const next = row.isRecommended !== 1
  await recommendRoute(row.routeNo, { recommended: next })
  ElMessage.success(next ? '已推荐到小程序首页' : '已取消推荐')
  loadRoutes()
}

async function removeRoute(row) {
  await ElMessageBox.confirm(`确定删除路线「${row.routeName}」吗？`, '删除路线', { type: 'warning' })
  await deleteRoute(row.routeNo)
  ElMessage.success('路线已删除')
  loadRoutes()
}

async function saveOfficial() {
  if (!officialForm.routeName) {
    ElMessage.warning('请填写路线名称')
    return
  }
  await createOfficialRoute({ ...officialForm })
  ElMessage.success('官方线路已录入并推荐到首页')
  officialDialog.value = false
  loadRoutes()
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([loadSpots(), loadNotices(), loadRoutes()])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.hint { margin-left: 10px; font-size: 12px; color: #7b949b; }
</style>