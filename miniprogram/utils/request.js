/**
 * 后端接口封装。
 *
 * 后端统一返回 { code, message, data, timestamp }，这里统一拆包：
 *   - code === 200  → resolve(data)，并按需写入离线缓存
 *   - 其它 code      → 弹提示并 reject（业务失败）
 *   - 网络错误       → 有缓存就用缓存（弱网降级），否则弹提示并 reject
 *
 * options:
 *   method / params / data   常规请求参数
 *   loading / loadingText    是否显示加载中
 *   cacheKey                 传入后成功写入本地缓存，失败自动降级读缓存
 *   cacheFirst               强制优先读缓存（老年模式或用户手动开启弱网时用）
 */
var config = require('../config');
var cache = require('./cache');

function buildUrl(path, params) {
  var url = config.BASE_URL + path;
  if (!params) {
    return url;
  }
  var parts = [];
  Object.keys(params).forEach(function (key) {
    var value = params[key];
    if (value !== undefined && value !== null && value !== '') {
      parts.push(encodeURIComponent(key) + '=' + encodeURIComponent(value));
    }
  });
  return parts.length ? url + '?' + parts.join('&') : url;
}

function isWeak() {
  try {
    return !!(getApp() && getApp().globalData.weakNetwork);
  } catch (e) {
    return false;
  }
}

function request(path, options) {
  var opt = options || {};
  var method = opt.method || 'GET';
  var url = buildUrl(path, opt.params);

  // 弱网模式：能读缓存就直接返回，避免白屏
  if (opt.cacheKey && (opt.cacheFirst || isWeak())) {
    var local = cache.get(opt.cacheKey);
    if (local) {
      wx.showToast({ title: '已读取离线缓存', icon: 'none', duration: 1500 });
      return Promise.resolve(local);
    }
  }

  if (opt.loading !== false) {
    wx.showLoading({ title: opt.loadingText || '加载中', mask: true });
  }

  return new Promise(function (resolve, reject) {
    wx.request({
      url: url,
      method: method,
      data: opt.data,
      header: { 'Content-Type': 'application/json' },
      timeout: 15000,
      success: function (res) {
        var body = res.data || {};
        if (body.code === 200) {
          if (opt.cacheKey) {
            cache.put(opt.cacheKey, body.data, opt.cacheTtl);
          }
          resolve(body.data);
          return;
        }
        var message = body.message || ('接口返回异常 code=' + body.code);
        wx.showToast({ title: message, icon: 'none', duration: 2600 });
        reject(new Error(message));
      },
      fail: function (err) {
        // 弱网降级：有缓存就让页面先跑起来
        if (opt.cacheKey) {
          var cached = cache.get(opt.cacheKey);
          if (cached) {
            wx.showToast({ title: '网络不佳，已用离线缓存', icon: 'none', duration: 2200 });
            resolve(cached);
            return;
          }
        }
        var message = '连不上后端 ' + config.BASE_URL;
        console.error('[request] ' + url, err);
        wx.showToast({ title: message, icon: 'none', duration: 3000 });
        reject(new Error(message));
      },
      complete: function () {
        if (opt.loading !== false) {
          wx.hideLoading();
        }
      }
    });
  });
}

module.exports = {
  get: function (path, params, options) {
    return request(path, Object.assign({}, options, { method: 'GET', params: params }));
  },
  post: function (path, data, params, options) {
    return request(path, Object.assign({}, options, { method: 'POST', data: data, params: params }));
  },
  raw: request,
  buildUrl: buildUrl
};