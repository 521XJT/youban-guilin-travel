/**
 * 权限 → 菜单 的唯一事实源。
 *
 * 背景：旧版侧边栏与路由各自硬编码 `perm`，而「角色权限分配」页是另一套数据，
 * 结果是勾了权限却看不到菜单（商户/农户甚至只有空白侧边栏）。
 * 现在侧边栏、路由守卫、角色预览三处都从本文件推导，保证三者永远一致。
 *
 * 约定：
 *  1. 每个菜单声明能被哪些权限点打开（perms），任一命中即显示该菜单；
 *  2. 没有任何菜单的权限点，必须在 RESERVED_PERMISSIONS 里写明原因，
 *     不允许出现「分配了却没有任何落点」的孤儿权限。
 */

export const MENU_GROUPS = [
  {
    name: '运营总览',
    items: [
      { path: '/dashboard', title: '仪表盘', perms: ['dashboard:view'] }
    ]
  },
  {
    name: '景区运营',
    items: [
      { path: '/flow', title: '客流监控', perms: ['flow:monitor:view'] },
      { path: '/profile', title: '游客画像分析', perms: ['profile:view'] },
      { path: '/scenic', title: '景区资源管理', perms: ['scenic:manage'] },
      { path: '/map', title: '地图与定位', perms: ['geo:map:view'] }
    ]
  },
  {
    name: '平台治理',
    items: [
      { path: '/merchant', title: '商户与农户管理', perms: ['merchant:apply:audit'] },
      { path: '/product', title: '助农商品管理', perms: ['product:manage'] },
      { path: '/order', title: '订单交易管理', perms: ['order:manage'] },
      { path: '/content', title: '内容资源管理', perms: ['content:edit'] },
      { path: '/mini', title: '小程序运营', perms: ['dashboard:view'] },
      { path: '/agent', title: 'AI 智能体', perms: ['system:manage'] }
    ]
  },
  {
    name: '课程演示',
    items: [
      { path: '/course/jdbc', title: 'JDBC 数据统计', perms: ['dashboard:view'] },
      { path: '/course/ajax', title: '异步请求（AJAX）', perms: ['dashboard:view'] }
    ]
  },
  {
    name: '经营与结算',
    items: [
      { path: '/ops/products', title: '商品上下架', perms: ['merchant:product:manage'] },
      { path: '/ops/orders', title: '订单查询', perms: ['order:view'] },
      { path: '/ops/settlement', title: '分成结算', perms: ['settlement:view'] }
    ]
  },
  {
    name: '安全与系统',
    items: [
      { path: '/security', title: '安全与数据存证', perms: ['security:chain:view'] },
      { path: '/feedback', title: '用户反馈', perms: ['feedback:manage'] },
      { path: '/system', title: '系统管理', perms: ['system:manage'] }
    ]
  }
]

/** 没有任何界面落点的权限点：集中登记，角色页会显示为「预留」。 */
export const RESERVED_PERMISSIONS = {
  'flow:dispatch': '客流调度指令：后端尚无对应接口，前端也没有调度界面，属预留权限点'
}

/** code → 能打开它的菜单标题列表（由 MENU_GROUPS 反推，避免二次维护）。 */
const MENU_INDEX = (() => {
  const map = new Map()
  MENU_GROUPS.forEach((group) => {
    group.items.forEach((item) => {
      item.perms.forEach((code) => {
        if (!map.has(code)) map.set(code, [])
        map.get(code).push(item.title)
      })
    })
  })
  return map
})()

/** 该权限点能打开哪些菜单（空数组表示没有界面落点）。 */
export function menusOf(code) {
  return MENU_INDEX.get(code) || []
}

/** menu：有菜单；reserved：预留；unknown：目录里没有登记（应在开发时修掉）。 */
export function permissionType(code) {
  if (MENU_INDEX.has(code)) return 'menu'
  if (RESERVED_PERMISSIONS[code]) return 'reserved'
  return 'unknown'
}

export const PERMISSION_TYPE_TEXT = {
  menu: '菜单',
  reserved: '预留',
  unknown: '未登记'
}

/** 按权限集合推导可见菜单组（侧边栏直接用这个）。 */
export function visibleGroups(permissions = []) {
  const granted = new Set(permissions)
  return MENU_GROUPS
    .map((group) => ({
      name: group.name,
      items: group.items.filter((item) => item.perms.some((code) => granted.has(code)))
    }))
    .filter((group) => group.items.length > 0)
}

/** 按权限集合推导可见菜单标题（角色分配页的预览用这个）。 */
export function visibleMenuTitles(permissions = []) {
  return visibleGroups(permissions).flatMap((group) => group.items.map((item) => item.title))
}

/** 把权限 id 数组翻译成 code 数组（角色接口给的是 id）。 */
export function codesOfIds(ids = [], permissionList = []) {
  const byId = new Map(permissionList.map((p) => [p.id, p.permCode]))
  return ids.map((id) => byId.get(id)).filter(Boolean)
}
