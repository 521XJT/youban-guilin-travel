var api = require('../../utils/request');
var fmt = require('../../utils/format');

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    productId: 0,
    product: null,
    quantity: 1,
    maxQuantity: 5,
    totalText: '￥0',
    commissionText: '￥0',
    ownerText: '￥0',
    favorited: false
  },

  onLoad: function (options) {
    var id = Number((options && options.id) || 0);
    this.setData({ productId: id, oldMode: getApp().globalData.oldMode });
    if (!id) {
      this.setData({ loading: false, error: '缺少商品编号' });
      return;
    }
    this.load();
    this.loadFavorite();
  },

  load: function () {
    var self = this;
    this.setData({ loading: true, error: '' });
    api.get('/trade/products/' + this.data.productId, null, { loading: false, cacheKey: 'product:' + this.data.productId })
      .then(function (p) {
        if (!p) {
          self.setData({ loading: false, error: '商品不存在' });
          return;
        }
        var max = Math.max(1, Math.min(5, Number(p.stock || 1)));
        self.setData({
          loading: false,
          product: Object.assign({}, p, {
            priceText: fmt.money(p.price),
            marketText: p.marketPrice ? fmt.money(p.marketPrice) : '',
            typeText: fmt.productType(p.productType),
            soldOut: p.stock === 0
          }),
          maxQuantity: max
        });
        self.computeAmount(1);
      }).catch(function (err) {
        self.setData({ loading: false, error: err.message });
      });
  },

  computeAmount: function (quantity) {
    var p = this.data.product;
    if (!p) {
      return;
    }
    var rate = Number(p.commissionRate || 0);
    var total = Number(p.price || 0) * quantity;
    var commission = total * rate;
    this.setData({
      quantity: quantity,
      totalText: fmt.money(total),
      commissionText: fmt.money(commission),
      ownerText: fmt.money(total - commission)
    });
  },

  onQuantityTap: function (e) {
    this.computeAmount(Number(e.currentTarget.dataset.q));
  },

  loadFavorite: function () {
    var self = this;
    api.get('/mini/favorites', {
      userId: getApp().globalData.userId,
      bizType: 2
    }, { loading: false }).then(function (list) {
      var hit = (list || []).some(function (f) { return Number(f.bizId) === Number(self.data.productId); });
      self.setData({ favorited: hit });
    }).catch(function () {});
  },

  toggleFavorite: function () {
    var self = this;
    var p = this.data.product;
    if (!p) {
      return;
    }
    if (this.data.favorited) {
      api.post('/mini/favorites/remove', {
        userId: getApp().globalData.userId, bizType: 2, bizId: p.id
      }).then(function () {
        self.setData({ favorited: false });
        getApp().toast('已取消收藏');
      }).catch(function () {});
      return;
    }
    api.post('/mini/favorites', {
      userId: getApp().globalData.userId, bizType: 2, bizId: p.id, bizName: p.productName
    }).then(function () {
      self.setData({ favorited: true });
      getApp().toast('已收藏商品');
    }).catch(function () {});
  },

  /** 下单：后端拆出农户与平台分成并写入区块链存证 */
  order: function () {
    var self = this;
    var p = this.data.product;
    if (!p || p.soldOut) {
      getApp().toast('该商品暂时缺货');
      return;
    }
    api.post('/trade/orders', {
      userId: getApp().globalData.userId,
      productId: p.id,
      quantity: this.data.quantity,
      contactName: '李女士',
      contactPhone: '13800000000',
      remark: '小程序助农下单'
    }).then(function (data) {
      var order = data.order || {};
      wx.showModal({
        title: '下单成功',
        content: '订单号 ' + order.orderNo
          + '\n实付 ' + fmt.money(order.payAmount)
          + '\n平台佣金 ' + fmt.money(order.commissionAmount)
          + '\n农户实收 ' + fmt.money(order.ownerAmount)
          + '\n\n关键交易记录已生成哈希，可上链校验。现在支付吗？',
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
      getApp().toast('支付成功，已完成交易存证');
      setTimeout(function () {
        wx.switchTab({ url: '/pages/me/me' });
      }, 1200);
    }).catch(function () {});
  },

  goFarm: function () {
    wx.switchTab({ url: '/pages/farm/farm' });
  },

  onShareAppMessage: function () {
    var p = this.data.product || {};
    return {
      title: p.productName ? (p.productName + ' · 桂林助农好物') : '桂林助农好物',
      path: '/pages/productDetail/productDetail?id=' + this.data.productId
    };
  }
});