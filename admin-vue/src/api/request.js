import axios from 'axios'
import { ElMessage } from 'element-plus'

// 生产环境由后端同源托管（/admin/），开发环境走 vite 代理
const request = axios.create({
  baseURL: '/api/v1',
  timeout: 20000
})

// 请求拦截：带上 JWT
request.interceptors.request.use((config) => {
  const token = localStorage.getItem('glt_token')
  if (token) {
    config.headers.Authorization = 'Bearer ' + token
  }
  return config
})

// 响应拦截：统一拆 { code, message, data }
request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && body.code === 200) {
      return body.data
    }
    ElMessage.error((body && body.message) || '接口返回异常')
    return Promise.reject(new Error((body && body.message) || '接口异常'))
  },
  (error) => {
    const status = error.response && error.response.status
    const body = error.response && error.response.data
    if (status === 401) {
      localStorage.removeItem('glt_token')
      if (location.hash.indexOf('/login') < 0) {
        location.hash = '#/login'
      }
      ElMessage.error('登录状态已失效，请重新登录')
      return Promise.reject(new Error('未登录'))
    }
    if (status === 403) {
      ElMessage.error((body && body.message) || '当前账号没有该操作权限')
      return Promise.reject(new Error('无权限'))
    }
    ElMessage.error((body && body.message) || '请求失败，请检查后端服务是否启动')
    return Promise.reject(error)
  }
)

export default request