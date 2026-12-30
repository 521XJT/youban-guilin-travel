var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

var STRATEGY = { 1: '高效优选', 2: '慢游人文', 3: '错峰小众' };

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    tabs: [{ key: 'server', label: '已保存到服务器' }, { key: 'cache', label: '本地离线缓存' }],
    tab: 'server',
    routes: [],
    cached: [],
    cacheTip: ''
  },

  onLoad: function () {
    this.setData({ oldMode: getApp().globalData.oldMode });
    this.load();
    this.loadCached();
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
    this.loadCached();
  },

  load: function (done) {
    var self = this;
    var app = getApp();
    this.setData({ loading: true, error: '' });
    api.get('/route/mine', { userId: app.globalData.userId, page: 1, size: 20 }, { loading: false })
      .then(function (page) {
        var records = (page && page.records) || [];
        self.setData({
          loading: false,
          routes: records.map(function (r) {
            var crowd = fmt.crowd(r.crowdLevel);
            return {
              routeNo: r.routeNo,
              name: r.routeName,
              dayText: Number(r.dayCount || 1) + ' 天',
              budgetText: fmt.money(r.budgetAmount),
              hours: r.totalHours,
              cost: r.totalCost,
              walk: r.totalWalkKm,
              climb: r.totalClimbM,
              crowdText: crowd.text,
              crowdCls: crowd.cls,
              strategy: STRATEGY[r.strategyType] || '个性化',
              saved: r.isSaved === 1,
              created: fmt.dateTime(r.createdAt)
            };
          })
        });
      }).catch(function (err) {
        self.setData({ loading: false, error: err.message });
      }).then(function () {
        if (done) { done(); }
      });
  },

  /** 本地缓存的上次求解结果：无网络也能查看 */
  loadCached: function () {
    var last = cache.get('lastPlan');
    this.setData({
      cached: (last && last.solutions) || [],
      cacheTip: cache.fromNow(cache.savedAt('lastPlan'))
    });
  },

  onTabTap: function (e) {
    this.setData({ tab: e.currentTarget.dataset.tab });
  },

  goDetail: function (e) {
    wx.navigateTo({ url: '/pages/routeDetail/routeDetail?routeNo=' + e.currentTarget.dataset.no });
  },

  unsave: function (e) {
    var self = this;
    api.post('/route/' + e.currentTarget.dataset.no + '/save', null, { saved: false }).then(function () {
      getApp().toast('已取消收藏');
      self.load();
    }).catch(function () {});
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  onShareAppMessage: function () {
    return { title: '我的桂林旅游路线', path: '/pages/route/route' };
  }
});