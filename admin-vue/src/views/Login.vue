<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <div class="login-brand">
        <div class="login-logo">桂</div>
        <div>
          <div style="font-size: 17px; font-weight: 600">桂林智慧旅游服务平台</div>
          <div class="page-sub">管理后台 · 账号登录</div>
        </div>
      </div>

      <el-form :model="form" :rules="rules" ref="formRef" label-position="top" @keyup.enter="submit">
        <el-form-item label="账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入账号" size="large" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" size="large" show-password />
        </el-form-item>
        <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>

      <div class="demo">
        <div class="demo-title">
          演示账号（密码统一 <b>123456</b>）—— 每个角色一套，登录后侧边栏只显示该角色被分配的菜单
        </div>
        <div v-for="account in DEMO_ACCOUNTS" :key="account.username" class="demo-row"
             :class="{ disabled: account.tourist }" @click="pick(account)">
          <div class="demo-main">
            <span class="demo-role">{{ account.role }}</span>
            <span class="demo-scope">{{ account.scope }}</span>
          </div>
          <div class="demo-right">
            <span class="demo-account">{{ account.username }}</span>
            <el-tag v-if="account.tourist" size="small" type="info" effect="plain">小程序端</el-tag>
            <span v-else class="demo-note">{{ account.note }}</span>
          </div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../store/user'

const store = useUserStore()
const router = useRouter()
const route = useRoute()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: 'admin_zhang', password: '123456' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

// 每个角色一个演示账号：覆盖 7 个种子角色，登录即可看到该角色的真实菜单。
const DEMO_ACCOUNTS = [
  { username: 'admin_zhang', role: '平台管理员', scope: '全平台', note: '全部 16 个权限点' },
  { username: 'reviewer_li', role: '审核员', scope: '全平台', note: '入驻审核 · 商品 · 订单' },
  { username: 'operator_chen', role: '运营人员', scope: '全平台', note: '看板 · 画像 · 订单 · 结算' },
  { username: 'spot_yulonghe', role: '景区管理员', scope: '遇龙河景区', note: '本景区客流与资源' },
  { username: 'merchant_yulonghe', role: '商户', scope: '本店铺', note: '上下架 · 订单 · 结算' },
  { username: 'farmer_wei', role: '农户', scope: '本人数据', note: '助农商品与结算' },
  { username: 'wx_openid_li001', role: '游客', scope: '仅小程序', note: '后台无菜单', tourist: true }
]

function pick(account) {
  if (account.tourist) {
    ElMessage.warning('游客账号在小程序端使用；Web 后台没有为游客角色分配菜单')
    return
  }
  form.username = account.username
  form.password = '123456'
}

function isTourist(user) {
  return !!user && (user.userType === 1 || user.roleCode === 'TOURIST')
}

async function submit() {
  await formRef.value.validate()
  loading.value = true
  try {
    const data = await store.login({ ...form })
    if (isTourist(data.user)) {
      // 后台没有游客菜单，登录成功后立刻退回，避免出现「空白侧边栏」这种看起来像故障的状态。
      store.logout()
      ElMessage.warning('游客账号请使用小程序端；Web 后台没有为游客角色分配菜单')
      return
    }
    ElMessage.success('欢迎回来，' + (data.user.nickname || data.user.username))
    router.push(route.query.redirect || '/dashboard')
  } catch (e) {
    // 错误提示已在拦截器里统一处理
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (route.query.tourist) {
    ElMessage.warning('游客账号请使用小程序端；Web 后台没有为游客角色分配菜单')
  }
})
</script>

<style scoped>
.login-wrap { min-height: 100vh; display: grid; place-items: center; background: linear-gradient(140deg, #e8f4f2, #cfe4e8); padding: 24px 0; }
.login-card { width: 520px; padding: 8px 6px; }
.login-brand { display: flex; align-items: center; gap: 12px; margin-bottom: 18px; }
.login-logo { width: 42px; height: 42px; border-radius: 12px; display: grid; place-items: center; color: #fff; font-weight: 600;
  background: linear-gradient(140deg, #159c8d, #2b7ea8); }
.demo { margin-top: 18px; border-top: 1px dashed #d9e6e4; padding-top: 14px; }
.demo-title { font-size: 12.5px; color: #7b949b; line-height: 1.7; margin-bottom: 10px; }
.demo-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 7px 10px;
  border: 1px solid #e6efee; border-radius: 8px; margin-bottom: 6px; cursor: pointer; }
.demo-row:hover { border-color: #0d7f74; background: #f2faf8; }
.demo-row.disabled { opacity: .6; cursor: not-allowed; }
.demo-row.disabled:hover { border-color: #e6efee; background: transparent; }
.demo-main { display: flex; align-items: baseline; gap: 8px; }
.demo-role { font-size: 13.5px; font-weight: 600; color: #12303a; }
.demo-scope { font-size: 11.5px; color: #7b949b; }
.demo-right { display: flex; align-items: center; gap: 8px; }
.demo-account { font-family: ui-monospace, Consolas, monospace; font-size: 12px; color: #0d7f74; }
.demo-note { font-size: 11.5px; color: #9ab0b2; }
</style>
