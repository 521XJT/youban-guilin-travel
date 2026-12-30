var api = require('../../utils/request');
var fmt = require('../../utils/format');
var cache = require('../../utils/cache');

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    weak: false,
    user: null,
    wxUser: null,
    avatarText: '游',
    displayName: '微信游客',
    counts: { orders: 0, unpaid: 0, routes: 0, favorites: 0, feedback: 0 },
    orders: [],
    cacheInfo: { count: 0, kb: 0 },
    cacheKeys: []
  },

  onShow: function () {
    var app = getApp();
    this.setData({
      oldMode: app.globalData.oldMode,
      weak: app.globalData.weakNetwork,
      wxUser: app.globalData.wxUser
    });
    this.refreshCache();
    this.load();
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  /** 微信一键登录：wx.login 拿 code，后端派发稳定的游客账号 */
  login: function () {
    var self = this;
    wx.login({
      success: function (res) {
        var code = res.code || ('demo' + getApp().globalData.userId);
        self.doLogin(code);
      },
      fail: function () {
        self.doLogin('demo' + getApp().globalData.userId);
      }
    });
  },

  doLogin: function (code) {
    var self = this;
    // 有 getUserProfile 就顺便拿昵称头像，没有就只用 code 建账号
    if (wx.getUserProfile) {
      wx.getUserProfile({
        desc: '用于展示您的昵称与头像',
        success: function (res) {
          var info = res.userInfo || {};
          self.submitLogin(code, info.nickName, info.avatarUrl);
        },
        fail: function () {
          self.submitLogin(code, '', '');
        }
      });
      return;
    }
    this.submitLogin(code, '', '');
  },

  submitLogin: function (code, nickname, avatarUrl) {
    var self = this;
    api.post('/mini/login', { code: code, nickname: nickname, avatarUrl: avatarUrl }).then(function (data) {
      var app = getApp();
      app.globalData.userId = data.userId;
      app.globalData.wxUser = data.user || { nickname: data.nickname, avatarUrl: data.avatarUrl };
      cache.put('wxUser', { userId: data.userId, nickname: data.nickname || '微信游客', avatarUrl: data.avatarUrl });
      self.setData({ wxUser: app.globalData.wxUser });
      getApp().toast('登录成功，欢迎 ' + (data.nickname || '微信游客'));
      self.load();
    }).catch(function () {});
  },

  logout: function () {
    var self = this;
    wx.showModal({
      title: '退出登录',
      content: '退出后将回到演示游客账号，本地缓存不受影响。',
      success: function (res) {
        if (!res.confirm) { return; }
        var app = getApp();
        app.globalData.userId = 1;
        app.globalData.wxUser = null;
        cache.remove('wxUser');
        self.setData({ wxUser: null });
        self.load();
      }
    });
  },

  load: function (done) {
    var self = this;
    var userId = getApp().globalData.userId;
    this.setData({ loading: true, error: '' });
    Promise.all([
      api.get('/user/' + userId, null, { loading: false }).catch(function () { return null; }),
      api.get('/trade/orders/mine', { userId: userId, page: 1, size: 10 }, { loading: false }),
      api.get('/route/mine', { userId: userId, page: 1, size: 1 }, { loading: false }).catch(function () { return { total: 0 }; }),
      api.get('/mini/favorites', { userId: userId }, { loading: false }).catch(function () { return []; }),
      api.get('/mini/feedback', { userId: userId }, { loading: false }).catch(function () { return []; })
    ]).then(function (res) {
      var user = res[0];
      var orders = ((res[1] && res[1].records) || []).map(function (view) {
        var order = view.order || {};
        var status = fmt.orderStatus(order.orderStatus);
        var item = (view.items || [])[0] || {};
        return {
          orderNo: order.orderNo,
          statusText: status.text,
          statusCls: status.cls,
          payable: !!status.payable,
          payAmount: fmt.money(order.payAmount),
          commission: fmt.money(order.commissionAmount),
          productName: item.productName || '服务预订',
          ownerName: item.ownerName,
          quantity: item.quantity,
          created: fmt.dateTime(order.createdAt)
        };
      });
      var routeTotal = (res[2] && res[2].total) || 0;
      var favTotal = (res[3] || []).length;
      var fbTotal = (res[4] || []).length;
      var nickname = (user && user.nickname) || (self.data.wxUser && self.data.wxUser.nickname) || '微信游客';

      self.setData({
        loading: false,
        user: user,
        displayName: nickname,
        avatarText: String(nickname).slice(0, 1),
        orders: orders,
        counts: {
          orders: (res[1] && res[1].total) || orders.length,
          unpaid: orders.filter(function (o) { return o.statusText === '待付款'; }).length,
          routes: routeTotal,
          favorites: favTotal,
          feedback: fbTotal
        }
      });
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  pay: function (e) {
    var self = this;
    api.post('/trade/orders/' + e.currentTarget.dataset.no + '/pay').then(function () {
      getApp().toast('支付成功，已完成交易存证');
      self.load();
    }).catch(function () {});
  },

  cancel: function (e) {
    var self = this;
    var orderNo = e.currentTarget.dataset.no;
    wx.showModal({
      title: '取消订单',
      content: '确定要取消订单 ' + orderNo + ' 吗？已支付订单会自动生成退款单，管理员在后台审核。',
      success: function (res) {
        if (!res.confirm) { return; }
        api.post('/trade/orders/' + orderNo + '/cancel', null, { reason: '用户在小程序取消' }).then(function () {
          getApp().toast('订单已取消');
          self.load();
        }).catch(function () {});
      }
    });
  },

  goOrdersAll: function () {
    wx.switchTab({ url: '/pages/me/me' });
  },

  goMyRoutes: function () {
    wx.navigateTo({ url: '/pages/myRoutes/myRoutes' });
  },

  goFavorites: function () {
    wx.navigateTo({ url: '/pages/favorites/favorites' });
  },

  goFeedback: function () {
    wx.navigateTo({ url: '/pages/feedback/feedback' });
  },

  goAgent: function () {
    wx.navigateTo({ url: '/pages/agent/agent' });
  },

  /** 恢复被长按隐藏的悬浮球 */
  showBall: function () {
    cache.remove('ballHidden');
    getApp().toast('悬浮球已恢复，可在任意页面拖动 桂小智');
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  goFarm: function () {
    wx.switchTab({ url: '/pages/farm/farm' });
  },

  /** 老年模式：放大字体、精简操作 */
  toggleOldMode: function () {
    var app = getApp();
    var on = !app.globalData.oldMode;
    app.setOldMode(on);
    this.setData({ oldMode: on });
    getApp().toast(on ? '已开启老年模式：字体放大、操作简化' : '已关闭老年模式');
  },

  toggleNetwork: function () {
    var app = getApp();
    var weak = !app.globalData.weakNetwork;
    app.globalData.weakNetwork = weak;
    this.setData({ weak: weak });
    getApp().toast(weak ? '已模拟山区弱网' : '网络已恢复正常');
  },

  refreshCache: function () {
    var info = cache.info();
    this.setData({ cacheInfo: info, cacheKeys: info.keys || [] });
  },

  clearCache: function () {
    var self = this;
    wx.showModal({
      title: '清除离线缓存',
      content: '将清除路线、景区资料、商品与离线包缓存（不影响订单与收藏，它们存在服务器）。',
      success: function (res) {
        if (!res.confirm) { return; }
        var count = cache.clearAll();
        self.refreshCache();
        getApp().toast('已清除 ' + count + ' 项缓存');
      }
    });
  },

  privacy: function () {
    wx.showModal({
      title: '隐私说明',
      content: '1) 仅在您授权后保存微信昵称与头像，手机号等敏感信息脱敏存储；\n2) 订单等关键数据生成哈希摘要做区块链存证，防篡改；\n3) 定位仅用于景区客流统计与路线规划，不做个体追踪；\n4) 后台按角色分级授权访问数据，并记录操作日志。',
      showCancel: false,
      confirmText: '我知道了'
    });
  },

  onShareAppMessage: function () {
    return { title: '桂林智慧旅游 · 游客端', path: '/pages/index/index' };
  }
});