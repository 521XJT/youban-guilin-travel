import { createRouter, createWebHashHistory } from 'vue-router'
import { useUserStore } from '../store/user'
import { MENU_GROUPS } from '../permission-catalog'

/** 路由的 perms 直接复用权限目录，避免两处硬编码再次漂移。 */
const PERMS = {}
MENU_GROUPS.forEach((group) => {
  group.items.forEach((item) => { PERMS[item.path] = item.perms })
})

const routes = [
  { path: '/login', name: 'login', component: () => import('../views/Login.vue'), meta: { public: true } },
  {
    path: '/',
    component: () => import('../layout/AppLayout.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'dashboard', component: () => import('../views/Dashboard.vue'),
        meta: { title: '仪表盘', crumb: '运营总览 / 平台整体运行状态', perms: PERMS['/dashboard'] } },
      { path: 'flow', name: 'flow', component: () => import('../views/Flow.vue'),
        meta: { title: '客流监控', crumb: '景区运营 / 实时客流 · 热力 · 历史查询', perms: PERMS['/flow'] } },
      { path: 'profile', name: 'profile', component: () => import('../views/Profile.vue'),
        meta: { title: '游客画像分析', crumb: '景区运营 / 人群 · 偏好 · 来源', perms: PERMS['/profile'] } },
      { path: 'scenic', name: 'scenic', component: () => import('../views/ScenicManage.vue'),
        meta: { title: '景区资源管理', crumb: '景区运营 / 景区信息 · 公告 · 游览路线', perms: PERMS['/scenic'] } },
      { path: 'map', name: 'map', component: () => import('../views/GeoMap.vue'),
        meta: { title: '地图与定位', crumb: '景区运营 / 坐标 · 定位 · 周边', perms: PERMS['/map'] } },
      { path: 'merchant', name: 'merchant', component: () => import('../views/Merchant.vue'),
        meta: { title: '商户与农户管理', crumb: '平台治理 / 入驻审核 · 经营主体', perms: PERMS['/merchant'] } },
      { path: 'product', name: 'product', component: () => import('../views/ProductManage.vue'),
        meta: { title: '助农商品管理', crumb: '平台治理 / 商品审核 · 库存 · 销量', perms: PERMS['/product'] } },
      { path: 'order', name: 'order', component: () => import('../views/OrderManage.vue'),
        meta: { title: '订单交易管理', crumb: '平台治理 / 订单 · 退款 · 结算 · 区块链校验', perms: PERMS['/order'] } },
      { path: 'content', name: 'content', component: () => import('../views/Content.vue'),
        meta: { title: '内容资源管理', crumb: '平台治理 / 资讯 · 乡村旅游资源', perms: PERMS['/content'] } },
      { path: 'agent', name: 'agent', component: () => import('../views/Agent.vue'),
        meta: { title: 'AI 智能体', crumb: '平台治理 / 业务智能体 · 取数问答 · 审计 · 提示词', perms: PERMS['/agent'] } },
      { path: 'mini', name: 'mini', component: () => import('../views/MiniApp.vue'),
        meta: { title: '小程序运营', crumb: '平台治理 / 小程序内容 · 官方路线 · 连通性自检', perms: PERMS['/mini'] } },
      { path: 'ops/products', name: 'opsProducts', component: () => import('../views/OpsProducts.vue'),
        meta: { title: '商品上下架', crumb: '经营与结算 / 商品上下架 · 我的店铺', perms: PERMS['/ops/products'] } },
      { path: 'ops/orders', name: 'opsOrders', component: () => import('../views/OpsOrders.vue'),
        meta: { title: '订单查询', crumb: '经营与结算 / 订单只读查询', perms: PERMS['/ops/orders'] } },
      { path: 'ops/settlement', name: 'opsSettlement', component: () => import('../views/OpsSettlement.vue'),
        meta: { title: '分成结算', crumb: '经营与结算 / 结算批次 · 分成明细', perms: PERMS['/ops/settlement'] } },
      { path: 'course/jdbc', name: 'courseJdbc', component: () => import('../views/JdbcDemo.vue'),
        meta: { title: 'JDBC 数据统计', crumb: '课程演示 / 原生 JDBC · 元数据 · 事务', perms: PERMS['/course/jdbc'] } },
      { path: 'course/ajax', name: 'courseAjax', component: () => import('../views/AjaxDemo.vue'),
        meta: { title: '异步请求（AJAX）', crumb: '课程演示 / XHR · fetch · axios 局部刷新', perms: PERMS['/course/ajax'] } },
      { path: 'security', name: 'security', component: () => import('../views/Security.vue'),
        meta: { title: '安全与数据存证', crumb: '安全与合规 / 存证 · 审计 · 结算', perms: PERMS['/security'] } },
      { path: 'feedback', name: 'feedback', component: () => import('../views/Feedback.vue'),
        meta: { title: '用户反馈', crumb: '安全与合规 / 投诉 · 建议 · 回复', perms: PERMS['/feedback'] } },
      { path: 'system', name: 'system', component: () => import('../views/SystemManage.vue'),
        meta: { title: '系统管理', crumb: '系统 / 账号 · 角色权限 · 配置 · 日志', perms: PERMS['/system'] } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({ history: createWebHashHistory(), routes })

function firstAllowedRoute(store) {
  return router.getRoutes().find((r) => r.meta && r.meta.perms && store.hasAny(r.meta.perms) && r.name !== 'login')
}

router.beforeEach(async (to) => {
  const store = useUserStore()
  if (to.meta.public) {
    return true
  }
  if (!store.isLogin) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!store.user) {
    try {
      await store.loadProfile()
    } catch (e) {
      store.logout()
      return { path: '/login' }
    }
  }
  // 游客账号没有后台权限，统一回登录页由页面给出提示，避免空白侧边栏。
  if (store.isTourist) {
    store.logout()
    return { path: '/login', query: { tourist: '1' } }
  }
  if (to.meta.perms && !store.hasAny(to.meta.perms)) {
    const fallback = firstAllowedRoute(store)
    if (fallback && fallback.name !== to.name) {
      return { name: fallback.name }
    }
  }
  return true
})

export default router
