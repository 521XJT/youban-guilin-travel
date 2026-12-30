var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

var STRATEGY = { 1: '高效优选', 2: '慢游人文', 3: '错峰小众' };

Page({
  data: {
    loading: true,
    routeNo: '',
    route: null,
    items: [],
    crowdText: '',
    crowdCls: '',
    strategyText: '',
    planText: '',
    saved: false,
    weak: false,
    oldMode: false,
    cacheTip: '',
    error: ''
  },

  onLoad: function (options) {
    var routeNo = (options && options.routeNo) || '';
    var app = getApp();
    this.setData({
      routeNo: routeNo,
      weak: app.globalData.weakNetwork,
      oldMode: app.globalData.oldMode
    });
    if (!routeNo) {
      this.setData({ loading: false, error: '缺少路线编号' });
      return;
    }
    this.load(routeNo);
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(this.data.routeNo, function () { wx.stopPullDownRefresh(); });
  },

  /** 详情优先联网，失败自动回退本地缓存（山区弱网） */
  load: function (routeNo, done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    api.get('/route/' + routeNo, null, { loading: false, cacheKey: 'route:' + routeNo })
      .then(function (data) {
        self.apply(data, routeNo);
      })
      .catch(function (err) {
        var local = cache.get('route:' + routeNo);
        if (local) {
          self.apply(local, routeNo);
          getApp().toast('网络不佳，已展示离线缓存的路线');
        } else {
          self.setData({ loading: false, error: err.message });
        }
      })
      .then(function () {
        if (done) { done(); }
      });
  },

  apply: function (data, routeNo) {
    var route = data.route || {};
    var crowd = fmt.crowd(route.crowdLevel);
    var items = (data.items || []).map(function (it) {
      return {
        seqNo: it.seqNo,
        name: it.itemName,
        time: fmt.hhmm(it.startTime) + ' - ' + fmt.hhmm(it.endTime),
        stay: fmt.minutesText(it.stayMinutes),
        cost: fmt.money(it.costAmount),
        walk: it.walkDistance,
        climb: it.climbHeight,
        transport: fmt.transport(it.transportMode),
        tip: it.tipText
      };
    });
    cache.put('route:' + routeNo, data);
    this.setData({
      loading: false,
      route: route,
      items: items,
      crowdText: crowd.text,
      crowdCls: crowd.cls,
      strategyText: STRATEGY[route.strategyType] || '个性化推荐',
      planText: route.planStatus === 3 ? '已收藏' : '已生成',
      saved: route.isSaved === 1 || route.planStatus === 3,
      cacheTip: cache.fromNow(cache.savedAt('route:' + routeNo))
    });
  },

  /** 下载离线：把这条路线写进本地缓存，山区无信号也能看 */
  cacheOffline: function () {
    var self = this;
    var routeNo = this.data.routeNo;
    api.get('/route/' + routeNo, null, { loading: false }).then(function (data) {
      cache.put('route:' + routeNo, data, 7 * 24 * 60 * 60 * 1000);
      self.setData({ cacheTip: cache.fromNow(cache.savedAt('route:' + routeNo)) });
      wx.showModal({
        title: '已加入离线缓存',
        content: '该行程（' + (data.items || []).length + ' 个节点）已缓存到本机，有效期 7 天。\n可在「我的 → 我的路线 → 本地离线缓存」查看。',
        showCancel: false
      });
    }).catch(function () {});
  },

  toggleSave: function () {
    var self = this;
    var next = !this.data.saved;
    api.post('/route/' + this.data.routeNo + '/save', null, { saved: next }).then(function () {
      self.setData({ saved: next, planText: next ? '已收藏' : '已生成' });
      getApp().toast(next ? '路线已收藏' : '已取消收藏');
    }).catch(function () {});
  },

  share: function () {
    api.post('/route/' + this.data.routeNo + '/share').then(function (data) {
      getApp().toast('分享码 ' + data.shareCode);
    }).catch(function () {});
  },

  goBooking: function () {
    wx.navigateTo({ url: '/pages/booking/booking' });
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  onShareAppMessage: function () {
    var route = this.data.route || {};
    return {
      title: route.routeName ? (route.routeName + ' · 桂林智慧旅游') : '桂林智慧旅游路线',
      path: '/pages/routeDetail/routeDetail?routeNo=' + this.data.routeNo
    };
  }
});