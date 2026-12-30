import { defineStore } from 'pinia'
import { login as loginApi, getProfile } from '../api'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('glt_token') || '',
    user: null
  }),
  getters: {
    isLogin: (state) => !!state.token,
    permissions: (state) => (state.user && state.user.permissions) || [],
    roleName: (state) => (state.user && state.user.roleName) || '',
    roleCode: (state) => (state.user && state.user.roleCode) || '',
    dataScope: (state) => Number(state.user && state.user.dataScope) || 4,
    ownerId: (state) => (state.user && state.user.ownerId) || null,
    isTourist: (state) => !!state.user && (state.user.userType === 1 || state.user.roleCode === 'TOURIST'),
    dataScopeText: (state) => {
      const scope = state.user && state.user.dataScope
      if (scope === 1) return '全平台数据'
      if (scope === 2) return '本景区：' + (state.user.spotName || '')
      if (scope === 3) return '本店铺数据'
      return '仅本人数据'
    }
  },
  actions: {
    /** 单点权限判断（保留旧签名，页面里的按钮级判断继续可用）。 */
    has(code) {
      return this.permissions.includes(code)
    },
    /** 菜单/路由用：任一命中即通过。 */
    hasAny(codes) {
      if (!codes || !codes.length) return true
      return codes.some((code) => this.permissions.includes(code))
    },
    async login(form) {
      const data = await loginApi(form)
      this.token = data.token
      this.user = data.user
      localStorage.setItem('glt_token', data.token)
      return data
    },
    async loadProfile() {
      this.user = await getProfile()
      return this.user
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('glt_token')
    }
  }
})
