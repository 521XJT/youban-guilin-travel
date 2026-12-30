<template>
  <div v-loading="loading">
    <el-alert title="在这里维护的资讯、乡村旅游点位与景点，都会同步到微信小程序游客端。" type="success"
      :closable="false" show-icon class="mb12" />

    <div class="kpi-row">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">资讯 / 公告</div>
        <div class="kpi-value">{{ articleTotal }}</div>
        <div class="kpi-desc">已发布与草稿合计</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">乡村旅游点位</div>
        <div class="kpi-value">{{ rural.length }}</div>
        <div class="kpi-desc">对接农户 {{ ruralFarmers }} 户</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">景点</div>
        <div class="kpi-value">{{ attractions.length }}</div>
        <div class="kpi-desc">智能路线规划的候选点位</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">覆盖景区</div>
        <div class="kpi-value">{{ spots.length }}</div>
        <div class="kpi-desc">景点归属的景区数量</div>
      </el-card>
    </div>

    <el-tabs v-model="tab" @tab-change="onTabChange">
      <!-- ============ 旅游资讯 / 景区公告 ============ -->
      <el-tab-pane label="资讯与公告" name="article">
        <el-card shadow="never" style="margin-bottom: 16px">
          <template #header><b>本页资讯阅读量</b>（按阅读量排序前 8 条）</template>
          <SimpleChart v-if="articleChart.labels.length" type="bar" :labels="articleChart.labels" :values="articleChart.values" color="#2b7ea8" />
          <el-empty v-else description="暂无资讯" :image-size="60" />
        </el-card>
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>旅游资讯 · 景区公告 · 出行提示</span>
              <div>
                <el-select v-model="articleQuery.category" size="small" placeholder="全部分类" clearable style="width:140px"
                  @change="loadArticles">
                  <el-option v-for="(c, i) in CATEGORY" :key="i" :label="c" :value="i" />
                </el-select>
                <el-button size="small" type="primary" class="ml8" @click="openArticle()">新增资讯</el-button>
              </div>
            </div>
          </template>
          <el-table :data="articles" size="small" border>
            <el-table-column prop="title" label="标题" min-width="220" />
            <el-table-column label="分类" width="110">
              <template #default="{ row }">{{ CATEGORY[row.category] }}</template>
            </el-table-column>
            <el-table-column label="置顶（小程序弹窗）" width="150">
              <template #default="{ row }">
                <el-tag size="small" :type="row.isTop === 1 ? 'warning' : 'info'">
                  {{ row.isTop === 1 ? '已置顶' : '普通' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="viewCount" label="阅读量" width="90" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.publishStatus === 1 ? 'success' : 'warning'">
                  {{ row.publishStatus === 1 ? '已发布' : '未发布' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="280" fixed="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="openArticle(row)">编辑</el-button>
                <el-button size="small" link @click="publish(row)">{{ row.publishStatus === 1 ? '下架' : '发布' }}</el-button>
                <el-button size="small" link @click="toggleTop(row)">{{ row.isTop === 1 ? '取消置顶' : '置顶' }}</el-button>
                <el-button size="small" link type="danger" @click="removeArticle(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination class="mt12" small layout="total, prev, pager, next" :total="articleTotal"
            :page-size="articleQuery.size" :current-page="articleQuery.page" @current-change="onArticlePage" />
        </el-card>
      </el-tab-pane>

      <!-- ============ 乡村旅游资源 ============ -->
      <el-tab-pane label="乡村旅游资源" name="rural">
        <el-card shadow="never" style="margin-bottom: 16px">
          <template #header><b>乡村点位类型分布</b>（个）</template>
          <SimpleChart v-if="ruralChart.labels.length" type="pie" :labels="ruralChart.labels" :values="ruralChart.values" />
          <el-empty v-else description="暂无乡村点位" :image-size="60" />
        </el-card>
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>乡村点位（小程序「助农」→ 乡村旅游专区）</span>
              <el-button size="small" type="primary" @click="openRural()">新增乡村点位</el-button>
            </div>
          </template>
          <el-table :data="rural" size="small" border>
            <el-table-column prop="resourceName" label="乡村点位" min-width="180" />
            <el-table-column prop="county" label="所属县" width="130" />
            <el-table-column prop="village" label="村" width="120" />
            <el-table-column label="类型" width="120">
              <template #default="{ row }">{{ RURAL_TYPE[row.resourceType] }}</template>
            </el-table-column>
            <el-table-column prop="farmerCount" label="对接农户" width="100" />
            <el-table-column prop="priceFrom" label="起步价" width="100" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '上架' : '下架' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100" fixed="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="openRural(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <!-- ============ 景点管理 ============ -->
      <el-tab-pane label="景点管理" name="attraction">
        <el-card shadow="never" style="margin-bottom: 16px">
          <template #header><b>景点类型分布</b>（个，按当前筛选）</template>
          <SimpleChart v-if="attrChart.labels.length" type="bar" :labels="attrChart.labels" :values="attrChart.values" color="#0d7f74" />
          <el-empty v-else description="暂无景点" :image-size="60" />
        </el-card>
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>景点（小程序景区详情与智能路线规划的候选点位）</span>
              <div>
                <el-select v-model="attractionQuery.spotId" size="small" placeholder="全部景区" clearable style="width:180px"
                  @change="loadAttractions">
                  <el-option v-for="s in spots" :key="s.id" :label="s.spotName" :value="s.id" />
                </el-select>
                <el-button size="small" type="primary" class="ml8" @click="openAttraction()">新增景点</el-button>
              </div>
            </div>
          </template>
          <el-table :data="attractions" size="small" border>
            <el-table-column prop="attrName" label="景点" min-width="160" />
            <el-table-column label="所属景区" width="160">
              <template #default="{ row }">{{ spotName(row.spotId) }}</template>
            </el-table-column>
            <el-table-column label="类型" width="110">
              <template #default="{ row }">{{ ATTR_TYPE[row.attrType] }}</template>
            </el-table-column>
            <el-table-column prop="regionName" label="区域" width="110" />
            <el-table-column label="票价" width="90">
              <template #default="{ row }">￥{{ row.ticketPrice }}</template>
            </el-table-column>
            <el-table-column label="建议时长" width="100">
              <template #default="{ row }">{{ row.suggestMinutes }} 分钟</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '上架' : '下架' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="openAttraction(row)">编辑</el-button>
                <el-button size="small" link @click="toggleAttraction(row)">{{ row.status === 1 ? '下架' : '上架' }}</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <!-- ============ 资讯编辑弹窗 ============ -->
    <el-dialog v-model="articleDialog" :title="articleForm.id ? '编辑资讯' : '新增资讯'" width="620px">
      <el-form :model="articleForm" label-width="90px" size="small">
        <el-form-item label="标题" required>
          <el-input v-model="articleForm.title" placeholder="例如：遇龙河景区 10 月限流公告" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="articleForm.category" style="width:200px">
            <el-option v-for="(c, i) in CATEGORY" :key="i" :label="c" :value="i" />
          </el-select>
        </el-form-item>
        <el-form-item label="摘要">
          <el-input v-model="articleForm.summary" placeholder="一句话摘要，小程序列表直接展示" />
        </el-form-item>
        <el-form-item label="正文">
          <el-input v-model="articleForm.content" type="textarea" :rows="6" placeholder="公告 / 资讯正文，小程序公告详情页展示" />
        </el-form-item>
        <el-form-item label="置顶">
          <el-switch v-model="articleForm.top" />
          <span class="hint">置顶后该公告会作为小程序首页弹窗推送</span>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="articleForm.publishStatus">
            <el-radio :value="1">立即发布</el-radio>
            <el-radio :value="0">存为草稿</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="articleDialog = false">取消</el-button>
        <el-button type="primary" @click="submitArticle">保存</el-button>
      </template>
    </el-dialog>

    <!-- ============ 乡村点位编辑弹窗 ============ -->
    <el-dialog v-model="ruralDialog" :title="ruralForm.id ? '编辑乡村点位' : '新增乡村点位'" width="620px">
      <el-form :model="ruralForm" label-width="100px" size="small">
        <el-form-item label="点位名称" required>
          <el-input v-model="ruralForm.resourceName" placeholder="例如：遇龙河竹筏农事体验园" />
        </el-form-item>
        <el-form-item label="所属县">
          <el-input v-model="ruralForm.county" placeholder="阳朔县" />
        </el-form-item>
        <el-form-item label="乡镇 / 村">
          <el-input v-model="ruralForm.town" placeholder="白沙镇" style="width:200px" />
          <el-input v-model="ruralForm.village" placeholder="旧县村" style="width:200px;margin-left:8px" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="ruralForm.resourceType" style="width:200px">
            <el-option v-for="(t, i) in RURAL_TYPE" :key="i" :label="t" :value="i" />
          </el-select>
        </el-form-item>
        <el-form-item label="对接农户数">
          <el-input-number v-model="ruralForm.farmerCount" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="起步价">
          <el-input-number v-model="ruralForm.priceFrom" :min="0" :max="99999" />
        </el-form-item>
        <el-form-item label="最佳季节">
          <el-input v-model="ruralForm.bestSeason" placeholder="例如：9-11 月" />
        </el-form-item>
        <el-form-item label="点位介绍">
          <el-input v-model="ruralForm.intro" type="textarea" :rows="4" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="ruralForm.status">
            <el-radio :value="1">上架</el-radio>
            <el-radio :value="0">下架</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruralDialog = false">取消</el-button>
        <el-button type="primary" @click="submitRural">保存</el-button>
      </template>
    </el-dialog>

    <!-- ============ 景点编辑弹窗 ============ -->
    <el-dialog v-model="attractionDialog" :title="attractionForm.id ? '编辑景点' : '新增景点'" width="660px">
      <el-form :model="attractionForm" label-width="100px" size="small">
        <el-form-item label="所属景区" required>
          <el-select v-model="attractionForm.spotId" style="width:220px">
            <el-option v-for="s in spots" :key="s.id" :label="s.spotName" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="景点名称" required>
          <el-input v-model="attractionForm.attrName" placeholder="例如：月亮山观景台" />
        </el-form-item>
        <el-form-item label="景点类型">
          <el-select v-model="attractionForm.attrType" style="width:200px">
            <el-option v-for="(t, i) in ATTR_TYPE" :key="i" :label="t" :value="i" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属区域">
          <el-input v-model="attractionForm.regionName" placeholder="阳朔县" />
        </el-form-item>
        <el-form-item label="门票价格">
          <el-input-number v-model="attractionForm.ticketPrice" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="建议时长">
          <el-input-number v-model="attractionForm.suggestMinutes" :min="15" :max="600" :step="15" />
          <span class="hint">分钟，参与路线规划的时间预算</span>
        </el-form-item>
        <el-form-item label="最佳时段">
          <el-input v-model="attractionForm.bestTimeDesc" placeholder="例如：日出后 1 小时 / 16:00 后" />
        </el-form-item>
        <el-form-item label="景点介绍">
          <el-input v-model="attractionForm.intro" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="标签">
          <el-input v-model="attractionForm.tags" placeholder='JSON 数组，如 ["摄影","亲子"]' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="attractionDialog = false">取消</el-button>
        <el-button type="primary" @click="submitAttraction">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SimpleChart from '../components/SimpleChart.vue'
import {
  pageArticles, publishArticle, createArticle, updateArticle, topArticle, deleteArticle,
  listRural, saveRural, listAttractions, createAttraction, updateAttraction, changeAttractionStatus,
  pageSpots
} from '../api'

const CATEGORY = ['', '景区公告', '客流提示', '乡村文旅', '出行提示', '活动推广']
const RURAL_TYPE = ['', '农事体验', '非遗手作', '乡村民宿', '采摘园', '农产品基地']
const ATTR_TYPE = ['', '自然景观', '人文古迹', '体验项目', '餐饮', '住宿', '观景机位']

const tab = ref('article')
const loading = ref(false)

const articles = ref([])
const articleTotal = ref(0)
const articleQuery = reactive({ category: null, page: 1, size: 10 })
const articleDialog = ref(false)
const articleForm = reactive({ id: null, title: '', category: 1, summary: '', content: '', top: false, publishStatus: 1 })

const rural = ref([])
const ruralDialog = ref(false)
const ruralForm = reactive({ id: null, resourceName: '', county: '', town: '', village: '', resourceType: 1, farmerCount: 0, priceFrom: 0, bestSeason: '', intro: '', status: 1 })

const spots = ref([])
const attractions = ref([])
const attractionQuery = reactive({ spotId: null })
const attractionDialog = ref(false)
const attractionForm = reactive({ id: null, spotId: null, attrName: '', attrType: 1, regionName: '', ticketPrice: 0, suggestMinutes: 90, bestTimeDesc: '', intro: '', tags: '' })

const spotName = (id) => (spots.value.find((s) => s.id === id) || {}).spotName || '—'

const ruralFarmers = computed(() => rural.value.reduce((a, r) => a + (r.farmerCount || 0), 0))
const articleChart = computed(() => {
  const list = [...articles.value].sort((a, b) => (b.viewCount || 0) - (a.viewCount || 0)).slice(0, 8)
  return {
    labels: list.map((a) => (a.title.length > 10 ? a.title.slice(0, 10) + '…' : a.title)),
    values: list.map((a) => a.viewCount || 0)
  }
})
const ruralChart = computed(() => {
  const map = {}
  rural.value.forEach((r) => { const k = RURAL_TYPE[r.resourceType] || '其他'; map[k] = (map[k] || 0) + 1 })
  return { labels: Object.keys(map), values: Object.values(map) }
})
const attrChart = computed(() => {
  const map = {}
  attractions.value.forEach((a) => { const k = ATTR_TYPE[a.attrType] || '其他'; map[k] = (map[k] || 0) + 1 })
  return { labels: Object.keys(map), values: Object.values(map) }
})

async function loadArticles() {
  const page = await pageArticles({ category: articleQuery.category || undefined, page: articleQuery.page, size: articleQuery.size })
  articles.value = page.records || []
  articleTotal.value = page.total || 0
}

function onArticlePage(p) {
  articleQuery.page = p
  loadArticles()
}

function openArticle(row) {
  if (row) {
    Object.assign(articleForm, {
      id: row.id, title: row.title, category: row.category, summary: row.summary || '',
      content: row.content || '', top: row.isTop === 1, publishStatus: row.publishStatus
    })
  } else {
    Object.assign(articleForm, { id: null, title: '', category: 1, summary: '', content: '', top: false, publishStatus: 1 })
  }
  articleDialog.value = true
}

async function submitArticle() {
  if (!articleForm.title.trim()) {
    ElMessage.warning('请填写标题')
    return
  }
  const payload = {
    title: articleForm.title,
    category: articleForm.category,
    summary: articleForm.summary,
    content: articleForm.content,
    isTop: articleForm.top ? 1 : 0,
    publishStatus: articleForm.publishStatus
  }
  if (articleForm.id) {
    await updateArticle({ ...payload, id: articleForm.id })
  } else {
    await createArticle(payload)
  }
  ElMessage.success('已保存，小程序端同步可见')
  articleDialog.value = false
  loadArticles()
}

async function publish(row) {
  const status = row.publishStatus === 1 ? 2 : 1
  await publishArticle(row.id, { publishStatus: status })
  ElMessage.success(status === 1 ? '资讯已发布' : '资讯已下架')
  loadArticles()
}

async function toggleTop(row) {
  const next = row.isTop !== 1
  await topArticle(row.id, { top: next })
  ElMessage.success(next ? '已置顶，将作为小程序首页弹窗' : '已取消置顶')
  loadArticles()
}

async function removeArticle(row) {
  await ElMessageBox.confirm(`确定删除「${row.title}」吗？`, '删除资讯', { type: 'warning' })
  await deleteArticle(row.id)
  ElMessage.success('已删除')
  loadArticles()
}

async function loadRural() {
  rural.value = await listRural()
}

function openRural(row) {
  if (row) {
    Object.assign(ruralForm, {
      id: row.id, resourceName: row.resourceName, county: row.county || '', town: row.town || '',
      village: row.village || '', resourceType: row.resourceType, farmerCount: row.farmerCount || 0,
      priceFrom: Number(row.priceFrom || 0), bestSeason: row.bestSeason || '', intro: row.intro || '',
      status: row.status === 0 ? 0 : 1
    })
  } else {
    Object.assign(ruralForm, {
      id: null, resourceName: '', county: '', town: '', village: '', resourceType: 1,
      farmerCount: 0, priceFrom: 0, bestSeason: '', intro: '', status: 1
    })
  }
  ruralDialog.value = true
}

async function submitRural() {
  if (!ruralForm.resourceName.trim()) {
    ElMessage.warning('请填写点位名称')
    return
  }
  await saveRural({ ...ruralForm })
  ElMessage.success('乡村点位已保存，小程序助农专区同步可见')
  ruralDialog.value = false
  loadRural()
}

async function loadSpots() {
  const page = await pageSpots({ page: 1, size: 100 })
  spots.value = page.records || []
}

async function loadAttractions() {
  attractions.value = await listAttractions({
    spotId: attractionQuery.spotId || undefined
  })
}

function openAttraction(row) {
  if (row) {
    Object.assign(attractionForm, {
      id: row.id, spotId: row.spotId, attrName: row.attrName, attrType: row.attrType,
      regionName: row.regionName || '', ticketPrice: Number(row.ticketPrice || 0),
      suggestMinutes: row.suggestMinutes || 90, bestTimeDesc: row.bestTimeDesc || '',
      intro: row.intro || '', tags: row.tags || ''
    })
  } else {
    Object.assign(attractionForm, {
      id: null, spotId: attractionQuery.spotId || (spots.value[0] && spots.value[0].id) || null,
      attrName: '', attrType: 1, regionName: '', ticketPrice: 0, suggestMinutes: 90,
      bestTimeDesc: '', intro: '', tags: ''
    })
  }
  attractionDialog.value = true
}

async function submitAttraction() {
  if (!attractionForm.attrName.trim() || !attractionForm.spotId) {
    ElMessage.warning('请填写景点名称并选择所属景区')
    return
  }
  if (attractionForm.id) {
    await updateAttraction({ ...attractionForm })
  } else {
    await createAttraction({ ...attractionForm })
  }
  ElMessage.success('景点已保存，参与小程序路线规划')
  attractionDialog.value = false
  loadAttractions()
}

async function toggleAttraction(row) {
  const status = row.status === 1 ? 0 : 1
  await changeAttractionStatus(row.id, { status })
  ElMessage.success(status === 1 ? '景点已上架' : '景点已下架')
  loadAttractions()
}

function onTabChange(name) {
  if (name === 'rural') loadRural()
  if (name === 'attraction') loadAttractions()
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([loadArticles(), loadRural(), loadSpots().then(loadAttractions)])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.card-head { display: flex; align-items: center; justify-content: space-between; }
.mb12 { margin-bottom: 12px; }
.mt12 { margin-top: 12px; }
.ml8 { margin-left: 8px; }
.hint { font-size: 12px; color: #7b949b; margin-left: 8px; }
</style>