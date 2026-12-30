var api = require('../../utils/request');
var fmt = require('../../utils/format');

Page({
  data: {
    loading: true,
    error: '',
    oldMode: false,
    notice: null
  },

  onLoad: function (options) {
    var id = Number((options && options.id) || 0);
    this.setData({ oldMode: getApp().globalData.oldMode });
    if (!id) {
      this.setData({ loading: false, error: '缺少公告编号' });
      return;
    }
    this.load(id);
  },

  load: function (id) {
    var self = this;
    api.get('/content/articles/' + id, null, { loading: false, cacheKey: 'notice:' + id }).then(function (a) {
      if (!a) {
        self.setData({ loading: false, error: '公告不存在' });
        return;
      }
      self.setData({
        loading: false,
        notice: Object.assign({}, a, {
          categoryText: fmt.articleCategory(a.category),
          published: fmt.dateTime(a.publishedAt),
          body: a.content || a.summary || '暂无正文内容'
        })
      });
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    });
  },

  onShareAppMessage: function () {
    var n = this.data.notice || {};
    return {
      title: n.title || '桂林智慧旅游公告',
      path: '/pages/notice/notice?id=' + (n.id || '')
    };
  }
});