/**
 * 智慧出行助手：把后端的三项智能能力搬到游客端。
 *   ① 出行建议：实时客流 + 当日预测 → 先去哪、几点去、几点避开；
 *   ② 人群方案对比：同一个景区，亲子 / 银发 / 摄影三套差异化路线；
 *   ③ 行程体检：检查自排行程的时间冲突、赶路时间、高峰时段与闭园越界。
 */
var api = require('../../utils/request');
var app = getApp();

Page({
  data: {
    spots: [],
    spotIndex: 0,
    spotId: 0,
    advice: null,
    personalize: null,
    check: null,
    itinerary: [],
    loading: false,
    today: ''
  },

  onLoad: function () {
    var d = new Date();
    this.setData({
      today: d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2) + '-' + ('0' + d.getDate()).slice(-2)
    });
    this.loadSpots();
    // 默认示例行程：和页面上可以直接改的两个参数一致，打开即可看到体检效果
    this.setData({
      itinerary: [
        { spotId: 4, spotName: '遇龙河', date: this.data.today, arriveHour: 9, stayHours: 3 },
        { spotId: 3, spotName: '龙脊梯田', date: this.data.today, arriveHour: 11, stayHours: 3 },
        { spotId: 1, spotName: '象鼻山', date: this.data.today, arriveHour: 17, stayHours: 3 }
      ]
    });
  },

  onShow: function () {
    if (this.data.spotId) {
      this.loadAdvice();
    }
  },

  loadSpots: function () {
    var that = this;
    api.get('/mini/home', { bannerLimit: 5 }).then(function (home) {
      var spots = (home && home.hotSpots) || [];
      if (!spots.length) {
        return;
      }
      that.setData({
        spots: spots,
        spotIndex: 0,
        spotId: spots[0].spotId || spots[0].id
      }, function () {
        that.loadAdvice();
        that.loadPersonalize();
      });
    }).catch(function () { /* 首页接口失败时保持空态 */ });
  },

  onSpotChange: function (e) {
    var idx = Number(e.detail.value);
    var spot = this.data.spots[idx];
    this.setData({
      spotIndex: idx,
      spotId: spot.spotId || spot.id
    }, this.loadAdvice);
  },

  loadAdvice: function () {
    var that = this;
    this.setData({ loading: true });
    api.get('/mini/travel-advice', { spotId: this.data.spotId, date: this.data.today })
      .then(function (data) {
        that.setData({ advice: data, loading: false });
      })
      .catch(function () { that.setData({ loading: false }); });
  },

  loadPersonalize: function () {
    var that = this;
    api.get('/mini/personalize', {
      userId: app.globalData.userId || 1,
      spotId: this.data.spotId,
      date: this.data.today,
      avoidCrowd: true
    }).then(function (data) {
      that.setData({ personalize: data });
    }).catch(function () { /* 忽略 */ });
  },

  // 行程体检：小时数用 +/- 调整，改完点「重新体检」
  adjustHour: function (e) {
    var idx = Number(e.currentTarget.dataset.index);
    var delta = Number(e.currentTarget.dataset.delta);
    var list = this.data.itinerary.slice();
    list[idx].arriveHour = Math.max(6, Math.min(20, list[idx].arriveHour + delta));
    this.setData({ itinerary: list, check: null });
  },

  adjustStay: function (e) {
    var idx = Number(e.currentTarget.dataset.index);
    var delta = Number(e.currentTarget.dataset.delta);
    var list = this.data.itinerary.slice();
    list[idx].stayHours = Math.max(1, Math.min(6, list[idx].stayHours + delta));
    this.setData({ itinerary: list, check: null });
  },

  runCheck: function () {
    var that = this;
    this.setData({ loading: true });
    api.post('/mini/itinerary/check', { items: this.data.itinerary })
      .then(function (data) {
        that.setData({ check: data, loading: false });
      })
      .catch(function () { that.setData({ loading: false }); });
  }
});
