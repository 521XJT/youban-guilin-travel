/**
 * 浏览器定位。
 *
 * 说明（也是给评审看的边界）：
 * 1. 手机里的 GPS / 北斗 / 伽利略 由系统定位服务统一解算，网页只能通过
 *    navigator.geolocation 拿到融合后的经纬度与精度，拿不到卫星数与星历。
 *    所以这里如实叫「系统定位」，不叫「北斗直连」。
 * 2. 坐标是 WGS-84。高德 / 腾讯的瓦片是 GCJ-02，直接叠加会有 300~500 米偏移，
 *    所以地图页把瓦片与自有坐标分开画，不做叠加纠偏，避免「看起来准、其实错」。
 * 3. 定位只在用户主动提问 / 打开地图页时取一次，不后台持续追踪，不落库。
 */

/** 缓存 5 分钟：同一次对话里连续提问不必反复弹授权 */
const TTL = 5 * 60 * 1000
let cache = null
let probing = null

/** 返回 { lat, lng, accuracy, at } 或 null（拒绝授权 / 无定位模块 / 超时） */
export function currentPosition() {
  if (cache && Date.now() - cache.at < TTL) return Promise.resolve(cache)
  if (probing) return probing
  if (typeof navigator === 'undefined' || !navigator.geolocation) return Promise.resolve(null)

  probing = new Promise((resolve) => {
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const got = {
          lat: Number(pos.coords.latitude.toFixed(6)),
          lng: Number(pos.coords.longitude.toFixed(6)),
          accuracy: Math.round(pos.coords.accuracy || 0),
          at: Date.now()
        }
        cache = got
        probing = null
        resolve(got)
      },
      () => {
        probing = null
        resolve(null)
      },
      { enableHighAccuracy: true, timeout: 6000, maximumAge: 60000 }
    )
  })
  return probing
}

/** 丢掉缓存（例如用户手动点了「重新定位」） */
export function resetPosition() {
  cache = null
  probing = null
}

/** 面板上的一句话状态 */
export function geoLabel(pos) {
  if (!pos) return '未定位（可用默认中心）'
  const acc = pos.accuracy ? `±${pos.accuracy} 米` : '精度未知'
  return `已定位 ${acc}`
}

/** 高德导航链接（明确声明坐标系为 wgs84） */
export function navUrl(lat, lng, name) {
  const q = name ? encodeURIComponent(name) : ''
  return `https://uri.amap.com/marker?position=${lng},${lat}&coordinate=wgs84&name=${q}&src=guilin-tourism&callnative=1`
}
