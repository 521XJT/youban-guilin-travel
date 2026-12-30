<template>
  <div v-loading="loading">
    <el-tabs v-model="tab">
      <!-- ============ 后台账号 ============ -->
      <el-tab-pane label="用户账号管理" name="user">
        <div class="toolbar">
          <el-input v-model="userQuery.keyword" placeholder="搜索账号" clearable style="width: 200px" @change="loadUsers" />
          <el-select v-model="userQuery.userType" placeholder="账号类型" clearable style="width: 160px" @change="loadUsers">
            <el-option label="平台/景区管理员" :value="2" /><el-option label="商户" :value="4" />
            <el-option label="农户" :value="5" /><el-option label="游客" :value="1" />
          </el-select>
          <el-button type="primary" @click="openUserDialog()">新增账号</el-button>
        </div>
        <el-table :data="users" size="small" border>
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="username" label="登录账号" width="180" />
          <el-table-column prop="nickname" label="昵称" width="140" />
          <el-table-column prop="phone" label="手机号" width="150" />
          <el-table-column label="账号类型" width="130">
            <template #default="{ row }">{{ USER_TYPE[row.userType] || '未知' }}</template>
          </el-table-column>
          <el-table-column label="最近登录" width="160">
            <template #default="{ row }">{{ fmtTime(row.lastLoginAt) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '正常' : '已禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="240" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openUserDialog(row)">编辑</el-button>
              <el-button size="small" @click="resetPwd(row)">重置密码</el-button>
              <el-button size="small" :type="row.status === 1 ? 'danger' : 'success'" plain @click="toggle(row)">
                {{ row.status === 1 ? '禁用' : '启用' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 角色权限 ============ -->
      <el-tab-pane label="角色权限分配" name="role">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-card shadow="never">
              <template #header><b>角色</b></template>
              <div v-for="r in roles" :key="r.id" class="role-item" :class="{ active: currentRole && currentRole.id === r.id }"
                   @click="selectRole(r)">
                <div class="role-name">{{ r.roleName }}</div>
                <div class="role-desc">{{ r.description }}</div>
                <div class="role-tags">
                  <el-tag size="small" effect="plain">已分配 {{ r.permissionIds.length }} 项</el-tag>
                  <el-tag size="small" type="success" effect="plain">可见菜单 {{ menuCountOf(r) }} 个</el-tag>
                </div>
              </div>
            </el-card>
          </el-col>
          <el-col :span="16">
            <el-card shadow="never">
              <template #header>
                <div class="row-between">
                  <b>{{ currentRole ? currentRole.roleName + ' · 权限点' : '请选择角色' }}</b>
                  <el-button v-if="currentRole" type="primary" size="small" @click="savePermissions">保存权限</el-button>
                </div>
              </template>
              <el-alert v-if="currentRole" type="info" :closable="false" show-icon style="margin-bottom: 12px"
                        :title="`已勾选 ${checkedPerms.length} 项，登录后可见 ${previewMenus.length} 个菜单`">
                <div class="preview">
                  <span class="preview-label">可见菜单：</span>
                  <el-tag v-for="title in previewMenus" :key="title" size="small" type="success" effect="plain" class="preview-tag">{{ title }}</el-tag>
                  <span v-if="!previewMenus.length" class="hint">无（该角色登录后侧边栏为空）</span>
                </div>
                <div v-if="previewReserved.length" class="preview">
                  <span class="preview-label">预留权限：</span>
                  <el-tag v-for="p in previewReserved" :key="p.permCode" size="small" type="info" effect="plain" class="preview-tag">{{ p.permName }}（当前无界面）</el-tag>
                </div>
              </el-alert>

              <el-checkbox-group v-model="checkedPerms" v-if="currentRole" class="perm-group">
                <el-checkbox v-for="p in permissions" :key="p.id" :value="p.id" class="perm-item">
                  <span class="perm-name">{{ p.permName }}</span>
                  <span class="perm-code">{{ p.permCode }}</span>
                  <el-tag size="small" effect="plain" :type="permTypeTag(p.permCode)">{{ PERMISSION_TYPE_TEXT[permissionType(p.permCode)] }}</el-tag>
                </el-checkbox>
              </el-checkbox-group>
              <el-empty v-else description="从左侧选择角色" :image-size="60" />
              <el-alert type="info" :closable="false" show-icon style="margin-top: 14px"
                        title="保存后立即生效：相关账号刷新页面即可看到新权限（服务端每次请求都会重新读取权限）" />
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>

      <!-- ============ 平台配置 ============ -->
      <el-tab-pane label="平台基础配置" name="config">
        <el-table :data="configs" size="small" border>
          <el-table-column prop="configName" label="配置项" width="200" />
          <el-table-column prop="configKey" label="配置键" width="200" />
          <el-table-column prop="configGroup" label="分组" width="120" />
          <el-table-column label="配置值" min-width="260">
            <template #default="{ row }">
              <el-input v-model="row.configValue" size="small" />
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="说明" width="220" show-overflow-tooltip />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" @click="saveOneConfig(row)">保存</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 登录日志 ============ -->
      <el-tab-pane label="登录日志" name="login">
        <el-table :data="loginLogs" size="small" border>
          <el-table-column prop="loginName" label="登录账号" width="180" />
          <el-table-column label="登录端" width="120">
            <template #default="{ row }">{{ row.loginType === 2 ? '管理后台' : '微信小程序' }}</template>
          </el-table-column>
          <el-table-column prop="loginIp" label="IP" width="160" />
          <el-table-column label="结果" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.loginResult === 1 ? 'success' : 'danger'">
                {{ row.loginResult === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="failReason" label="失败原因" width="180" />
          <el-table-column label="时间" width="170">
            <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 用户反馈 ============ -->
      <el-tab-pane label="用户反馈" name="feedback">
        <el-table :data="feedbacks" size="small" border>
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">{{ ['', '投诉', '建议', '故障', '咨询'][row.fbType] }}</template>
          </el-table-column>
          <el-table-column prop="content" label="反馈内容" min-width="280" show-overflow-tooltip />
          <el-table-column prop="contact" label="联系方式" width="140" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 0 ? 'warning' : row.status === 2 ? 'success' : 'info'">
                {{ ['待处理', '处理中', '已回复', '已关闭'][row.status] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="reply" label="回复" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" @click="openReply(row)">回复</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ============ 消息推送 ============ -->
      <el-tab-pane label="消息推送" name="message">
        <div class="toolbar">
          <el-button type="primary" @click="openMessageDialog">发送消息</el-button>
          <span class="hint">对接微信订阅消息后可推送到游客小程序；当前为演示记录</span>
        </div>
        <el-table :data="messages" size="small" border>
          <el-table-column prop="title" label="标题" min-width="200" />
          <el-table-column prop="content" label="内容" min-width="260" show-overflow-tooltip />
          <el-table-column label="类型" width="110">
            <template #default="{ row }">{{ ['', '景区限流', '助农上新', '系统通知', '订单提醒'][row.msgType] }}</template>
          </el-table-column>
          <el-table-column label="推送对象" width="140">
            <template #default="{ row }">{{ ['', '全部游客', '指定景区游客', '指定用户'][row.targetType] }}</template>
          </el-table-column>
          <el-table-column prop="sentCount" label="触达" width="100" />
          <el-table-column prop="senderName" label="发送人" width="110" />
          <el-table-column label="发送时间" width="160">
            <template #default="{ row }">{{ fmtTime(row.sentAt) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 账号对话框 -->
    <el-dialog v-model="userDialog" :title="userForm.id ? '编辑账号' : '新增账号'" width="520px">
      <el-form :model="userForm" label-width="100px">
        <el-form-item label="登录账号" required><el-input v-model="userForm.username" :disabled="!!userForm.id" /></el-form-item>
        <el-form-item label="昵称"><el-input v-model="userForm.nickname" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="userForm.phone" /></el-form-item>
        <el-form-item label="账号类型">
          <el-select v-model="userForm.userType" style="width: 200px">
            <el-option v-for="(n, i) in USER_TYPE" :key="i" :label="n" :value="i" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!userForm.id" label="初始密码">
          <el-input v-model="userForm.password" placeholder="至少 6 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="userDialog = false">取消</el-button>
        <el-button type="primary" @click="saveUserForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 反馈回复 -->
    <el-dialog v-model="replyDialog" title="回复用户反馈" width="520px">
      <el-form label-width="80px">
        <el-form-item label="反馈内容">{{ replyForm.content }}</el-form-item>
        <el-form-item label="回复内容">
          <el-input v-model="replyForm.reply" type="textarea" :rows="4" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="replyDialog = false">取消</el-button>
        <el-button type="primary" @click="doReply">发送回复</el-button>
      </template>
    </el-dialog>

    <!-- 消息推送 -->
    <el-dialog v-model="messageDialog" title="发送小程序消息" width="560px">
      <el-form :model="messageForm" label-width="100px">
        <el-form-item label="标题" required><el-input v-model="messageForm.title" /></el-form-item>
        <el-form-item label="内容"><el-input v-model="messageForm.content" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="消息类型">
          <el-select v-model="messageForm.msgType" style="width: 200px">
            <el-option label="景区限流" :value="1" /><el-option label="助农上新" :value="2" />
            <el-option label="系统通知" :value="3" /><el-option label="订单提醒" :value="4" />
          </el-select>
        </el-form-item>
        <el-form-item label="推送对象">
          <el-select v-model="messageForm.targetType" style="width: 200px">
            <el-option label="全部游客" :value="1" /><el-option label="指定景区游客" :value="2" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="messageDialog = false">取消</el-button>
        <el-button type="primary" @click="doSendMessage">发送</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { codesOfIds, PERMISSION_TYPE_TEXT, permissionType, visibleMenuTitles } from '../permission-catalog'
import {
  pageUsers, saveUser, resetPassword, toggleUser,
  listRoles, listPermissions, assignPermissions,
  listConfigs, saveConfig, pageLoginLogs, pageFeedback, replyFeedback,
  pageMessages, sendMessage
} from '../api'
import { useUserStore } from '../store/user'

const store = useUserStore()
const USER_TYPE = { 1: '游客', 2: '平台管理员', 3: '景区管理员', 4: '商户', 5: '农户' }

const tab = ref('user')
const loading = ref(false)
const users = ref([])
const roles = ref([])
const permissions = ref([])
const currentRole = ref(null)
const checkedPerms = ref([])
const configs = ref([])
const loginLogs = ref([])
const feedbacks = ref([])
const messages = ref([])

const userQuery = reactive({ keyword: '', userType: null, page: 1, size: 50 })
const userDialog = ref(false)
const userForm = reactive({})
const replyDialog = ref(false)
const replyForm = reactive({})
const messageDialog = ref(false)
const messageForm = reactive({ msgType: 3, targetType: 1 })

const fmtTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '—')

async function loadUsers() {
  const page = await pageUsers({ ...userQuery })
  users.value = page.records || []
}
async function loadRoles() {
  roles.value = await listRoles()
  permissions.value = await listPermissions()
  if (!currentRole.value && roles.value.length) selectRole(roles.value[0])
}
function selectRole(r) {
  currentRole.value = r
  checkedPerms.value = [...r.permissionIds]
}

// 角色卡片上的「可见菜单 M 个」与右栏的实时预览都调用同一个函数，
// 保证「保存前看到的」和「登录后见到的」是同一套推导结果。
function menuCountOf(role) {
  return visibleMenuTitles(codesOfIds(role.permissionIds, permissions.value)).length
}
const previewCodes = computed(() => codesOfIds(checkedPerms.value, permissions.value))
const previewMenus = computed(() => visibleMenuTitles(previewCodes.value))
const previewReserved = computed(() => previewCodes.value
  .filter((code) => permissionType(code) === 'reserved')
  .map((code) => ({
    permCode: code,
    permName: (permissions.value.find((p) => p.permCode === code) || {}).permName || code
  })))
function permTypeTag(code) {
  const type = permissionType(code)
  return type === 'menu' ? 'success' : type === 'reserved' ? 'info' : 'danger'
}
async function savePermissions() {
  await assignPermissions(currentRole.value.id, checkedPerms.value)
  ElMessage.success('权限已保存')
  loadRoles()
}
async function loadConfigs() { configs.value = await listConfigs() }
async function loadLogs() { loginLogs.value = (await pageLoginLogs({ page: 1, size: 50 })).records || [] }
async function loadFeedback() { feedbacks.value = (await pageFeedback({ page: 1, size: 50 })).records || [] }
async function loadMessages() { messages.value = (await pageMessages({ page: 1, size: 50 })).records || [] }

function openUserDialog(row) {
  Object.keys(userForm).forEach((k) => delete userForm[k])
  Object.assign(userForm, row ? { ...row } : { userType: 2 })
  userDialog.value = true
}
async function saveUserForm() {
  if (!userForm.username) { ElMessage.warning('请填写登录账号'); return }
  const password = userForm.password
  delete userForm.password
  await saveUser({ ...userForm }, password ? { password } : undefined)
  ElMessage.success(userForm.id ? '账号已更新' : '账号已创建')
  userDialog.value = false
  loadUsers()
}
async function resetPwd(row) {
  const r = await ElMessageBox.prompt(`为「${row.username}」设置新密码`, '重置密码', { inputValue: '123456' })
  await resetPassword(row.id, { password: r.value })
  ElMessage.success('密码已重置')
}
async function toggle(row) {
  const next = row.status !== 1
  await toggleUser(row.id, { enabled: next })
  ElMessage.success(next ? '账号已启用' : '账号已禁用')
  loadUsers()
}
async function saveOneConfig(row) {
  await saveConfig({ key: row.configKey, value: row.configValue, updatedBy: store.user?.userId })
  ElMessage.success('配置已保存')
}
function openReply(row) {
  Object.assign(replyForm, { id: row.id, content: row.content, reply: row.reply || '' })
  replyDialog.value = true
}
async function doReply() {
  await replyFeedback(replyForm.id, { reply: replyForm.reply, handlerId: store.user?.userId, status: 2 })
  ElMessage.success('回复已发送')
  replyDialog.value = false
  loadFeedback()
}
function openMessageDialog() {
  Object.assign(messageForm, { title: '', content: '', msgType: 3, targetType: 1 })
  messageDialog.value = true
}
async function doSendMessage() {
  if (!messageForm.title) { ElMessage.warning('请填写消息标题'); return }
  const res = await sendMessage({ ...messageForm, senderId: store.user?.userId, senderName: store.user?.nickname })
  ElMessage.success(`消息已推送，预估触达 ${res.sentCount} 人`)
  messageDialog.value = false
  loadMessages()
}

onMounted(async () => {
  loading.value = true
  try {
    await Promise.all([loadUsers(), loadRoles(), loadConfigs(), loadLogs(), loadFeedback(), loadMessages()])
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.hint { font-size: 12.5px; color: #7b949b; }
.row-between { display: flex; align-items: center; justify-content: space-between; }
.role-item { padding: 12px 14px; border: 1px solid #e2ecea; border-radius: 10px; margin-bottom: 10px; cursor: pointer; }
.role-item.active { border-color: #0d7f74; background: #e3f3f0; }
.role-name { font-size: 14px; font-weight: 600; }
.role-desc { font-size: 12px; color: #7b949b; margin: 4px 0 8px; }
.role-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.perm-group { display: grid; grid-template-columns: 1fr 1fr; gap: 2px 14px; }
.perm-item { display: flex; align-items: center; width: 100%; margin-right: 0; }
.preview { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-top: 6px; }
.preview-label { font-size: 12.5px; color: #7b949b; }
.preview-tag { margin-right: 2px; }
.perm-name { margin-right: 8px; }
.perm-code { font-family: ui-monospace, Consolas, monospace; font-size: 11.5px; color: #7b949b; }
</style>
