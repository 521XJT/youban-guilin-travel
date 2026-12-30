var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

var TABS = [
  { key: 0, label: '全部' },
  { key: 2, label: '民宿' },
  { key: 3, label: '餐饮' },
  { key: 6, label: '游玩项目' },
  { key: 5, label: '门票' },
  { key: 4, label: '乡村体验' }
];

Page({
  data: {
    loading: true,
    oldMode: false,
    tabs: TABS,
    activeKey: 0,
    spots: [],
    spotId: 0,
    all: [],
    list: [],
    cacheTip: '',
    error: ''
  },

  onLoad: function () {
    this.setData({
      oldMode: getApp().globalData.oldMode,
      spotId: getApp().globalData.spotId,
      cacheTip: cache.fromNow(cache.savedAt('bookingProducts'))
    });
    this.load();
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  load: function (done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    Promise.all([
      api.get('/trade/products', { spotId: this.data.spotId || undefined }, { loading: false, cacheKey: 'bookingProducts' }),
      api.get('/scenic/spots', null, { loading: false, cacheKey: 'spots' }).catch(function () { return []; })
    ]).then(function (res) {
      var all = (res[0] || []).map(function (p) {
        return Object.assign({}, p, {
          priceText: fmt.money(p.price),
          typeText: fmt.productType(p.productType),
          soldOut: p.stock === 0
        });
      });
      self.setData({ all: all, spots: res[1] || [], loading: false });
      self.filter(self.data.activeKey);
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  filter: function (key) {
    var list = key === 0 ? this.data.all : this.data.all.filter(function (p) { return p.productType === key; });
    this.setData({ activeKey: key, list: list });
  },

  onTabTap: function (e) {
    this.filter(Number(e.currentTarget.dataset.key));
  },

  onSpotTap: function (e) {
    var id = Number(e.currentTarget.dataset.id);
    var spotId = this.data.spotId === id ? 0 : id;
    getApp().globalData.spotId = spotId || getApp().globalData.spotId;
    this.setData({ spotId: spotId });
    this.load();
  },

  order: function (e) {
    var product = e.currentTarget.dataset.product;
    if (product.soldOut) {
      getApp().toast('该服务暂时售罄');
      return;
    }
    var self = this;
    api.post('/trade/orders', {
      userId: getApp().globalData.userId,
      productId: product.id,
      quantity: 1,
      contactName: '李女士',
      contactPhone: '13800000000',
      remark: '小程序预订'
    }).then(function (data) {
      var order = data.order || {};
      wx.showModal({
        title: '预订成功',
        content: '订单号 ' + order.orderNo + '\n实付 ' + fmt.money(order.payAmount)
          + '\n履约方 ' + ((data.items || [])[0] ? data.items[0].ownerName : '')
          + '\n\n现在模拟支付吗？',
        confirmText: '去支付',
        cancelText: '稍后',
        success: function (res) {
          if (res.confirm) {
            self.pay(order.orderNo);
          } else {
            wx.switchTab({ url: '/pages/me/me' });
          }
        }
      });
    }).catch(function () {});
  },

  pay: function (orderNo) {
    api.post('/trade/orders/' + orderNo + '/pay').then(function () {
      getApp().toast('支付成功，已生成交易存证');
      setTimeout(function () {
        wx.switchTab({ url: '/pages/me/me' });
      }, 1200);
    }).catch(function () {});
  },

  goProduct: function (e) {
    wx.navigateTo({ url: '/pages/productDetail/productDetail?id=' + e.currentTarget.dataset.id });
  }
});