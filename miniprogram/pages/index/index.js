var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

/** 后端还没配置轮播图时的兜底内容，保证首页永远是完整的 */
var FALLBACK_BANNERS = [
  { title: '桂林山水甲天下', sub: '喀斯特峰林 · 漓江竹筏 · 遇龙河田园', tag: '城市名片', cls: 's1' },
  { title: '智能路线规划', sub: '按人群标签生成个性化行程，避开高人流', tag: '核心功能', cls: 's2' },
  { title: '乡村助农专区', sub: '农户直供特产与乡村体验，去掉中间商', tag: '助农', cls: 's3' }
];

var PERSONA_META = {
  1: { emoji: '🧭', desc: '经典打卡路线' },
  2: { emoji: '📷', desc: '机位与光影时段' },
  3: { emoji: '🧒', desc: '缓坡 + 亲子体验' },
  4: { emoji: '👵', desc: '少爬升 · 慢节奏' },
  5: { emoji: '🥾', desc: '高强度徒步线路' }
};

Page({
  data: {
    loading: true,
    weak: false,
    oldMode: false,
    error: '',
    banners: [],
    notices: [],
    officialRoutes: [],
    hotSpots: [],
    ruralSpots: [],
    personas: [],
    persona: 1,
    personaName: '普通游客',
    showPopup: false,
    popupNotice: null,
    cacheTip: ''
  },

  onLoad: function () {
    var app = getApp();
    this.setData({
      weak: app.globalData.weakNetwork,
      oldMode: app.globalData.oldMode,
      persona: app.globalData.persona,
      personaName: app.globalData.personaName,
      cacheTip: cache.fromNow(cache.savedAt('home'))
    });
    this.load();
  },

  onShow: function () {
    this.setData({
      weak: getApp().globalData.weakNetwork,
      oldMode: getApp().globalData.oldMode,
      persona: getApp().globalData.persona,
      personaName: getApp().globalData.personaName
    });
  },

  onPullDownRefresh: function () {
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  /** 首页数据一次拿全（后端 /mini/home 已聚合轮播、公告、官方路线、景区、打卡点、人群标签） */
  load: function (done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    api.get('/mini/home', { bannerLimit: 6 }, { loading: false, cacheKey: 'home' }).then(function (data) {
      // 轮播内容由管理端「小程序运营 → 首页轮播」配置（sys_config.mini.banner）
      var banners = (data.banners || []).map(function (b, i) {
        return {
          title: b.title || '桂林智慧旅游',
          sub: b.sub || '',
          tag: b.tag || '平台推荐',
          cls: 's' + ((i % 5) + 1)
        };
      });
      if (!banners.length) {
        banners = FALLBACK_BANNERS;
      }
      var notices = (data.notices || []).map(function (n) {
        return {
          id: n.id,
          title: n.title,
          summary: n.summary,
          categoryText: fmt.articleCategory(n.category),
          isTop: n.isTop === 1,
          published: fmt.dateTime(n.publishedAt)
        };
      });
      var routes = (data.officialRoutes || []).map(function (r) {
        return {
          routeNo: r.routeNo,
          name: r.routeName,
          dayText: Number(r.dayCount || 1) + ' 天',
          budgetText: fmt.money(r.budgetAmount),
          hours: r.totalHours,
          cost: r.totalCost,
          recommended: r.isRecommended === 1,
          matchScore: r.matchScore
        };
      });
      var spots = (data.hotSpots || []).map(function (s, i) {
        return Object.assign({}, s, { cls: 'c' + ((i % 4) + 1) });
      });
      var rural = (data.ruralSpots || []).map(function (r) {
        return Object.assign({}, r, {
          typeText: fmt.ruralType(r.resourceType),
          priceText: r.priceFrom ? fmt.money(r.priceFrom) + ' 起' : '价格电询',
          regionText: (r.county || '') + (r.town || '') + (r.village || '')
        });
      });
      var personas = (data.personas || []).map(function (p) {
        var meta = PERSONA_META[p.code] || { emoji: '🧭', desc: '' };
        return { code: p.code, name: p.name, emoji: meta.emoji, desc: meta.desc };
      });

      var popup = data.popupNotice;
      var dismissed = cache.get('popupDismissed');
      var showPopup = !!(popup && dismissed !== popup.id);

      self.setData({
        loading: false,
        banners: banners,
        notices: notices,
        officialRoutes: routes,
        hotSpots: spots,
        ruralSpots: rural,
        personas: personas,
        popupNotice: popup ? {
          id: popup.id,
          title: popup.title,
          summary: popup.summary,
          content: popup.content,
          categoryText: fmt.articleCategory(popup.category),
          published: fmt.dateTime(popup.publishedAt)
        } : null,
        showPopup: showPopup,
        cacheTip: cache.fromNow(cache.savedAt('home'))
      });
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  /** 人群标签：一键切换后影响景区筛选与路线规划权重 */
  onPersonaTap: function (e) {
    var code = Number(e.currentTarget.dataset.code);
    var name = e.currentTarget.dataset.name;
    if (code === this.data.persona) {
      return;
    }
    getApp().setPersona(code, name);
    this.setData({ persona: code, personaName: name });
    getApp().toast('已切换为「' + name + '」，路线与景点推荐已适配');
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  goSpotList: function () {
    wx.switchTab({ url: '/pages/spot/spot' });
  },

  goFarm: function () {
    wx.switchTab({ url: '/pages/farm/farm' });
  },

  goBooking: function () {
    wx.navigateTo({ url: '/pages/booking/booking' });
  },

  goFeedback: function () {
    wx.navigateTo({ url: '/pages/feedback/feedback' });
  },

  /** 智能旅游助手：大模型 + 平台数据库的业务智能体 */
  goAgent: function () {
    wx.navigateTo({ url: '/pages/agent/agent' });
  },

  /** 智慧出行助手：出行建议 / 人群方案对比 / 行程体检 */
  goAdvisor: function () {
    wx.navigateTo({ url: '/pages/advisor/advisor' });
  },

  goMe: function () {
    wx.switchTab({ url: '/pages/me/me' });
  },

  goSpot: function (e) {
    var spot = e.currentTarget.dataset.spot;
    getApp().globalData.spotId = spot.id;
    wx.navigateTo({ url: '/pages/spotDetail/spotDetail?spotId=' + spot.id });
  },

  goRouteDetail: function (e) {
    wx.navigateTo({ url: '/pages/routeDetail/routeDetail?routeNo=' + e.currentTarget.dataset.no });
  },

  goRuralDetail: function (e) {
    wx.navigateTo({ url: '/pages/ruralDetail/ruralDetail?id=' + e.currentTarget.dataset.id });
  },

  goNotice: function (e) {
    wx.navigateTo({ url: '/pages/notice/notice?id=' + e.currentTarget.dataset.id });
  },

  closePopup: function () {
    if (this.data.popupNotice) {
      cache.put('popupDismissed', this.data.popupNotice.id, 7 * 24 * 60 * 60 * 1000);
    }
    this.setData({ showPopup: false });
  },

  openPopupDetail: function () {
    var id = this.data.popupNotice && this.data.popupNotice.id;
    this.setData({ showPopup: false });
    if (id) {
      wx.navigateTo({ url: '/pages/notice/notice?id=' + id });
    }
  },

  /** 弱网模拟开关：方便在实验室演示山区信号差时的离线能力 */
  toggleNetwork: function () {
    var app = getApp();
    var weak = !app.globalData.weakNetwork;
    app.globalData.weakNetwork = weak;
    this.setData({ weak: weak });
    getApp().toast(weak ? '已模拟山区弱网：优先读离线缓存' : '已恢复网络：数据实时同步');
  },

  onShareAppMessage: function () {
    return {
      title: '桂林智慧旅游 · 智能路线规划与乡村助农',
      path: '/pages/index/index'
    };
  }
});
