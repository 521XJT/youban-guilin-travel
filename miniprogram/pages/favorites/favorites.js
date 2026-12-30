var api = require('../../utils/request');
var fmt = require('../../utils/format');

var TABS = [
  { key: 0, label: '全部' },
  { key: 1, label: '景区' },
  { key: 2, label: '助农商品' },
  { key: 3, label: '旅游路线' }
];

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    tabs: TABS,
    activeKey: 0,
    all: [],
    list: []
  },

  onLoad: function () {
    this.setData({ oldMode: getApp().globalData.oldMode });
    this.load();
  },

  onShow: function () {
    this.load();
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  load: function (done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    api.get('/mini/favorites', { userId: getApp().globalData.userId }, { loading: false }).then(function (list) {
      var all = (list || []).map(function (f) {
        return Object.assign({}, f, {
          typeText: f.bizType === 1 ? '景区' : f.bizType === 2 ? '助农商品' : '旅游路线',
          created: fmt.dateTime(f.createdAt)
        });
      });
      self.setData({ loading: false, all: all });
      self.filter(self.data.activeKey);
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  filter: function (key) {
    var list = key === 0 ? this.data.all : this.data.all.filter(function (f) { return f.bizType === key; });
    this.setData({ activeKey: key, list: list });
  },

  onTabTap: function (e) {
    this.filter(Number(e.currentTarget.dataset.key));
  },

  open: function (e) {
    var f = e.currentTarget.dataset.item;
    if (f.bizType === 1 && f.bizId) {
      wx.navigateTo({ url: '/pages/spotDetail/spotDetail?spotId=' + f.bizId });
    } else if (f.bizType === 2 && f.bizId) {
      wx.navigateTo({ url: '/pages/productDetail/productDetail?id=' + f.bizId });
    } else if (f.bizType === 3 && f.bizNo) {
      wx.navigateTo({ url: '/pages/routeDetail/routeDetail?routeNo=' + f.bizNo });
    } else {
      getApp().toast('该收藏暂不支持跳转');
    }
  },

  remove: function (e) {
    var self = this;
    var f = e.currentTarget.dataset.item;
    api.post('/mini/favorites/remove', {
      userId: getApp().globalData.userId,
      bizType: f.bizType,
      bizId: f.bizId,
      bizNo: f.bizNo
    }).then(function () {
      getApp().toast('已取消收藏');
      self.load();
    }).catch(function () {});
  }
});