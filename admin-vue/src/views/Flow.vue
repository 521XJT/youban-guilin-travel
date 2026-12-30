<template>
  <div v-loading="loading">
    <div class="kpi-row">
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">当前在园人数</div>
        <div class="kpi-value">{{ rt.currentCount?.toLocaleString() || 0 }}</div>
        <div class="kpi-desc">最大承载 {{ rt.maxCapacity?.toLocaleString() }} 人 · {{ rt.spotName }}</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">今日累计入园</div>
        <div class="kpi-value">{{ rt.todayTotal?.toLocaleString() || 0 }}</div>
        <div class="kpi-desc">来自小时统计表聚合</div>
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">景区承载率</div>
        <div class="kpi-value">{{ rt.capacityRate || 0 }}%</div>
        <el-progress :percentage="Math.min(100, rt.capacityRate || 0)" :status="rt.capacityRate >= 85 ? 'exception' : 'success'" :show-text="false" style="margin-top: 8px" />
      </el-card>
      <el-card class="kpi-card" shadow="never">
        <div class="kpi-label">实时预警等级</div>
        <div class="kpi-value" style="font-size: 20px">{{ rt.warnLevel }}</div>
        <div class="kpi-desc">设备在线 {{ rt.deviceOnline }}/{{ rt.deviceTotal }} 台 · 待补传 {{ rt.pendingSync }} 条</div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-bottom: 16px">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center">
          <b>
            实时客流趋势（今日 vs 对比日{{ trend.compareDate ? `（${trend.compareDate}）` : '' }}）
            <span v-if="!trend.compare?.length && trend.today?.length" style="color: #e6a23c">
              ⚠ 对比日无统计数据，可点「重算客流统计」或换用最新演示数据
            </span>
          </b>
          <div>
            <el-button size="small" @click="load">刷新</el-button>
            <el-button size="small" type="primary" @click="rebuild">重算客流统计</el-button>
          </div>
        </div>
      </template>
      <div v-for="h in trend.today || []" :key="h.statHour" style="margin-bottom: 8px">
        <div style="display: flex; justify-content: space-between; font-size: 12.5px; margin-bottom: 3px">
          <span>{{ h.statHour }}:00</span>
          <span>今日 {{ h.currentCount }} 人 / {{ compareText(h.statHour) }}</span>
        </div>
        <el-progress :percentage="Math.min(100, Math.round(h.currentCount / Math.max(1, rt.maxCapacity) * 100))" :show-text="false" />
      </div>
      <el-empty v-if="!(trend.today || []).length" description="当日暂无客流统计" :image-size="60" />
    </el-card>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header><b>客流热力分布</b>（摄像头 + 定位基站融合计算）</template>
        <el-table :data="heat" size="small" max-height="360">
          <el-table-column prop="zoneName" label="点位" />
          <el-table-column prop="peopleCount" label="在园人数" width="110" />
          <el-table-column label="密度" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="['', 'success', 'info', 'warning', 'danger'][row.densityLevel]">
                {{ ['', '宽松', '适中', '偏高', '拥挤'][row.densityLevel] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="heatScore" label="热力值" width="90" />
        </el-table>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div style="display: flex; justify-content: space-between">
            <b>硬件设备状态</b><el-tag size="small">在线 {{ dev.online }} / {{ dev.total }}</el-tag>
          </div>
        </template>
        <el-table :data="dev.devices || []" size="small" max-height="360">
          <el-table-column prop="deviceName" label="设备" show-overflow-tooltip />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.onlineStatus === 0 ? 'danger' : row.onlineStatus === 2 ? 'warning' : 'success'">
                {{ row.onlineStatus === 0 ? '离线' : row.onlineStatus === 2 ? '弱网缓存' : '在线' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="cachePendingCount" label="待补传" width="90" />
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { trafficRealtime, trafficTrend, trafficHeat, deviceStatus, rebuildStat } from '../api'

const rt = ref({})
const trend = ref({})
const heat = ref([])
const dev = ref({})
const loading = ref(false)
const spotId = 4

function compareCount(hour) {
  const row = (trend.value.compare || []).find((x) => x.statHour === hour)
  return row && row.currentCount != null ? row.currentCount : null
}

// 对比日缺这个时段时如实说明，不要显示成 0（0 会被误读成"那天这个点没人"）
function compareText(hour) {
  const value = compareCount(hour)
  if (value === null) {
    return trend.value.compareDate ? `对比日（${trend.value.compareDate}）无该时段数据` : '对比日暂无统计数据'
  }
  return trend.value.compareDate ? `对比日 ${trend.value.compareDate} ${value} 人` : `对比日 ${value} 人`
}

async function load() {
  loading.value = true
  try {
    const [a, b, c, d] = await Promise.all([
      trafficRealtime({ spotId }),
      trafficTrend({ spotId }),
      trafficHeat({ spotId }),
      deviceStatus({ spotId })
    ])
    rt.value = a
    trend.value = b
    heat.value = c || []
    dev.value = d
  } finally {
    loading.value = false
  }
}

async function rebuild() {
  const r = await rebuildStat({ spotId })
  ElMessage.success(`重算完成：${r.hourRows} 个小时段，峰值承载率 ${r.peakCapacityRate}%`)
  load()
}

onMounted(load)
</script>
