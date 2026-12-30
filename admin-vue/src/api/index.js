import request from './request'

/* ---------- 认证 ---------- */
export const login = (data) => request.post('/auth/login', data)
export const getProfile = () => request.get('/auth/me')

/* ---------- 仪表盘 ---------- */
export const dashboardOverview = () => request.get('/dashboard/overview')

/* ---------- 客流与设备 ---------- */
export const trafficRealtime = (params) => request.get('/traffic/realtime', { params })
export const trafficTrend = (params) => request.get('/traffic/trend', { params })
export const trafficHeat = (params) => request.get('/traffic/heat', { params })
export const trafficHistory = (params) => request.get('/traffic/history', { params })
export const rebuildStat = (params) => request.post('/traffic/stat/rebuild', null, { params })
export const deviceStatus = (params) => request.get('/device/status', { params })

/* ---------- 游客画像 ---------- */
export const profileOverview = () => request.get('/profile/overview')

/* ---------- 景区资源管理 ---------- */
export const pageSpots = (params) => request.get('/manage/scenic/spots', { params })
/** 地图页：景区 + 景点坐标全集（只读，权限点 geo:map:view） */
export const geoPoints = () => request.get('/geo/points')
export const createSpot = (data) => request.post('/manage/scenic/spots', data)
export const updateSpot = (data) => request.put('/manage/scenic/spots', data)
export const disableSpot = (id) => request.post(`/manage/scenic/spots/${id}/disable`)
export const pageNotices = (params) => request.get('/manage/scenic/notices', { params })
export const saveNotice = (data) => request.post('/manage/scenic/notices', data)
export const deleteNotice = (id) => request.delete(`/manage/scenic/notices/${id}`)
export const pageRoutes = (params) => request.get('/manage/scenic/routes', { params })
export const createOfficialRoute = (params) => request.post('/manage/scenic/routes/official', null, { params })
export const recommendRoute = (routeNo, params) => request.post(`/manage/scenic/routes/${routeNo}/recommend`, null, { params })
export const deleteRoute = (routeNo) => request.delete(`/manage/scenic/routes/${routeNo}`)

/* ---------- 商户与农户 ---------- */
export const pageApplies = (params) => request.get('/merchant/applies', { params })
export const auditApply = (id, data) => request.post(`/merchant/applies/${id}/audit`, data)
export const listFarmers = () => request.get('/merchant/farmers')
export const listMerchants = () => request.get('/merchant/merchants')
export const listShops = () => request.get('/merchant/shops')
export const shelfProduct = (id, params) => request.post(`/merchant/products/${id}/shelf`, null, { params })
export const merchantProducts = (params) => request.get('/merchant/products', { params })

/* ---------- 助农商品管理 ---------- */
export const pageProducts = (params) => request.get('/manage/products', { params })
export const auditProduct = (id, params) => request.post(`/manage/products/${id}/audit`, null, { params })
export const updateProduct = (id, data) => request.put(`/manage/products/${id}`, data)
export const updateProductStock = (id, params) => request.post(`/manage/products/${id}/stock`, null, { params })
export const changeProductStatus = (id, params) => request.post(`/manage/products/${id}/status`, null, { params })
export const productStats = () => request.get('/manage/products/stats')

/* ---------- 订单交易管理 ---------- */
export const pageOrders = (params) => request.get('/manage/orders', { params })
export const tradeOrders = (params) => request.get('/trade/orders', { params })
export const orderDetail = (orderNo) => request.get(`/manage/orders/${orderNo}`)
export const orderStats = () => request.get('/manage/orders/stats')
export const verifyOrderChain = (orderNo) => request.post(`/manage/orders/${orderNo}/chain-verify`)
export const auditRefund = (orderNo, params) => request.post(`/manage/orders/${orderNo}/refund/audit`, null, { params })

/* ---------- 系统管理 ---------- */
export const pageUsers = (params) => request.get('/manage/system/users', { params })
export const saveUser = (data, params) => request.post('/manage/system/users', data, { params })
export const resetPassword = (id, params) => request.post(`/manage/system/users/${id}/reset-password`, null, { params })
export const toggleUser = (id, params) => request.post(`/manage/system/users/${id}/status`, null, { params })
export const listRoles = () => request.get('/manage/system/roles')
export const listPermissions = () => request.get('/manage/system/roles/permissions')
export const assignPermissions = (roleId, data) => request.post(`/manage/system/roles/${roleId}/permissions`, data)
export const listConfigs = (params) => request.get('/manage/system/configs', { params })
export const saveConfig = (params) => request.post('/manage/system/configs', null, { params })
export const pageLoginLogs = (params) => request.get('/manage/system/login-logs', { params })
export const pageFeedback = (params) => request.get('/manage/system/feedback', { params })
export const replyFeedback = (id, params) => request.post(`/manage/system/feedback/${id}/reply`, null, { params })
export const pageMessages = (params) => request.get('/manage/system/messages', { params })
export const sendMessage = (data) => request.post('/manage/system/messages', data)

/* ---------- 安全与结算 ---------- */
export const pageChainRecords = (params) => request.get('/security/chain-records', { params })
export const latestChainRecords = (params) => request.get('/security/chain-records/latest', { params })
export const verifyChain = (recordNo) => request.post(`/security/chain-records/${recordNo}/verify`)
export const pageAuditLogs = (params) => request.get('/security/audit-logs', { params })
export const pageBatches = (params) => request.get('/settlement/batches', { params })
export const generateSettlement = (params) => request.post('/settlement/batches/generate', null, { params })
export const batchDetails = (batchNo) => request.get(`/settlement/batches/${batchNo}/details`)

