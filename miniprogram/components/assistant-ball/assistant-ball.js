var cache = require('../../utils/cache');

var POS_KEY = 'ballPos';
var BALL_W = 150;   // 悬浮球本体宽（px，含内边距）
var BALL_H = 56;

Component({
  options: {
    // 允许外部页面通过 class 调整层级
    addGlobalClass: true
  },

  properties: {
    /** 页面可通过 name 覆盖显示名 */
    name: { type: String, value: '桂小智' }
  },

  data: {
    x: 0,
    y: 0,
    show: true,
    moving: false
  },

  lifetimes: {
    attached: function () {
      var info = wx.getSystemInfoSync ? wx.getSystemInfoSync() : { windowWidth: 375, windowHeight: 667 };
      this.windowWidth = info.windowWidth;
      this.windowHeight = info.windowHeight;
      if (cache.get('ballHidden')) {
        this.setData({ show: false });
        return;
      }
      var saved = cache.get(POS_KEY);
      var maxX = this.windowWidth - BALL_W - 8;
      var maxY = this.windowHeight - BALL_H - 60;
      var x = saved && typeof saved.x === 'number' ? saved.x : maxX;
      var y = saved && typeof saved.y === 'number' ? saved.y : Math.round(this.windowHeight * 0.62);
      this.setData({
        x: Math.min(Math.max(x, 4), maxX),
        y: Math.min(Math.max(y, 60), maxY)
      });
    }
  },

  methods: {
    onTouchStart: function (e) {
      var t = e.touches && e.touches[0];
      this.startPoint = t ? { x: t.clientX, y: t.clientY } : null;
      this.moved = 0;
    },

    /** movable-view 位置变化：记录位移，用于区分「拖动」和「点击」 */
    onChange: function (e) {
      var d = e.detail;
      if (this.startPoint && this.lastPoint) {
        this.moved += Math.abs(d.x - this.lastPoint.x) + Math.abs(d.y - this.lastPoint.y);
      }
      this.lastPoint = { x: d.x, y: d.y };
      this.setData({ x: d.x, y: d.y });
    },

    onTouchEnd: function () {
      this.lastPoint = null;
      // 位移很小视为点击，打开智能体对话
      if (this.moved < 10) {
        wx.navigateTo({
          url: '/pages/agent/agent',
          fail: function () {
            wx.showToast({ title: '智能助手打开失败', icon: 'none' });
          }
        });
      } else {
        cache.put(POS_KEY, { x: this.data.x, y: this.data.y }, 30 * 24 * 60 * 60 * 1000);
      }
      this.startPoint = null;
      this.moved = 0;
    },

    /** 长按可临时隐藏，避免挡住内容 */
    onLongPress: function () {
      var self = this;
      wx.showModal({
        title: '隐藏智能助手',
        content: '隐藏后可在「我的 → 智能旅游助手」重新进入，或在设置里恢复悬浮球。',
        confirmText: '隐藏',
        cancelText: '取消',
        success: function (res) {
          if (res.confirm) {
            self.setData({ show: false });
            cache.put('ballHidden', true, 30 * 24 * 60 * 60 * 1000);
          }
        }
      });
    }
  }
});