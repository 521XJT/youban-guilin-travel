<template>
  <div v-loading="loading">
    <el-card shadow="never" style="margin-bottom: 16px">
      <div class="toolbar">
        <el-select v-model="query.status" placeholder="处理状态" clearable style="width: 150px" @change="load">
          <el-option label="待处理" :value="0" />
          <el-option label="处理中" :value="1" />
          <el-option label="已回复" :value="2" />
          <el-option label="已关闭" :value="3" />
        </el-select>
        <el-button type="primary" @click="load">查询</el-button>
        <span class="hint">由权限点 <code>feedback:manage</code> 打开；回复会直接写回游客小程序的反馈记录。</span>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table :data="rows" size="small" border>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ FB_TYPE[row.fbType] }}</template>
        </el-table-column>
        <el-table-column prop="content" label="反馈内容" min-width="280" show-overflow-tooltip />
        <el-table-column prop="contact" label="联系方式" width="140" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 0 ? 'warning' : row.status === 2 ? 'success' : 'info'">
              {{ FB_STATUS[row.status] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reply" label="回复" min-width="200" show-overflow-tooltip />
        <el-table-column label="提交时间" width="150">
          <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="openReply(row)">回复</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination layout="total, prev, pager, next" :total="total" :page-size="query.size"
                       v-model:current-page="query.page" @current-change="load" background />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" title="回复用户反馈" width="520px">
      <el-descriptions :column="1" border size="small" style="margin-bottom: 12px">
        <el-descriptions-item label="反馈内容">{{ form.content }}</el-descriptions-item>
        <el-descriptions-item label="联系方式">{{ form.contact || '—' }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="form.reply" type="textarea" :rows="4" placeholder="填写回复内容，将同步到游客小程序" />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReply">发送回复</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { pageFeedback, replyFeedback } from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const dialogVisible = ref(false)
const query = reactive({ status: null, page: 1, size: 10 })
const form = reactive({ id: null, content: '', contact: '', reply: '' })

const FB_TYPE = { 1: '投诉', 2: '建议', 3: '故障', 4: '咨询' }
const FB_STATUS = ['待处理', '处理中', '已回复', '已关闭']
const fmtTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '—')

async function load() {
  loading.value = true
  try {
    const res = await pageFeedback({ status: query.status === null ? undefined : query.status, page: query.page, size: query.size })
    rows.value = res.records || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

function openReply(row) {
  form.id = row.id
  form.content = row.content
  form.contact = row.contact
  form.reply = row.reply || ''
  dialogVisible.value = true
}

async function submitReply() {
  if (!form.reply || !form.reply.trim()) {
    ElMessage.warning('请填写回复内容')
    return
  }
  await replyFeedback(form.id, { reply: form.reply, handlerId: store.user?.userId, status: 2 })
  ElMessage.success('回复已发送')
  dialogVisible.value = false
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.hint { font-size: 12.5px; color: #7b949b; }
.hint code { background: #eef4f3; padding: 1px 5px; border-radius: 4px; }
.pager { display: flex; justify-content: flex-end; margin-top: 12px; }
</style>
