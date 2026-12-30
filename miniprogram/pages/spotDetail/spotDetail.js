var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

var CROWD_CLS = { 1: 'badge-ok', 2: 'badge-river', 3: 'badge-warn', 4: 'badge-bad' };

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    weak: false,
    spotId: 0,
    highlightId: 0,
    spot: null,
    currentCount: 0,
    capacityRate: 0,
    crowdText: '人流适中',
    crowdCls: 'badge-river',
    crowdTip: '',
    rateCls: '',
    attractions: [],
    around: [],
    notices: [],
    heat: [],
    markers: [],
    favorited: false,
    cacheTip: ''
  },

  onLoad: function (options) {
    var app = getApp();
    var spotId = Number((options && options.spotId) || app.globalData.spotId || 0);
    this.setData({
      spotId: spotId,
      highlightId: Number((options && options.attractionId) || 0),
      oldMode: app.globalData.oldMode,
      weak: app.globalData.weakNetwork,
      cacheTip: cache.fromNow(cache.savedAt('spot:' + spotId))
    });
    app.globalData.spotId = spotId;
    this.load();
    this.loadFavorite();
  },

  onShow: function () {
    this.setData({ oldMode: getApp().globalData.oldMode, weak: getApp().globalData.weakNetwork });
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  load: function (done) {
    var self = this;
    var spotId = this.data.spotId;
    if (!spotId) {
      this.setData({ loading: false, error: '缺少景区编号' });
      return;
    }
    this.setData({ loading: true, error: '' });
    Promise.all([
      api.get('/mini/spot/' + spotId, { userId: getApp().globalData.userId },
        { loading: false, cacheKey: 'spot:' + spotId }),
      api.get('/mini/heat', { spotId: spotId }, { loading: false }).catch(function () { return []; })
    ]).then(function (res) {
      var detail = res[0] || {};
      var spot = detail.spot || {};
      var rate = Number(detail.capacityRate || 0);
      var level = rate >= 85 ? 4 : rate >= 60 ? 3 : rate >= 30 ? 2 : 1;
      var markers = [];
      if (spot.latitude && spot.longitude) {
        markers = [{
          id: 1,
          latitude: Number(spot.latitude),
          longitude: Number(spot.longitude),
          width: 28,
          height: 28,
          callout: { content: spot.spotName, padding: 6, borderRadius: 6, display: 'ALWAYS' }
        }];
      }
      var heat = (res[1] || []).map(function (h) {
        var score = Math.round(Number(h.heatScore || 0) * 100);
        return {
          zoneName: h.zoneName,
          peopleCount: h.peopleCount,
          score: score,
          cls: score >= 80 ? 'bad' : score >= 55 ? 'warn' : ''
        };
      }).sort(function (a, b) { return b.score - a.score; });

      self.setData({
        loading: false,
        spot: spot,
        currentCount: detail.currentCount || 0,
        capacityRate: rate,
        crowdText: detail.crowdLevel || '人流适中',
        crowdCls: CROWD_CLS[level] || 'badge-river',
        crowdTip: detail.crowdTip,
        rateCls: rate >= 85 ? 'bad' : rate >= 60 ? 'warn' : '',
        markers: markers,
        heat: heat,
        attractions: (detail.attractions || []).map(function (a) {
          return Object.assign({}, a, {
            typeText: fmt.attrType(a.attrType),
            priceText: a.ticketPrice ? fmt.money(a.ticketPrice) : '免费',
            stayText: fmt.minutesText(a.suggestMinutes)
          });
        }),
        around: (detail.aroundServices || []).map(function (p) {
          return Object.assign({}, p, {
            typeText: fmt.productType(p.productType),
            priceText: fmt.money(p.price)
          });
        }),
        notices: (detail.notices || []).map(function (n) {
          return Object.assign({}, n, {
            categoryText: fmt.articleCategory(n.category),
            published: fmt.dateTime(n.publishedAt)
          });
        }),
        cacheTip: cache.fromNow(cache.savedAt('spot:' + spotId))
      });
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  loadFavorite: function () {
    var self = this;
    api.get('/mini/favorites', {
      userId: getApp().globalData.userId,
      bizType: 1
    }, { loading: false }).then(function (list) {
      var hit = (list || []).some(function (f) { return Number(f.bizId) === Number(self.data.spotId); });
      self.setData({ favorited: hit });
    }).catch(function () {});
  },

  toggleFavorite: function () {
    var self = this;
    var spotId = this.data.spotId;
    var name = this.data.spot && this.data.spot.spotName;
    if (this.data.favorited) {
      api.post('/mini/favorites/remove', {
        userId: getApp().globalData.userId,
        bizType: 1,
        bizId: spotId
      }).then(function () {
        self.setData({ favorited: false });
        getApp().toast('已取消收藏');
      }).catch(function () {});
      return;
    }
    api.post('/mini/favorites', {
      userId: getApp().globalData.userId,
      bizType: 1,
      bizId: spotId,
      bizName: name
    }).then(function () {
      self.setData({ favorited: true });
      getApp().toast('已收藏，可在「我的 → 我的收藏」查看');
    }).catch(function () {});
  },

  /** 导航：调起微信内置地图，山区可先看离线包 */
  navigate: function () {
    var spot = this.data.spot;
    if (!spot || !spot.latitude || !spot.longitude) {
      getApp().toast('该景区暂未维护坐标');
      return;
    }
    wx.openLocation({
      latitude: Number(spot.latitude),
      longitude: Number(spot.longitude),
      name: spot.spotName,
      address: spot.address || spot.regionName,
      scale: 14
    });
  },

  /** 把当前景区资料写进离线缓存（对应方案里的离线地图/离线资料） */
  cacheSpot: function () {
    var self = this;
    api.get('/mini/offline-package', {
      userId: getApp().globalData.userId,
      spotId: this.data.spotId
    }, { cacheKey: 'offlinePackage' }).then(function (pack) {
      self.setData({ cacheTip: cache.fromNow(cache.savedAt('offlinePackage')) });
      wx.showModal({
        title: '离线资料已缓存',
        content: '已缓存 ' + (pack.spots || []).length + ' 个景区、'
          + (pack.attractions || []).length + ' 个景点、'
          + (pack.officialRoutes || []).length + ' 条官方路线。\n进入山区无信号后可继续查看。',
        showCancel: false
      });
    }).catch(function () {});
  },

  goProduct: function (e) {
    wx.navigateTo({ url: '/pages/productDetail/productDetail?id=' + e.currentTarget.dataset.id });
  },

  goNotice: function (e) {
    wx.navigateTo({ url: '/pages/notice/notice?id=' + e.currentTarget.dataset.id });
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  onShareAppMessage: function () {
    var spot = this.data.spot || {};
    return {
      title: spot.spotName ? (spot.spotName + ' · 桂林智慧旅游') : '桂林智慧旅游',
      path: '/pages/spotDetail/spotDetail?spotId=' + this.data.spotId
    };
  }
});