/* ---------- 内容资源 ---------- */
export const pageArticles = (params) => request.get('/content/articles', { params })
export const publishArticle = (id, params) => request.post(`/content/articles/${id}/publish`, null, { params })
export const listRural = () => request.get('/content/rural-resources')

/* ---------- 报表下载（带 token 的 blob 下载） ---------- */
export async function downloadCsv(path, params, fileName) {
  const token = localStorage.getItem('glt_token')
  const query = params ? '?' + new URLSearchParams(params).toString() : ''
  const res = await fetch('/api/v1' + path + query, {
    headers: token ? { Authorization: 'Bearer ' + token } : {}
  })
  if (!res.ok) {
    throw new Error('导出失败，HTTP ' + res.status)
  }
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  a.click()
  URL.revokeObjectURL(url)
}
/* ---------- 景点管理（景区资源管理 → 景点） ---------- */
export const listAttractions = (params) => request.get('/manage/scenic/attractions', { params })
export const createAttraction = (data) => request.post('/manage/scenic/attractions', data)
export const updateAttraction = (data) => request.put('/manage/scenic/attractions', data)
export const changeAttractionStatus = (id, params) => request.post(`/manage/scenic/attractions/${id}/status`, null, { params })
export const routeItems = (routeNo) => request.get(`/manage/scenic/routes/${routeNo}/items`)

/* ---------- 内容资源写入（资讯 / 乡村点位） ---------- */
export const createArticle = (data) => request.post('/content/articles', data)
export const updateArticle = (data) => request.put('/content/articles', data)
export const topArticle = (id, params) => request.post(`/content/articles/${id}/top`, null, { params })
export const deleteArticle = (id) => request.delete(`/content/articles/${id}`)
export const saveRural = (data) => request.post('/content/rural-resources', data)

/* ---------- 小程序游客端（管理端连通性自检与预览） ---------- */
export const miniHome = (params) => request.get('/mini/home', { params })
export const miniOfficialRoutes = () => request.get('/mini/official-routes')
export const miniSpotDetail = (spotId, params) => request.get(`/mini/spot/${spotId}`, { params })
export const miniOfflinePackage = (params) => request.get('/mini/offline-package', { params })
/* ---------- 课程演示：原生 JDBC 数据访问（不走 MyBatis） ---------- */
export const jdbcInfo = () => request.get('/jdbc/info')
export const jdbcOverview = () => request.get('/jdbc/overview')
export const jdbcSpotRank = (params) => request.get('/jdbc/spot-rank', { params })
export const jdbcTrend = (params) => request.get('/jdbc/trend', { params })
export const jdbcTableColumns = (params) => request.get('/jdbc/table-columns', { params })
export const jdbcTables = () => request.get('/jdbc/tables')
export const jdbcTxDemo = (params) => request.post('/jdbc/tx-demo', null, { params })

/* ---------- 业务智能体 ---------- */
export const agentChat = (data) => request.post('/agent/chat', data)
export const agentConfirm = (data) => request.post('/agent/confirm', data)
export const agentTools = () => request.get('/agent/tools')
export const agentSessions = (params) => request.get('/agent/sessions', { params })
export const agentSessionDetail = (sessionNo) => request.get(`/agent/sessions/${sessionNo}`)
export const agentAudit = (params) => request.get('/agent/audit', { params })
export const agentPrompts = () => request.get('/agent/prompts')
export const saveAgentPrompt = (data) => request.post('/agent/prompts', data)
export const agentStatus = () => request.get('/agent/status')
export const agentLlmConfig = () => request.get('/agent/llm-config')
export const saveAgentLlmConfig = (data) => request.post('/agent/llm-config', data)
export const testAgentLlmConfig = () => request.post('/agent/llm-config/test')

/* ---------- 主动洞察简报 ---------- */
export const dashboardInsights = () => request.get('/dashboard/insights')
export const agentQuickAction = (data) => request.post('/agent/quick-action', data)

/**
 * 流式对话：用 fetch 读 SSE（axios 在浏览器端不方便读流）。
 * onStep/onChunk/onDone 分别对应「思考过程 / 回答片段 / 完整结果」。
 */
export async function agentChatStream(body, { onStep, onChunk, onDone } = {}) {
  const token = localStorage.getItem('glt_token')
  const res = await fetch('/api/v1/agent/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {})
    },
    body: JSON.stringify(body)
  })
  if (!res.ok || !res.body) {
    throw new Error('流式接口不可用（HTTP ' + res.status + '）')
  }
  const reader = res.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buf = ''
  for (;;) {
    const { value, done } = await reader.read()
    if (done) break
    buf += decoder.decode(value, { stream: true })
    const parts = buf.split(/\r?\n\r?\n/)
    buf = parts.pop()
    for (const block of parts) {
      const nameM = block.match(/^event:\s*(.+)$/m)
      const dataM = block.match(/^data:\s*([\s\S]+)$/m)
      if (!nameM || !dataM) continue
      let data = null
      try { data = JSON.parse(dataM[1]) } catch (e) { continue }
      const name = nameM[1].trim()
      if (name === 'step' && onStep) onStep(data)
      else if (name === 'answer' && onChunk) onChunk(data.content || '')
      else if (name === 'done' && onDone) onDone(data)
    }
  }
}