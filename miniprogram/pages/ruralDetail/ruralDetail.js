var api = require('../../utils/request');
var fmt = require('../../utils/format');

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    resource: null,
    products: []
  },

  onLoad: function (options) {
    var id = Number((options && options.id) || 0);
    this.setData({ oldMode: getApp().globalData.oldMode });
    if (!id) {
      this.setData({ loading: false, error: '缺少点位编号' });
      return;
    }
    this.load(id);
  },

  load: function (id) {
    var self = this;
    api.get('/content/rural-resources', null, { loading: false, cacheKey: 'rural' }).then(function (list) {
      var resource = (list || []).filter(function (r) { return Number(r.id) === id; })[0];
      if (!resource) {
        self.setData({ loading: false, error: '乡村点位不存在或已下架' });
        return;
      }
      // 同一区县的农户直供商品，作为该点位的关联好物
      return api.get('/trade/products', { farmerDirect: 1 }, { loading: false, cacheKey: 'farmProducts' })
        .then(function (products) {
          var relate = (products || []).filter(function (p) {
            return (resource.county && p.county === resource.county)
              || (resource.village && p.village === resource.village);
          }).slice(0, 6).map(function (p) {
            return Object.assign({}, p, { priceText: fmt.money(p.price) });
          });
          self.setData({
            loading: false,
            products: relate,
            resource: Object.assign({}, resource, {
              typeText: fmt.ruralType(resource.resourceType),
              priceText: resource.priceFrom ? fmt.money(resource.priceFrom) + ' 起' : '价格电询',
              regionText: (resource.county || '') + (resource.town || '') + (resource.village || '')
            })
          });
        });
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    });
  },

  goProduct: function (e) {
    wx.navigateTo({ url: '/pages/productDetail/productDetail?id=' + e.currentTarget.dataset.id });
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  goRural: function () {
    wx.switchTab({ url: '/pages/farm/farm' });
  },

  onShareAppMessage: function () {
    var r = this.data.resource || {};
    return {
      title: r.resourceName ? (r.resourceName + ' · 桂林乡村旅游') : '桂林乡村旅游',
      path: '/pages/ruralDetail/ruralDetail?id=' + (r.id || '')
    };
  }
});