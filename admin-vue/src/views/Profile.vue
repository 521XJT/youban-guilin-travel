<template>
  <div v-loading="loading">
    <div class="kpi-row">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">覆盖游客数</div>
        <div class="kpi-value">{{ d.visitorCount || 0 }}</div>
        <div class="kpi-desc">画像表按周期滚动更新</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">平均停留时长</div>
        <div class="kpi-value">{{ d.avgStayDays || 0 }} <small style="font-size:13px;color:#7b949b">天</small></div>
        <div class="kpi-desc">乡村旅游带动停留延长</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">人均消费</div>
        <div class="kpi-value">¥{{ d.avgAmount || 0 }}</div>
        <div class="kpi-desc">含吃住行游购娱</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">助农消费合计</div>
        <div class="kpi-value">¥{{ d.ruralAmount || 0 }}</div>
        <div class="kpi-desc">农户直供商品与体验项目</div>
      </el-card>
    </div>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header><b>游客来源地</b>（占比 %）</template>
        <div v-for="s in d.sources || []" :key="s.label" style="margin-bottom: 12px">
          <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 4px">
            <span>{{ s.label }}</span><b>{{ s.percent }}%</b>
          </div>
          <el-progress :percentage="s.percent" :show-text="false" />
        </div>
        <el-empty v-if="!(d.sources || []).length" description="暂无数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>人群标签分布</b></template>
        <div v-for="s in d.personas || []" :key="s.label" style="margin-bottom: 12px">
          <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 4px">
            <span>{{ s.label }}</span><b>{{ s.percent }}%</b>
          </div>
          <el-progress :percentage="s.percent" color="#2b7ea8" :show-text="false" />
        </div>
        <el-empty v-if="!(d.personas || []).length" description="暂无数据" :image-size="60" />
      </el-card>
    </div>

    <div class="grid-2" style="margin-top: 16px">
      <el-card shadow="never">
        <template #header><b>年龄结构</b></template>
        <div v-for="s in d.ages || []" :key="s.label" style="margin-bottom: 12px">
          <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 4px">
            <span>{{ s.label }}</span><b>{{ s.percent }}%</b>
          </div>
          <el-progress :percentage="s.percent" color="#c98b28" :show-text="false" />
        </div>
        <el-empty v-if="!(d.ages || []).length" description="暂无数据" :image-size="60" />
      </el-card>
      <el-card shadow="never">
        <template #header><b>画像标签</b></template>
        <el-tag v-for="t in d.tags || []" :key="t" style="margin: 0 8px 8px 0" effect="plain">{{ t }}</el-tag>
        <el-alert type="info" :closable="false" show-icon style="margin-top: 12px"
                  title="画像数据仅展示聚合结果，不含个人身份信息" />
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { profileOverview } from '../api'

const d = ref({})
const loading = ref(false)

onMounted(async () => {
  loading.value = true
  try {
    d.value = await profileOverview()
  } finally {
    loading.value = false
  }
})
</script>