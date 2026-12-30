var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

var PERSONAS = [
  { code: 1, label: '普通游客', emoji: '🧭' },
  { code: 2, label: '摄影爱好者', emoji: '📷' },
  { code: 3, label: '亲子', emoji: '🧒' },
  { code: 4, label: '老年', emoji: '👵' },
  { code: 5, label: '徒步', emoji: '🥾' }
];

var STRATEGY = { 1: '高效优选', 2: '慢游人文', 3: '错峰小众' };

Page({
  data: {
    personas: PERSONAS,
    selected: [1],
    dayOptions: [{ v: 0.5, label: '半天' }, { v: 1, label: '1 天' }, { v: 2, label: '2 天' }],
    budgetOptions: [{ v: 300, label: '300 元' }, { v: 600, label: '600 元' }, { v: 1200, label: '1200 元' }],
    powerOptions: [{ v: 1, label: '轻松' }, { v: 2, label: '适中' }, { v: 3, label: '较强' }],
    preferences: fmt.PREFERENCE,
    prefs: [],
    avoidCrowd: false,
    needHotel: false,
    dayCount: 1,
    budget: 600,
    powerLevel: 1,
    solving: false,
    solutions: [],
    /** 算法为你做了什么（结构化解释，游客看得懂） */
    insights: [],
    showTech: false,
    explain: [],
    summary: '',
    officialRoutes: [],
    weak: false,
    oldMode: false,
    offlineTip: '',
    error: ''
  },

  onLoad: function () {
    var app = getApp();
    this.setData({
      weak: app.globalData.weakNetwork,
      oldMode: app.globalData.oldMode,
      selected: [app.globalData.persona || 1],
      offlineTip: cache.fromNow(cache.savedAt('offlinePackage'))
    });
    this.loadOfficial();
  },

  onShow: function () {
    var app = getApp();
    this.setData({ weak: app.globalData.weakNetwork, oldMode: app.globalData.oldMode });
    // 首页切换人群标签后，回到本页同步选中项
    if (this.data.selected.length === 1 && this.data.selected[0] !== app.globalData.persona) {
      this.setData({ selected: [app.globalData.persona] });
    }
  },

  onPullDownRefresh: function () {
    var self = this;
    this.loadOfficial(function () { wx.stopPullDownRefresh(); });
  },

  /** 管理端录入的官方推荐路线，可直接选用 */
  loadOfficial: function (done) {
    var self = this;
    api.get('/mini/official-routes', null, { loading: false, cacheKey: 'officialRoutes' }).then(function (list) {
      self.setData({
        officialRoutes: (list || []).map(function (r) {
          return {
            routeNo: r.routeNo,
            name: r.routeName,
            dayText: Number(r.dayCount || 1) + ' 天',
            budgetText: fmt.money(r.budgetAmount),
            hours: r.totalHours,
            walk: r.totalWalkKm,
            climb: r.totalClimbM,
            matchScore: r.matchScore
          };
        })
      });
    }).catch(function () {}).then(function () {
      if (done) { done(); }
    });
  },

  /** 人群标签：最多选 2 个，对应后端的权重融合 */
  onPersonaTap: function (e) {
    var code = Number(e.currentTarget.dataset.code);
    var selected = this.data.selected.slice();
    var index = selected.indexOf(code);
    if (index >= 0) {
      if (selected.length === 1) {
        getApp().toast('至少保留一个人群标签');
        return;
      }
      selected.splice(index, 1);
    } else {
      if (selected.length >= 2) {
        selected.shift();
      }
      selected.push(code);
    }
    this.setData({ selected: selected });
    var name = fmt.personaName(selected[0]);
    getApp().setPersona(selected[0], name);
  },

  onPrefTap: function (e) {
    var code = e.currentTarget.dataset.code;
    var prefs = this.data.prefs.slice();
    var index = prefs.indexOf(code);
    if (index >= 0) {
      prefs.splice(index, 1);
    } else {
      prefs.push(code);
    }
    this.setData({ prefs: prefs });
  },

  onDayTap: function (e) {
    this.setData({ dayCount: Number(e.currentTarget.dataset.v) });
  },

  onBudgetTap: function (e) {
    this.setData({ budget: Number(e.currentTarget.dataset.v) });
  },

  onPowerTap: function (e) {
    this.setData({ powerLevel: Number(e.currentTarget.dataset.v) });
  },

  toggleAvoidCrowd: function () {
    this.setData({ avoidCrowd: !this.data.avoidCrowd });
  },

  toggleNeedHotel: function () {
    this.setData({ needHotel: !this.data.needHotel });
  },

  /** 核心：调用后端遗传算法求解路线（偏好与约束一并交给后端转成算法约束） */
  solve: function () {
    if (this.data.solving) {
      return;
    }
    var self = this;
    self.setData({ solving: true, summary: '正在调用后端遗传算法服务…', error: '' });

    api.post('/route/plan', {
      userId: getApp().globalData.userId,
      spotId: getApp().globalData.spotId,
      personaTypes: self.data.selected,
      dayCount: self.data.dayCount,
      budget: self.data.budget,
      powerLevel: self.data.powerLevel,
      preferenceTags: self.data.prefs,
      avoidCrowd: self.data.avoidCrowd,
      needHotel: self.data.needHotel,
      solutionCount: 3
    }).then(function (data) {
      var plan = data.plan || {};
      var routeNos = data.routeNos || [];
      var solutions = (plan.solutions || []).map(function (sol, i) {
        var crowd = fmt.crowd(sol.crowdLevel);
        return {
          routeNo: routeNos[i] || '',
          name: sol.name,
          matchScore: sol.matchScore,
          totalHours: sol.totalHours,
          totalCost: sol.totalCost,
          totalWalkKm: sol.totalWalkKm,
          totalClimbM: sol.totalClimbM,
          crowdText: crowd.text,
          crowdCls: crowd.cls,
          strategy: STRATEGY[sol.strategy] || sol.strategy,
          chain: (sol.nodes || []).map(function (n) { return n.spotName; }).join(' → ')
        };
      });
      getApp().globalData.lastRouteNos = routeNos;
      // 结果落本地缓存，山区弱网时还能查看
      cache.put('lastPlan', { routeNos: routeNos, solutions: solutions,
        insights: data.insights || [], explain: plan.explain || [] });

      self.setData({
        solutions: solutions,
        insights: data.insights || [],
        explain: plan.explain || [],
        summary: '迭代 ' + plan.generations + ' 代 · 种群 ' + plan.populationSize
          + ' · 耗时 ' + plan.costMs + 'ms',
        solving: false
      });
      getApp().toast('已生成 ' + solutions.length + ' 套方案并入库');
    }).catch(function (err) {
      // 求解失败时回退到上一次缓存结果，保证弱网可用
      var last = cache.get('lastPlan');
      if (last && last.solutions && last.solutions.length) {
        self.setData({
          solving: false,
          solutions: last.solutions,
          explain: last.explain,
          summary: '后端暂时不可用，以下为上次求解的缓存结果'
        });
        return;
      }
      self.setData({ solving: false, summary: '求解失败：' + err.message });
    });
  },

  toggleTech: function () {
    this.setData({ showTech: !this.data.showTech });
  },

  goDetail: function (e) {
    var routeNo = e.currentTarget.dataset.no;
    if (!routeNo) {
      getApp().toast('路线编号缺失');
      return;
    }
    wx.navigateTo({ url: '/pages/routeDetail/routeDetail?routeNo=' + routeNo });
  },

  /** 官方路线直接选用：跳到详情页即可查看完整时间轴 */
  useOfficial: function (e) {
    wx.navigateTo({ url: '/pages/routeDetail/routeDetail?routeNo=' + e.currentTarget.dataset.no });
  },

  save: function (e) {
    api.post('/route/' + e.currentTarget.dataset.no + '/save', null, { saved: true }).then(function () {
      getApp().toast('路线已收藏，可在「我的 → 我的路线」查看');
    }).catch(function () {});
  },

  share: function (e) {
    api.post('/route/' + e.currentTarget.dataset.no + '/share').then(function (data) {
      getApp().toast('分享码 ' + data.shareCode + '，可发给同行好友');
    }).catch(function () {});
  },

  /** 下载离线包：景区资料 + 官方路线 + 助农商品一次缓存到本地 */
  downloadOffline: function () {
    var self = this;
    api.get('/mini/offline-package', {
      userId: getApp().globalData.userId,
      spotId: getApp().globalData.spotId
    }, { cacheKey: 'offlinePackage', cacheFirst: false }).then(function (pack) {
      var spots = (pack.spots || []).length;
      var routes = (pack.officialRoutes || []).length;
      var products = (pack.products || []).length;
      var attractions = (pack.attractions || []).length;
      self.setData({ offlineTip: cache.fromNow(cache.savedAt('offlinePackage')) });
      wx.showModal({
        title: '离线包已就绪',
        content: '已缓存 ' + spots + ' 个景区、' + attractions + ' 个景点、'
          + routes + ' 条官方路线、' + products + ' 件助农商品。\n山区无信号时仍可查看行程与景区资料。',
        showCancel: false,
        confirmText: '知道了'
      });
    }).catch(function () {});
  },

  onShareAppMessage: function () {
    return {
      title: '桂林智慧旅游 · 我生成了一份个性化行程',
      path: '/pages/index/index'
    };
  }
});