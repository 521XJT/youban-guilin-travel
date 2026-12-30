var api = require('../../utils/request');
var fmt = require('../../utils/format');

var PERSONA_FILTER = [
  { code: 0, label: '全部人群' },
  { code: 1, label: '普通游客' },
  { code: 2, label: '摄影' },
  { code: 3, label: '亲子' },
  { code: 4, label: '老年' },
  { code: 5, label: '徒步' }
];

var SORTS = [
  { code: '', label: '默认排序' },
  { code: 'price', label: '票价从低到高' },
  { code: 'climb', label: '爬升从低到高' }
];

Page({
  data: {
    loading: true,
    error: '',
    tab: 'spot',
    oldMode: false,
    weak: false,
    keyword: '',
    /** 景区列表 */
    spots: [],
    spotsView: [],
    /** 景点列表（服务端按人群 / 关键词 / 排序筛选） */
    attractions: [],
    personaFilters: PERSONA_FILTER,
    persona: 0,
    sorts: SORTS,
    sort: '',
    currentSpotId: 0
  },

  onLoad: function () {
    var app = getApp();
    this.setData({
      oldMode: app.globalData.oldMode,
      weak: app.globalData.weakNetwork,
      persona: app.globalData.persona || 0,
      currentSpotId: app.globalData.spotId
    });
    this.loadAll();
  },

  onShow: function () {
    var app = getApp();
    this.setData({ oldMode: app.globalData.oldMode, weak: app.globalData.weakNetwork });
  },

  onPullDownRefresh: function () {
    var self = this;
    this.loadAll(function () { wx.stopPullDownRefresh(); });
  },

  loadAll: function (done) {
    var self = this;
    this.setData({ loading: true, error: '' });
    Promise.all([
      api.get('/scenic/spots', null, { loading: false, cacheKey: 'spots' }),
      this.fetchAttractions()
    ]).then(function (res) {
      var spots = (res[0] || []).map(function (s, i) {
        return Object.assign({}, s, { cls: 'c' + ((i % 4) + 1) });
      });
      self.setData({ loading: false, spots: spots });
      self.applySpotFilter();
    }).catch(function (err) {
      self.setData({ loading: false, error: err.message });
    }).then(function () {
      if (done) { done(); }
    });
  },

  fetchAttractions: function () {
    var self = this;
    return api.get('/mini/attractions', {
      spotId: this.data.currentSpotId || undefined,
      persona: this.data.persona || undefined,
      keyword: this.data.keyword || undefined,
      sort: this.data.sort || undefined
    }, { loading: false, cacheKey: 'attractions:' + this.data.currentSpotId + ':' + this.data.persona }).then(function (list) {
      self.setData({
        attractions: (list || []).map(function (a, i) {
          return Object.assign({}, a, {
            cls: 'c' + ((i % 4) + 1),
            typeText: fmt.attrType(a.type),
            priceText: a.ticketPrice ? fmt.money(a.ticketPrice) : '免费',
            stayText: fmt.minutesText(a.suggestMinutes),
            diffText: fmt.difficulty(a.difficulty),
            personaTags: (a.suitablePersonas || []).slice(0, 3)
          });
        })
      });
    });
  },

  applySpotFilter: function () {
    var kw = (this.data.keyword || '').trim();
    var list = this.data.spots;
    if (kw) {
      list = list.filter(function (s) {
        return (s.spotName || '').indexOf(kw) >= 0
          || (s.regionName || '').indexOf(kw) >= 0
          || (s.address || '').indexOf(kw) >= 0;
      });
    }
    this.setData({ spotsView: list });
  },

  onTabTap: function (e) {
    this.setData({ tab: e.currentTarget.dataset.tab });
  },

  onKeywordInput: function (e) {
    this.setData({ keyword: e.detail.value });
    this.applySpotFilter();
  },

  /** 搜索/筛选变化后重新向服务端取景点列表 */
  onSearch: function () {
    this.applySpotFilter();
    if (this.data.tab === 'attr') {
      this.fetchAttractions();
    }
  },

  onPersonaTap: function (e) {
    this.setData({ persona: Number(e.currentTarget.dataset.code) });
    this.fetchAttractions();
  },

  onSortTap: function (e) {
    this.setData({ sort: e.currentTarget.dataset.code || '' });
    this.fetchAttractions();
  },

  pickSpot: function (e) {
    var id = Number(e.currentTarget.dataset.id);
    getApp().globalData.spotId = id;
    this.setData({ currentSpotId: id });
    this.fetchAttractions();
    getApp().toast('已切换景区，景点列表已更新');
  },

  goSpot: function (e) {
    var id = Number(e.currentTarget.dataset.id);
    getApp().globalData.spotId = id;
    wx.navigateTo({ url: '/pages/spotDetail/spotDetail?spotId=' + id });
  },

  goAttraction: function (e) {
    var item = e.currentTarget.dataset.item;
    var spotId = this.data.currentSpotId || getApp().globalData.spotId;
    wx.navigateTo({ url: '/pages/spotDetail/spotDetail?spotId=' + spotId + '&attractionId=' + item.id });
  },

  goRoute: function () {
    wx.switchTab({ url: '/pages/route/route' });
  },

  onShareAppMessage: function () {
    return { title: '桂林景区与景点查询 · 按人群筛选', path: '/pages/spot/spot' };
  }
});