var api = require('../../utils/request');
var cache = require('../../utils/cache');

/** 演示用的快捷提问，点一下就能触发对应能力 */
var QUICK = [
  '你能做什么？',
  '象鼻山门票多少钱',
  '推荐适合亲子的景点',
  '推荐遇龙河附近的民宿',
  '帮我规划桂林3天2000元的行程',
  '现在遇龙河人多吗'
];

Page({
  data: {
    oldMode: false,
    weak: false,
    sessionNo: '',
    input: '',
    sending: false,
    quick: QUICK,
    messages: []
  },

  onLoad: function () {
    var app = getApp();
    this.setData({
      oldMode: app.globalData.oldMode,
      weak: app.globalData.weakNetwork,
      sessionNo: cache.get('agentSessionNo') || ''
    });
    this.greet();
  },

  onShow: function () {
    this.setData({ oldMode: getApp().globalData.oldMode, weak: getApp().globalData.weakNetwork });
  },

  /** 首次进入给一句引导，并加载能力清单 */
  greet: function () {
    var self = this;
    api.get('/mini/agent/tools', null, { loading: false }).then(function (tools) {
      var names = (tools || []).map(function (t) { return t.name; }).slice(0, 6);
      self.push('assistant', '你好，我是桂林智慧旅游平台的智能助手，可以帮你：'
        + names.join('、') + '。\n数据全部来自平台自己的景点、民宿、路线与订单库，查不到的我会如实告诉你。', {
        intentLabel: '能力引导',
        provider: '系统',
        grounded: true
      });
    }).catch(function () {
      self.push('assistant', '你好，我是桂林智慧旅游平台的智能助手，可以帮你查景点门票、推荐景点、找民宿、看客流、规划行程。', {
        intentLabel: '能力引导', provider: '系统', grounded: true
      });
    });
  },

  push: function (role, content, meta) {
    var messages = this.data.messages.slice();
    messages.push({
      role: role,
      content: content,
      meta: meta || null,
      id: 'm' + Date.now() + Math.floor(Math.random() * 1000)
    });
    this.setData({ messages: messages });
    this.scrollToBottom();
  },

  scrollToBottom: function () {
    wx.createSelectorQuery().select('#msgList').boundingClientRect(function () {}).exec();
  },

  onInput: function (e) {
    this.setData({ input: e.detail.value });
  },

  onQuickTap: function (e) {
    this.setData({ input: e.currentTarget.dataset.q });
    this.send();
  },

  send: function () {
    var self = this;
    var text = (this.data.input || '').trim();
    if (!text) {
      getApp().toast('请先输入问题');
      return;
    }
    if (this.data.sending) {
      return;
    }
    this.setData({ sending: true, input: '' });
    this.push('user', text);

    api.post('/mini/agent/chat', {
      sessionNo: this.data.sessionNo || undefined,
      message: text,
      userId: getApp().globalData.userId,
      personaName: getApp().globalData.personaName
    }, null, { loading: false }).then(function (res) {
      if (res.sessionNo) {
        self.setData({ sessionNo: res.sessionNo });
        cache.put('agentSessionNo', res.sessionNo, 24 * 60 * 60 * 1000);
      }
      self.push('assistant', res.answer, {
        intentLabel: res.intentLabel,
        provider: res.provider,
        grounded: res.grounded,
        groundingMessage: res.groundingMessage,
        blocked: res.blocked,
        tableColumns: res.tableColumns,
        tableRows: (res.tableRows || []).slice(0, 5),
        suggestions: res.suggestions
      });
      self.setData({ sending: false });
    }).catch(function (err) {
      self.push('assistant', '抱歉，智能体暂时不可用：' + err.message, {
        intentLabel: '异常', grounded: true, provider: '系统'
      });
      self.setData({ sending: false });
    });
  },

  /** 点建议问题直接继续追问 */
  onSuggestTap: function (e) {
    this.setData({ input: e.currentTarget.dataset.q });
    this.send();
  },

  /** 重置会话：清掉会话编号，开始新的上下文 */
  resetSession: function () {
    var self = this;
    wx.showModal({
      title: '开始新对话',
      content: '会清除当前对话上下文（例如已记住的天数、预算、景点）。',
      success: function (r) {
        if (!r.confirm) { return; }
        self.setData({ sessionNo: '', messages: [] });
        cache.remove('agentSessionNo');
        self.greet();
      }
    });
  },

  onShareAppMessage: function () {
    return { title: '桂林智慧旅游 · 智能旅游助手', path: '/pages/index/index' };
  }
});