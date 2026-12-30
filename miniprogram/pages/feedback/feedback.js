var api = require('../../utils/request');
var fmt = require('../../utils/format');

var TYPES = [
  { code: 1, label: '投诉' },
  { code: 2, label: '建议' },
  { code: 3, label: '故障报修' },
  { code: 4, label: '咨询' }
];

Page({
  data: {
    loading: true,
    submitting: false,
    oldMode: false,
    types: TYPES,
    fbType: 2,
    content: '',
    contact: '',
    list: [],
    error: ''
  },

  onLoad: function () {
    this.setData({ oldMode: getApp().globalData.oldMode });
    this.load();
  },

  onPullDownRefresh: function () {
    var self = this;
    this.load(function () { wx.stopPullDownRefresh(); });
  },

  load: function (done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    api.get('/mini/feedback', { userId: getApp().globalData.userId }, { loading: false }).then(function (list) {
      self.setData({
        loading: false,
        list: (list || []).map(function (f) {
          return Object.assign({}, f, {
            typeText: f.fbType === 1 ? '投诉' : f.fbType === 2 ? '建议' : f.fbType === 3 ? '故障报修' : '咨询',
            statusText: f.status === 2 ? '已回复' : f.status === 1 ? '处理中' : '待处理',
            statusCls: f.status === 2 ? 'badge-ok' : f.status === 1 ? 'badge-warn' : 'badge-plain',
            created: fmt.dateTime(f.createdAt),
            replyContent: f.reply,
            replied: fmt.dateTime(f.handledAt)
          });
        })
      });
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  onTypeTap: function (e) {
    this.setData({ fbType: Number(e.currentTarget.dataset.code) });
  },

  onContentInput: function (e) {
    this.setData({ content: e.detail.value });
  },

  onContactInput: function (e) {
    this.setData({ contact: e.detail.value });
  },

  /** 提交后写入 MySQL，管理员在「系统管理 → 用户反馈」里看到并回复 */
  submit: function () {
    if (this.data.submitting) {
      return;
    }
    if (!this.data.content.trim()) {
      getApp().toast('请先填写反馈内容');
      return;
    }
    var self = this;
    this.setData({ submitting: true });
    api.post('/mini/feedback', {
      userId: getApp().globalData.userId,
      fbType: this.data.fbType,
      content: this.data.content,
      contact: this.data.contact,
      spotId: getApp().globalData.spotId
    }).then(function () {
      getApp().toast('反馈已提交，管理员会尽快回复');
      self.setData({ submitting: false, content: '', contact: '' });
      self.load();
    }).catch(function () {
      self.setData({ submitting: false });
    });
  }
});