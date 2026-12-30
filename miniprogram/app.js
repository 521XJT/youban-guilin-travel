const config = require('./config');
const cache = require('./utils/cache');

App({
  globalData: {
    userId: config.USER_ID,
    spotId: config.DEFAULT_SPOT_ID,
    /** 游客人群标签：1普通 2摄影 3亲子 4老年 5徒步，影响景点筛选与算法权重 */
    persona: 1,
    personaName: '普通游客',
    /** 微信登录后的用户信息（未登录时为 null） */
    wxUser: null,
    /** 最近一次求解出的路线编号，用于详情页与个人中心展示 */
    lastRouteNos: [],
    /** 弱网模拟：开启后页面顶部显示缓存提示，请求优先读本地缓存 */
    weakNetwork: false,
    /** 老年模式：放大字体、精简操作 */
    oldMode: false
  },

  onLaunch: function () {
    // 恢复上次选择的人群标签与老年模式，保证重启后体验连续
    var persona = cache.get('persona');
    if (persona && persona.code) {
      this.globalData.persona = persona.code;
      this.globalData.personaName = persona.name;
    }
    var oldMode = cache.get('oldMode');
    if (oldMode === true) {
      this.globalData.oldMode = true;
    }
    console.log('[桂林智慧旅游] 接口地址：' + config.BASE_URL + '（环境 ' + config.ENV + '）');
  },

  /** 切换人群标签：写入全局与本地缓存 */
  setPersona: function (code, name) {
    this.globalData.persona = code;
    this.globalData.personaName = name;
    cache.put('persona', { code: code, name: name });
  },

  /** 切换老年模式 */
  setOldMode: function (on) {
    this.globalData.oldMode = !!on;
    cache.put('oldMode', !!on);
  },

  /** 全局提示，页面里统一用它弹提示，避免每页重复写 */
  toast: function (title, icon) {
    wx.showToast({
      title: title,
      icon: icon || 'none',
      duration: 2200
    });
  },

  /** 当前页面要用的通用参数：人群标签 + 弱网状态 */
  commonQuery: function () {
    return {
      persona: this.globalData.persona,
      userId: this.globalData.userId
    };
  }
});