/**
 * 离线缓存工具（对应方案里的「山区弱网适配」）。
 *
 * 路线、景区资料、商品、离线包都能写进本地 Storage，
 * 断网或信号弱时页面优先读缓存，网络恢复后自动刷新覆盖。
 */
var PREFIX = 'glt:';

function keyOf(name) {
  return PREFIX + name;
}

/** 写入缓存，ttl 单位毫秒，默认 24 小时 */
function put(name, data, ttl) {
  try {
    wx.setStorageSync(keyOf(name), {
      savedAt: Date.now(),
      ttl: ttl || 24 * 60 * 60 * 1000,
      data: data
    });
    return true;
  } catch (e) {
    console.warn('[cache] 写入失败 ' + name, e);
    return false;
  }
}

/** 读取缓存，过期返回 null */
function get(name) {
  try {
    var box = wx.getStorageSync(keyOf(name));
    if (!box || !box.data) {
      return null;
    }
    if (box.ttl && Date.now() - box.savedAt > box.ttl) {
      return null;
    }
    return box.data;
  } catch (e) {
    return null;
  }
}

/** 读取缓存的保存时间，用于页面展示「缓存于 x 分钟前」 */
function savedAt(name) {
  try {
    var box = wx.getStorageSync(keyOf(name));
    return box ? box.savedAt : 0;
  } catch (e) {
    return 0;
  }
}

function remove(name) {
  try {
    wx.removeStorageSync(keyOf(name));
    return true;
  } catch (e) {
    return false;
  }
}

function has(name) {
  return !!get(name);
}

/** 业务缓存键名列表（去掉前缀） */
function keys() {
  try {
    return (wx.getStorageInfoSync().keys || [])
      .filter(function (k) { return k.indexOf(PREFIX) === 0; })
      .map(function (k) { return k.slice(PREFIX.length); });
  } catch (e) {
    return [];
  }
}

/** 缓存概览：条目数与占用体积（不带前缀的内部键也算进占用） */
function info() {
  try {
    var storage = wx.getStorageInfoSync();
    return {
      count: keys().length,
      keys: keys(),
      kb: storage.currentSize || 0,
      limitKb: storage.limitSize || 0
    };
  } catch (e) {
    return { count: 0, keys: [], kb: 0, limitKb: 0 };
  }
}

/** 只清除本平台的业务缓存，不动其它 Storage */
function clearAll() {
  keys().forEach(function (k) { remove(k); });
  return keys().length;
}

/** 相对时间文案：刚刚 / x 分钟前 / x 小时前 */
function fromNow(ts) {
  if (!ts) {
    return '未缓存';
  }
  var diff = Date.now() - ts;
  if (diff < 60 * 1000) {
    return '刚刚';
  }
  if (diff < 60 * 60 * 1000) {
    return Math.floor(diff / 60000) + ' 分钟前';
  }
  if (diff < 24 * 60 * 60 * 1000) {
    return Math.floor(diff / 3600000) + ' 小时前';
  }
  return Math.floor(diff / 86400000) + ' 天前';
}

module.exports = {
  PREFIX: PREFIX,
  put: put,
  get: get,
  savedAt: savedAt,
  remove: remove,
  has: has,
  keys: keys,
  info: info,
  clearAll: clearAll,
  fromNow: fromNow
};