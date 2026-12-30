/**
 * 接口地址配置
 *
 * devtools —— 微信开发者工具里跑，走本机回环地址
 * lan      —— 真机预览 / 真机调试，走电脑的局域网 IP（手机和电脑必须在同一个 WiFi）
 * prod     —— 正式发布，必须是 https 域名并在小程序后台配置 request 合法域名
 *
 * 切环境改 ENV 这一行即可。
 * 注意：不管用哪种，本地调试都要在开发者工具「详情 → 本地设置」勾选
 *      「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。
 */

// 电脑的局域网 IP：在 PowerShell 里执行 ipconfig 查看「IPv4 地址」
// 示例占位地址：真机调试前改为运行后端电脑的局域网 IPv4（例如在 PowerShell 执行 ipconfig 查看）。
var LAN_IP = '192.168.1.100';

var ENV = 'devtools';

var ENDPOINTS = {
  devtools: 'http://127.0.0.1:18080/api/v1',
  lan: 'http://' + LAN_IP + ':18080/api/v1',
  prod: 'https://api.example.com/api/v1'
};

module.exports = {
  ENV: ENV,
  LAN_IP: LAN_IP,
  BASE_URL: ENDPOINTS[ENV] || ENDPOINTS.devtools,
  ENDPOINTS: ENDPOINTS,
  /** 演示用户：接入微信登录后改为登录态里的 userId */
  USER_ID: 1,
  /** 演示的默认景区：阳朔遇龙河景区 */
  DEFAULT_SPOT_ID: 4,
  /** 离线缓存有效期（毫秒），默认 24 小时 */
  CACHE_TTL: 24 * 60 * 60 * 1000,
  /** 后台推送的小程序首页轮播图配置键 */
  CONFIG_KEY_BANNER: 'mini.banner'
};