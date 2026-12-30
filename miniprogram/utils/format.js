/** 展示层格式化：金额、时间、枚举文案 */

function money(value) {
  var num = Number(value || 0);
  return '￥' + (num % 1 === 0 ? num.toFixed(0) : num.toFixed(2));
}

function dateTime(value) {
  if (!value) {
    return '—';
  }
  return String(value).replace('T', ' ').slice(0, 16);
}

function hhmm(value) {
  return value ? String(value).slice(0, 5) : '';
}

function minutesText(value) {
  var m = Number(value || 0);
  if (!m) {
    return '—';
  }
  return m >= 60 ? (Math.floor(m / 60) + ' 小时' + (m % 60 ? (m % 60) + ' 分' : '')) : (m + ' 分钟');
}

var CROWD = {
  1: { text: '人流较低', cls: 'badge-ok', level: 1 },
  2: { text: '人流适中', cls: 'badge-river', level: 2 },
  3: { text: '人流偏高', cls: 'badge-warn', level: 3 },
  4: { text: '人流拥挤', cls: 'badge-bad', level: 4 }
};

var ORDER_STATUS = {
  0: { text: '待付款', cls: 'badge-warn', payable: true },
  1: { text: '待接单', cls: 'badge-warn' },
  2: { text: '待出行', cls: 'badge-river' },
  3: { text: '服务中', cls: 'badge-river' },
  4: { text: '已完成', cls: 'badge-ok' },
  5: { text: '已取消', cls: 'badge-plain' },
  6: { text: '已退款', cls: 'badge-bad' }
};

var PRODUCT_TYPE = {
  1: '农特产品',
  2: '民宿房型',
  3: '餐饮套餐',
  4: '乡村体验',
  5: '景区门票',
  6: '游玩项目'
};

var TRANSPORT = { 1: '步行', 2: '接驳车', 3: '竹筏/游船', 4: '骑行', 5: '自驾' };

/** 人群标签：与后端 MiniAppService.PERSONA_NAMES 一致 */
var PERSONA = {
  1: '普通游客',
  2: '摄影爱好者',
  3: '亲子家庭',
  4: '老年游客',
  5: '徒步爱好者'
};

/** 咨询 / 公告分类 */
var ARTICLE_CATEGORY = { 1: '景区公告', 2: '客流提示', 3: '乡村文旅', 4: '出行提示', 5: '活动推广' };

/** 乡村旅游资源类型 */
var RURAL_TYPE = { 1: '农事体验', 2: '非遗手作', 3: '乡村民宿', 4: '采摘园', 5: '农产品基地' };

/** 景点类型 */
var ATTR_TYPE = { 1: '自然景观', 2: '人文古迹', 3: '体验项目', 4: '餐饮', 5: '住宿', 6: '观景机位' };

var DIFFICULTY = { 1: '轻松', 2: '较轻松', 3: '中等', 4: '偏难', 5: '高强度' };

/** 出行偏好：小程序端勾选后拼进算法偏好权重 */
var PREFERENCE = [
  { code: 'nature', label: '自然风光' },
  { code: 'culture', label: '人文古迹' },
  { code: 'food', label: '美食' },
  { code: 'rural', label: '乡村打卡' }
];

module.exports = {
  money: money,
  dateTime: dateTime,
  hhmm: hhmm,
  minutesText: minutesText,
  PREFERENCE: PREFERENCE,
  personaName: function (code) {
    return PERSONA[code] || '普通游客';
  },
  crowd: function (level) {
    return CROWD[level] || CROWD[2];
  },
  orderStatus: function (status) {
    return ORDER_STATUS[status] || ORDER_STATUS[0];
  },
  productType: function (type) {
    return PRODUCT_TYPE[type] || '其它';
  },
  transport: function (mode) {
    return TRANSPORT[mode] || '步行';
  },
  articleCategory: function (c) {
    return ARTICLE_CATEGORY[c] || '出行提示';
  },
  ruralType: function (t) {
    return RURAL_TYPE[t] || '农事体验';
  },
  attrType: function (t) {
    return ATTR_TYPE[t] || '自然景观';
  },
  difficulty: function (d) {
    return DIFFICULTY[d] || '轻松';
  }
};