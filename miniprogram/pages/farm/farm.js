var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

var TABS = [
  { key: 0, label: '全部', type: null },
  { key: 1, label: '农特产品', type: 1 },
  { key: 4, label: '乡村体验', type: 4 },
  { key: 2, label: '乡村民宿', type: 2 }
];

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    tabs: TABS,
    activeKey: 0,
    all: [],
    products: [],
    rural: [],
    origins: [],
    origin: '',
    cacheTip: ''
  },

  onLoad: function () {
    this.setData({
      oldMode: getApp().globalData.oldMode,
      cacheTip: cache.fromNow(cache.savedAt('farmProducts'))
    });
    this.load();
  },

  onShow: function () {
    this.setData({ oldMode: getApp().globalData.oldMode });
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  /** 助农商品与乡村点位都来自管理端审核通过的 MySQL 数据 */
  load: function (done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    Promise.all([
      api.get('/trade/products', { farmerDirect: 1 }, { loading: false, cacheKey: 'farmProducts' }),
      api.get('/content/rural-resources', null, { loading: false, cacheKey: 'rural' })
    ]).then(function (res) {
      var all = (res[0] || []).map(function (p, i) {
        return Object.assign({}, p, {
          cls: 'c' + ((i % 3) + 1),
          priceText: fmt.money(p.price),
          marketText: p.marketPrice ? fmt.money(p.marketPrice) : '',
          typeText: fmt.productType(p.productType),
          soldOut: p.stock === 0,
          originText: p.originPlace || p.county || '桂林'
        });
      });
      var origins = [];
      all.forEach(function (p) {
        var name = p.county || p.originPlace;
        if (name && origins.indexOf(name) < 0) {
          origins.push(name);
        }
      });
      self.setData({
        loading: false,
        all: all,
        origins: origins,
        rural: (res[1] || []).map(function (r) {
          return Object.assign({}, r, {
            typeText: fmt.ruralType(r.resourceType),
            priceText: r.priceFrom ? fmt.money(r.priceFrom) + ' 起' : '价格电询',
            regionText: (r.county || '') + (r.town || '') + (r.village || '')
          });
        }),
        cacheTip: cache.fromNow(cache.savedAt('farmProducts'))
      });
      self.filter(TABS[self.data.activeKey].type, self.data.origin);
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  filter: function (type, origin) {
    var list = this.data.all.filter(function (p) {
      var okType = !type || p.productType === type;
      var okOrigin = !origin || p.county === origin || p.originPlace === origin;
      return okType && okOrigin;
    });
    this.setData({ products: list, activeKey: this.keyOf(type), origin: origin || '' });
  },

  keyOf: function (type) {
    return type || 0;
  },

  onTabTap: function (e) {
    var key = Number(e.currentTarget.dataset.key);
    var tab = TABS.filter(function (t) { return t.key === key; })[0] || TABS[0];
    this.setData({ activeKey: key });
    this.filter(tab.type, this.data.origin);
  },

  onOriginTap: function (e) {
    var origin = e.currentTarget.dataset.origin || '';
    var tab = TABS.filter(function (t) { return t.key === this.data.activeKey; }.bind(this))[0] || TABS[0];
    this.filter(tab.type, origin);
  },

  goProduct: function (e) {
    wx.navigateTo({ url: '/pages/productDetail/productDetail?id=' + e.currentTarget.dataset.id });
  },

  goRural: function (e) {
    wx.navigateTo({ url: '/pages/ruralDetail/ruralDetail?id=' + e.currentTarget.dataset.id });
  },

  goOrders: function () {
    wx.switchTab({ url: '/pages/me/me' });
  },

  onShareAppMessage: function () {
    return {
      title: '桂林乡村助农 · 农户直供特产与乡村体验',
      path: '/pages/farm/farm'
    };
  }
});