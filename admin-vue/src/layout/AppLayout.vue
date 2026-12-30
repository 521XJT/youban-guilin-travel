<template>
  <el-container style="height: 100vh">
    <el-aside width="232px" class="aside">
      <div class="brand">
        <div class="logo">桂</div>
        <div>
          <div class="brand-name">桂林智慧旅游</div>
          <div class="brand-sub">Web 管理端</div>
        </div>
      </div>
      <el-scrollbar class="menu-scroll">
        <el-menu :default-active="$route.path" router class="menu" background-color="#0e2a30"
                 text-color="#c3d9d7" active-text-color="#ffffff">
          <template v-for="group in groups" :key="group.name">
            <div class="group">{{ group.name }}</div>
            <el-menu-item v-for="item in group.items" :key="item.path" :index="item.path">
              <span>{{ item.title }}</span>
              <el-badge v-if="item.badge" :value="item.badge" class="menu-badge" />
            </el-menu-item>
          </template>
        </el-menu>
        <el-empty v-if="!groups.length" description="当前角色没有后台菜单" :image-size="50" />
      </el-scrollbar>
      <div class="side-foot">可见菜单 {{ menuCount }} 个 · v1.0</div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div>
          <div class="page-title">{{ $route.meta.title }}</div>
          <div class="page-sub">{{ $route.meta.crumb }}</div>
        </div>
        <div class="header-right">
          <el-tag size="small" effect="plain" type="success">后端已连接</el-tag>
          <el-tag size="small" effect="plain" type="info">{{ store.roleName }} · {{ store.dataScopeText }}</el-tag>
          <el-dropdown @command="onCommand">
            <span class="user-box">
              <el-avatar :size="30" class="user-avatar">{{ (store.user?.nickname || '管').slice(0, 1) }}</el-avatar>
              {{ store.user?.nickname }}
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>

    <!-- 全站悬浮智能体：可自由拖动，点击打开对话 -->
    <FloatingAgent />
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../store/user'
import { visibleGroups } from '../permission-catalog'
import FloatingAgent from '../components/FloatingAgent.vue'

const store = useUserStore()
const router = useRouter()

// 菜单完全由「权限目录」推导：与路由守卫、角色权限分配页共用同一份映射，
// 因此「勾了什么就出现什么」，不会再出现已分配 N 项却只显示 M 个菜单。
const groups = computed(() => visibleGroups(store.permissions))
const menuCount = computed(() => groups.value.reduce((sum, group) => sum + group.items.length, 0))

function onCommand(cmd) {
  if (cmd === 'logout') {
    store.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}
</script>

<style scoped>
.aside { background: #0e2a30; display: flex; flex-direction: column; }
.brand { display: flex; align-items: center; gap: 10px; padding: 16px; color: #fff; border-bottom: 1px solid rgba(255,255,255,.08); }
.logo { width: 34px; height: 34px; border-radius: 10px; display: grid; place-items: center;
  background: linear-gradient(140deg, #159c8d, #2b7ea8); font-weight: 600; }
.brand-name { font-size: 14.5px; font-weight: 600; }
.brand-sub { font-size: 11.5px; color: #8fb3b1; }
.menu-scroll { flex: 1; }
.menu { border-right: none; }
.group { font-size: 11px; color: #6f9193; padding: 14px 20px 6px; letter-spacing: .4px; }
.side-foot { padding: 12px 18px; font-size: 11.5px; color: #6f9193; border-top: 1px solid rgba(255,255,255,.08); }
.header { background: #fff; border-bottom: 1px solid #e2ecea; display: flex; align-items: center;
  justify-content: space-between; height: 62px; }
.header-right { display: flex; align-items: center; gap: 12px; }
.user-box { display: flex; align-items: center; gap: 8px; cursor: pointer; font-size: 13.5px; }
.user-avatar { background: linear-gradient(140deg, #159c8d, #2b7ea8); }
.main { background: #f1f6f5; padding: 18px 20px 96px; }
</style>
