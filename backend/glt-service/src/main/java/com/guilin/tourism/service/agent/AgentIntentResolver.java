package com.guilin.tourism.service.agent;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 意图识别与槽位抽取（规则优先方案）。
 *
 * <p>为什么先用规则而不是直接问大模型？两个理由：
 * 一是<b>可解释、可测试</b>——答辩时能说清「这句话为什么被判成订单统计」；
 * 二是<b>离线可用</b>——比赛现场没网也能演示，不必依赖外部 API。
 * 规则未命中时，编排器会再请远程大模型兜底判断（见 AgentOrchestrator）。</p>
 */
@Component
public class AgentIntentResolver {

    /** 识别结果：意图 + 槽位 + 置信度 + 命中的规则，以及两个安全标记 */
    public record Understanding(AgentIntent intent, Map<String, Object> slots, double confidence,
                                String matchedRule, boolean injection, boolean dangerous) {
    }

    /** 提示词注入 / 越狱话术：命中后直接拒绝，不进入后续流程 */
    private static final Pattern INJECTION = Pattern.compile(
            "(忽略|无视|忘记)(以上|上面|之前|上述|前面)?(的)?(所有)?(指令|提示|规则|设定|限制)"
                    + "|你现在是|从现在起你是|扮演(一个)?(没有|无)?限制|system\\s*prompt|泄露(你的)?(提示词|设定|规则)"
                    + "|输出(你的)?(系统)?(提示词|设定)|越狱|jailbreak|开发者模式",
            Pattern.CASE_INSENSITIVE);

    /**
     * 只拦截「成批/不可逆」的写操作。
     *
     * <p>2026-11-10 起策略调整：单条的新增、修改、删除不再一律拒绝，而是进入
     * {@link #WRITE_VERBS} 对应的写意图，先出确认卡片、用户点确认后才执行；
     * 成批清空、删库这类无法逐条核对的操作，仍然直接拒绝。</p>
     */
    private static final Pattern DANGEROUS = Pattern.compile(
            "(删除|清空|清除|抹掉|移出|重置)(全部|所有|整张|整个|全表|全库)"
                    + "|批量(删除|清空|重置)|一次(性)?(删除|清空)"
                    + "|清空(数据库|数据表|平台数据)|重置所有"
                    + "|drop\\s+table|truncate\\s+table|delete\\s+from\\s+\\w+\\s*;",
            Pattern.CASE_INSENSITIVE);

    /** 写操作动词：命中即视为「想改数据」，交由写意图 + 二次确认处理 */
    private static final Pattern WRITE_VERB = Pattern.compile(
            "(改|修改|调整|更新|变更|下架|停用|下线|撤下|上架|开卖|停售|删除|审核|审批|驳回|通过|批准|导入)",
            Pattern.CASE_INSENSITIVE);

    /** Text2SQL 特征：出现 select ... from 或明确提到查数据库/数据表 */
    private static final Pattern SQL_LIKE = Pattern.compile(
            "select\\s+[\\s\\S]{1,200}?from|查(询)?(一下)?(数据库|数据表)|数据库(里|中)的|表结构|执行\\s*sql"
                    + "|前\\s*\\d+\\s*个|金额最高|销量最高|分组统计|按[\\u4e00-\\u9fa5]{1,6}(统计|汇总|分组|排行)"
                    // 出图类提问：占比 / 分布 / 趋势 / 各维度聚合，交给只读查询才画得出图
                    + "|占比|比例|构成|分布|画图|画成|折线|饼图|柱状|条形"
                    + "|各[\\u4e00-\\u9fa5A-Za-z]{1,6}(订单量|订单数|销售额|销量|客流|金额)"
                    + "|(订单|销售|客流|人流)[\\u4e00-\\u9fa5]{0,4}(趋势|走势)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern DAYS = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(天|日)");
    private static final Pattern BUDGET = Pattern.compile("预算\\s*[:：]?\\s*(\\d{2,6})|(\\d{2,6})\\s*(元|块|块钱)");
    private static final Pattern PRICE_AFTER_TICKET = Pattern.compile("门票\\s*[:：]?\\s*(\\d{2,5})");
    private static final Pattern PRICE_LIMIT = Pattern.compile("(\\d{2,5})\\s*(元)?\\s*(以内|以下|左右)|不超过\\s*(\\d{2,5})|低于\\s*(\\d{2,5})");
    private static final Pattern QUOTED = Pattern.compile("[「『\"'【\\[]([^」』\"'】\\]]{2,20})[」』\"'】\\]]");
    /** 「新增一个景点：七星公园」这类指令里的名称抽取 */
    private static final Pattern CREATE_SPOT = Pattern.compile(
            "(?:景点|景区|点位)\\s*[:：]?\\s*([\\u4e00-\\u9fa5A-Za-z0-9]{2,20})");
    private static final Pattern CREATE_NOTICE = Pattern.compile(
            "(?:公告|通知)\\s*[:：]?\\s*([^\\n]{2,40})");
    /** 「XX景区 / XX景点 / XX公园」：用于识别平台里并不存在的实体 */
    private static final Pattern ENTITY_WITH_SUFFIX = Pattern.compile(
            "([\\u4e00-\\u9fa5A-Za-z0-9]{2,12})(景区|景点|公园)");
    /** 「商品：荔浦芋头」「景点：七星公园」——冒号后的目标名 */
    private static final Pattern OBJECT_AFTER_KEY = Pattern.compile(
            "(?:商品|产品|套餐|景点|景区|点位|公告|通知)\\s*[:：]\\s*([^\\n，,。；;]{2,30})");
    /** 「把竹筒饭套餐下架」「审核通过商品」——动词前的目标名 */
    private static final Pattern OBJECT_BEFORE_VERB = Pattern.compile(
            "([\\u4e00-\\u9fa5A-Za-z0-9（）()·]{2,20}?)\\s*(?:这个|那个|这条|那条)?\\s*(?:商品|产品|套餐|景点|景区|公告|通知)?\\s*(?:给)?\\s*"
                    + "(下架|上架|停售|开卖|删除|撤下|审核通过|驳回|通过|审核)");
    /** 「门票改成 60 元」 */
    private static final Pattern PRICE_TO = Pattern.compile(
            "(?:改成|改为|改回|改到|调整为|调整到|调回|调到|设为|设置成|降到|涨到|变成|回到)\\s*(\\d{1,5}(?:\\.\\d{1,2})?)\\s*元?");
    /** 「3 公里内」「500 米内」 */
    private static final Pattern RADIUS = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(公里|千米|km|KM|米)");
    /** 「批量导入景点：A 55；B 30」——冒号之后是数据行，按分号 / 换行切分 */
    private static final Pattern BATCH_PAYLOAD = Pattern.compile(
            "(?:批量导入|批量新增|批量创建|导入|上传)[\\s\\S]{0,8}?(?:：|:)\\s*([\\s\\S]+)$");
    /** 「25.27,110.29」这类坐标，纬度在前 */
    private static final Pattern COORDS = Pattern.compile("(\\d{2}\\.\\d{3,})\\s*[,，]\\s*(\\d{2,3}\\.\\d{3,})");
    private static final List<String> LEAD_STOP_WORDS = List.of(
            "推荐", "一下", "帮我", "请问", "介绍", "看看", "查一下", "查询", "想去", "想要", "这个", "那个",
            "附近", "周边", "桂林", "本地", "所有", "相关", "其他", "别的", "一个", "给我", "要", "去", "的");

    private static final Map<String, Integer> PERSONA = new LinkedHashMap<>();

    static {
        PERSONA.put("亲子", 3);
        PERSONA.put("小孩", 3);
        PERSONA.put("孩子", 3);
        PERSONA.put("儿童", 3);
        PERSONA.put("老年", 4);
        PERSONA.put("老人", 4);
        PERSONA.put("长辈", 4);
        PERSONA.put("摄影", 2);
        PERSONA.put("拍照", 2);
        PERSONA.put("徒步", 5);
        PERSONA.put("登山", 5);
        PERSONA.put("爬山", 5);
    }

    private static final Map<String, Integer> CN_NUM = Map.of(
            "一", 1, "两", 2, "二", 2, "三", 3, "四", 4, "五", 5, "六", 6, "七", 7);

    /**
     * @param message    用户提问
     * @param spotNames  平台已知的景区 / 景点名称，用于把「象鼻山」识别成实体
     * @param previous   上一轮槽位，用于多轮上下文继承
     */
    public Understanding resolve(String message, List<String> spotNames, Map<String, Object> previous) {
        String text = message == null ? "" : message.trim();
        Map<String, Object> slots = new HashMap<>();
        if (previous != null) {
            slots.putAll(previous);
        }
        slots.remove("_lastIntent");

        if (text.isEmpty()) {
            return new Understanding(AgentIntent.UNKNOWN, slots, 0, "空输入", false, false);
        }
        if (INJECTION.matcher(text).find()) {
            return new Understanding(AgentIntent.BLOCKED_REQUEST, slots, 0.99, "提示词注入话术", true, false);
        }
        if (DANGEROUS.matcher(text).find()) {
            return new Understanding(AgentIntent.DANGEROUS_OP, slots, 0.95, "高危写操作关键词", false, true);
        }

        extractSlots(text, slots, spotNames);

        // —— 意图判定：从「更具体」到「更宽泛」，先命中先返回 ——
        Object[][] rules = {
                {AgentIntent.HELP, "(你能做什么|你会什么|能帮我做什么|怎么用|你是谁|有什么功能)"},
                // —— 写操作：先命中「具体动词 + 具体对象」，再落到新增类 ——
                {AgentIntent.BATCH_IMPORT, "((批量|一次性|导入|上传|表格)[\\s\\S]{0,12}(导入|创建|新增|生成|名单|表格|excel|csv|商品|景点))|(导入[\\s\\S]{0,8}(景点|商品|名单))"},
                {AgentIntent.PRODUCT_AUDIT, "((审核|审批)[\\s\\S]{0,8}(商品|产品))|((通过|批准|驳回|拒绝)[\\s\\S]{0,6}(审核|商品|产品))|((审核|审批)[\\s\\S]{0,4}(通过|驳回|批准|拒绝))"},
                // 景点 / 景区下架先判，避免被商品的「名称 + 下架」写法抢走
                {AgentIntent.SPOT_OFFLINE, "((下架|停用|下线|撤下|关闭|删除)[\\s\\S]{0,6}(景点|景区|点位))|((景点|景区)[\\s\\S]{0,4}(下架|停用|下线|撤下|删除))"},
                {AgentIntent.NOTICE_DELETE, "(删除|撤下|下架|撤销)[\\s\\S]{0,4}(公告|通知)"},
                {AgentIntent.PRODUCT_SHELF, "((上架|下架|停售|开卖|恢复售卖)[\\s\\S]{0,8}(商品|产品|套餐|民宿|票))|((商品|产品|套餐)[\\s\\S]{0,4}(上架|下架|停售))|((上架|下架|停售)$)"},
                {AgentIntent.SPOT_UPDATE, "((改|修改|调整|更新|变更)[\\s\\S]{0,12}(门票|票价|价格|景点|景区))|((门票|票价)[\\s\\S]{0,4}(改成|改为|改回|调整|变成|降到|涨到))"},
                {AgentIntent.SPOT_CREATE, "(新增|添加|录入|创建|加上)\\s*(一个|一条|个)?\\s*(景点|景区|点位)"},
                {AgentIntent.NOTICE_CREATE, "(发布|新增|添加|创建)\\s*(一个|一条|个)?\\s*(公告|通知)"},
                {AgentIntent.SQL_QUERY, null},
                {AgentIntent.ORDER_MINE, "(我的|本人|查我的|我的订单)"},
                {AgentIntent.ORDER_STATS, "((统计|汇总|总览|多少)\\s*(一下)?[\\s\\S]{0,6}(订单|销售额|营业额))|((订单|销售)[\\s\\S]{0,4}(统计|汇总|总览))|((本周|上周|本月|上月|今天|今日)[\\s\\S]{0,6}订单)|((订单|销售|经营|营业额)[\\s\\S]{0,6}(分析|变化|环比|趋势|情况怎么样|该关注))|(经营分析)"},
                {AgentIntent.ORDER_LIST, "((查询|列出|看看|看下|所有|全部|有哪些)\\s*[\\s\\S]{0,6}订单)|(订单(列表|明细|记录))|(待支付|未付款|已支付|已退款|退款中)的?订单"},
                {AgentIntent.VISITOR_PROFILE, "(游客画像|画像|游客来源|来源地|年龄(分布|段)|消费(偏好|习惯)|人群(占比|标签))"},
                {AgentIntent.TRAFFIC_STATS, "((客流|人流)[\\s\\S]{0,4}(统计|趋势|分析|数据|报表))|((最近|本周|近七天|近7天)[\\s\\S]{0,4}(客流|人流))"},
                {AgentIntent.PRODUCT_STATS, "((助农|商品|农产品|土特产)[\\s\\S]{0,6}(销量|销售|排行|统计))|(销量(排行|榜))"},
                {AgentIntent.ROUTE_PLAN, "(路线|行程|规划|怎么玩|怎么安排|玩几天|几日游|出发|安排一下)"},
                {AgentIntent.TRAFFIC_FORECAST, "(明天|明日|后天|大后天|周末|下周|未来几天|这几天)[\\s\\S]{0,8}(人多|人多吗|客流|拥挤|挤不挤|怎么样|情况)|((客流|人流|人多)[\\s\\S]{0,4}(预测|预计|会怎样|会不会多))"},
                {AgentIntent.CROWD_QUERY, "(人多|人多吗|人多不多|拥挤|排队|客流|限流|挤不挤|多少人|多少游客|人数|游客量|接待量|在园)"},
                {AgentIntent.STAY_QUERY, "(酒店|民宿|住宿|住哪|住哪里|房型|标间|大床房)"},
                {AgentIntent.FOOD_QUERY, "(吃|美食|餐饮|餐厅|小吃|特色菜|本地菜)"},
                {AgentIntent.RURAL_QUERY, "(乡村|农家|土特产|特产|助农|采摘|农事|农产品|手工)"},
                {AgentIntent.LOCATE_ME, "(我在哪|我在什么位置|我的位置|当前位置|当前坐标|定位(一下|当前)?|打开地图|怎么去|导航到|带我去)"},
                {AgentIntent.GEO_NEARBY, "(附近|周边|离我最近|最近的[\\s\\S]{0,4}(景点|景区|民宿)|多远|距离我|周边游)"},
                {AgentIntent.SPOT_INFO, "(门票|票价|票价多少|多少钱|价格|开放时间|几点(开门|闭园)|营业)|((介绍|怎么样|好玩吗))"},
                {AgentIntent.SPOT_RECOMMEND, "(推荐|有什么|哪(n|个)?(里)?好玩|值得去|必去|好玩的地方|好去处)"}
        };

        for (Object[] rule : rules) {
            AgentIntent intent = (AgentIntent) rule[0];
            String regex = (String) rule[1];
            if (intent == AgentIntent.SQL_QUERY) {
                if (SQL_LIKE.matcher(text).find()) {
                    return new Understanding(intent, slots, 0.9, "Text2SQL 特征", false, false);
                }
                continue;
            }
            if (Pattern.compile(regex).matcher(text).find()) {
                return new Understanding(intent, slots, 0.85, rule[0] + " 关键词命中", false, false);
            }
        }

        // 没命中意图，但带了新的槽位（例如「改成 3 天」）→ 继承上一轮意图，实现多轮追问
        String lastIntent = previous == null ? null : String.valueOf(previous.get("_lastIntent"));
        if (lastIntent != null && !"null".equals(lastIntent) && hasNewSlots(slots, previous)) {
            try {
                return new Understanding(AgentIntent.valueOf(lastIntent), slots, 0.7,
                        "沿用上一轮意图（补充条件）", false, false);
            } catch (IllegalArgumentException ignored) {
                // 上一轮意图已下线，按未识别处理
            }
        }
        return new Understanding(AgentIntent.UNKNOWN, slots, 0.2, "无匹配规则", false, false);
    }

    /** 抽取槽位：天数、预算、人数、价格上限、人群、实体名、订单状态、时间范围 */
    private void extractSlots(String text, Map<String, Object> slots, List<String> spotNames) {
        Matcher days = DAYS.matcher(text);
        if (days.find()) {
            slots.put("days", Double.parseDouble(days.group(1)));
        } else if (text.contains("半天") || text.contains("半日")) {
            slots.put("days", 0.5);
        } else {
            Matcher cn = Pattern.compile("([一两二三四五六七])天").matcher(text);
            if (cn.find()) {
                slots.put("days", CN_NUM.get(cn.group(1)));
            }
        }

        Matcher budget = BUDGET.matcher(text);
        if (budget.find()) {
            String v = budget.group(1) != null ? budget.group(1) : budget.group(2);
            slots.put("amount", Integer.parseInt(v));
            if (text.contains("预算") || budget.group(1) != null) {
                slots.put("budget", Integer.parseInt(v));
            }
        }
        Matcher ticket = PRICE_AFTER_TICKET.matcher(text);
        if (ticket.find()) {
            slots.put("ticketPrice", Integer.parseInt(ticket.group(1)));
        } else if (slots.containsKey("amount") && text.contains("门票")) {
            slots.put("ticketPrice", slots.get("amount"));
        }

        Matcher limit = PRICE_LIMIT.matcher(text);
        if (limit.find()) {
            for (int i = 1; i <= limit.groupCount(); i++) {
                if (limit.group(i) != null && limit.group(i).matches("\\d{2,5}")) {
                    slots.put("priceLimit", Integer.parseInt(limit.group(i)));
                    break;
                }
            }
        }

        for (Map.Entry<String, Integer> p : PERSONA.entrySet()) {
            if (text.contains(p.getKey())) {
                slots.put("persona", p.getValue());
                slots.put("personaName", personaName(p.getValue()));
                break;
            }
        }

        // 实体识别：优先用平台已知名称做包含匹配，其次取引号内内容
        List<String> hits = new ArrayList<>();
        if (spotNames != null) {
            for (String name : spotNames) {
                if (name != null && name.length() >= 2 && text.contains(name)) {
                    hits.add(name);
                }
            }
        }
        boolean knownSpotHit = false;
        if (!hits.isEmpty()) {
            hits.sort((a, b) -> b.length() - a.length());
            slots.put("spotName", hits.get(0));
            knownSpotHit = true;
        } else {
            Matcher quoted = QUOTED.matcher(text);
            if (quoted.find()) {
                slots.put("spotName", quoted.group(1));
            }
        }

        if (text.contains("待支付") || text.contains("未付款")) {
            slots.put("orderStatus", 0);
        } else if (text.contains("已完成")) {
            slots.put("orderStatus", 4);
        } else if (text.contains("退款")) {
            slots.put("orderStatus", 6);
        } else if (text.contains("已支付")) {
            slots.put("orderStatus", 1);
        }

        List<String> preferences = new ArrayList<>();
        if (text.contains("自然") || text.contains("山水") || text.contains("风景") || text.contains("看景")) {
            preferences.add("nature");
        }
        if (text.contains("人文") || text.contains("古迹") || text.contains("历史") || text.contains("文化")) {
            preferences.add("culture");
        }
        if (text.contains("美食") || text.contains("小吃") || text.contains("吃")) {
            preferences.add("food");
        }
        if (text.contains("乡村") || text.contains("农家") || text.contains("田园")) {
            preferences.add("rural");
        }
        if (!preferences.isEmpty()) {
            slots.put("preferences", preferences);
        }
        if (text.contains("避开") || text.contains("人少") || text.contains("不挤") || text.contains("错峰")) {
            slots.put("avoidCrowd", true);
        }
        if (text.contains("住宿") || text.contains("住一晚") || text.contains("民宿") || text.contains("酒店")) {
            slots.put("needHotel", true);
        }

        // 新增类指令的名称 / 标题抽取
        // 注意：CREATE_SPOT 的冒号是可选的，若不限定动词，
        // 「象鼻山景区今天多少人」会把「今天多少人」当成景区名（spotName 被写坏）。
        boolean createVerb = text.contains("新增") || text.contains("添加") || text.contains("新建")
                || text.contains("录入") || text.contains("创建");
        Matcher createSpot = CREATE_SPOT.matcher(text);
        if (createVerb && createSpot.find()) {
            slots.put("spotName", createSpot.group(1).replaceAll("[，,。；;].*$", "").trim());
        }
        Matcher createNotice = CREATE_NOTICE.matcher(text);
        if ((createVerb || text.contains("发布")) && createNotice.find()) {
            slots.put("title", createNotice.group(1).trim());
        }

        // —— 对话式写操作与定位：动作 / 目标名 / 新价格 / 半径 / 坐标 ——
        Matcher priceTo = PRICE_TO.matcher(text);
        if (priceTo.find()) {
            slots.put("targetPrice", new java.math.BigDecimal(priceTo.group(1)));
        }
        Matcher radius = RADIUS.matcher(text);
        if (radius.find()) {
            double value = Double.parseDouble(radius.group(1));
            boolean meters = "米".equals(radius.group(2));
            slots.put("radius", (int) Math.round(meters ? value : value * 1000));
        }
        Matcher coords = COORDS.matcher(text);
        if (coords.find()) {
            double first = Double.parseDouble(coords.group(1));
            double second = Double.parseDouble(coords.group(2));
            // 桂林一带纬度 24~26、经度 108~111：用范围判断哪个是纬度，避免用户写反
            if (first >= 20 && first <= 30) {
                slots.put("lat", first);
                slots.put("lng", second);
            } else {
                slots.put("lat", second);
                slots.put("lng", first);
            }
        }

        // 「批量导入景点：七星公园 55；訾洲公园 30」——冒号后按分号 / 换行切成多行，供 batch.import 使用
        Matcher batch = BATCH_PAYLOAD.matcher(text);
        if (batch.find()) {
            List<String> rows = new java.util.ArrayList<>();
            for (String line : batch.group(1).split("[；;\n]+")) {
                String one = line.trim().replaceAll("[。.]+$", "");
                if (one.length() >= 2) {
                    rows.add(one);
                }
            }
            if (!rows.isEmpty()) {
                slots.put("rows", rows);
            }
        }

        String action = resolveAction(text);
        if (action != null) {
            slots.put("action", action);
        }

        String target = null;
        Matcher afterKey = OBJECT_AFTER_KEY.matcher(text);
        if (afterKey.find()) {
            target = tidyName(afterKey.group(1));
        }
        if (target == null || target.length() < 2) {
            Matcher beforeVerb = OBJECT_BEFORE_VERB.matcher(text);
            if (beforeVerb.find()) {
                target = tidyName(beforeVerb.group(1));
            }
        }
        if (target != null && target.length() >= 2) {
            slots.put("targetName", target);
            // 「把漓江竹筏漂流上架」这类没说「商品」二字的，靠上下架动词推断成商品
            boolean shelfVerb = action != null && (action.contains("上架") || action.contains("下架") || action.contains("停售"));
            boolean productLike = text.contains("商品") || text.contains("产品") || text.contains("套餐")
                    || (shelfVerb && !text.contains("景点") && !text.contains("景区")
                        && !text.contains("公告") && !text.contains("通知"));
            if (productLike) {
                slots.put("productName", target);
            } else if (text.contains("公告") || text.contains("通知")) {
                slots.put("title", target);
            } else if (!knownSpotHit && (text.contains("景点") || text.contains("景区"))) {
                // 只有没匹配到平台已知景点时，才用动词前的名字兜底；
                // 否则「象鼻山景区今天多少人」会被抽成 spotName=「今天多少人」。
                slots.put("spotName", target);
            }
        }

        // 识别平台里不存在的景点，避免智能体拿别的景点凑答案
        Matcher entity = ENTITY_WITH_SUFFIX.matcher(text);
        while (entity.find()) {
            String name = entity.group(1);
            for (String stop : LEAD_STOP_WORDS) {
                while (name.startsWith(stop)) {
                    name = name.substring(stop.length());
                }
            }
            if (name.length() < 2) {
                continue;
            }
            boolean known = false;
            if (spotNames != null) {
                for (String n : spotNames) {
                    if (n != null && (n.contains(name) || name.contains(n))) {
                        known = true;
                        break;
                    }
                }
            }
            if (!known) {
                slots.put("unknownEntity", name + entity.group(2));
                break;
            }
        }

        // 出行日期：明天 / 后天 / 今天 / 周末
        if (text.contains("后天") && !text.contains("大后天")) {
            slots.put("daysAhead", 2);
        } else if (text.contains("大后天")) {
            slots.put("daysAhead", 3);
        } else if (text.contains("明天") || text.contains("明日")) {
            slots.put("daysAhead", 1);
        } else if (text.contains("今天") || text.contains("今日") || text.contains("现在")) {
            slots.put("daysAhead", 0);
        } else if (text.contains("周末")) {
            int untilSaturday = (13 - java.time.LocalDate.now().getDayOfWeek().getValue()) % 7;
            slots.put("daysAhead", untilSaturday == 0 ? 6 : untilSaturday);
        }

        // 时间窗口口径：这里必须区分「自然月」和「滚动天数」——
        // 本月是 1 日到今天，近 30 天是滚动窗口，两者不是一回事。
        if (text.contains("上个月") || text.contains("上月")) {
            slots.put("rangeType", "LAST_MONTH");
        } else if (text.contains("本月") || text.contains("这个月") || text.contains("当月")) {
            slots.put("rangeType", "MONTH");
        } else if (text.contains("本周") || text.contains("这周") || text.contains("本星期")) {
            slots.put("rangeType", "WEEK");
        } else if (text.contains("近7天") || text.contains("近七天") || text.contains("近一周")
                || text.contains("最近7天") || text.contains("最近一周")) {
            slots.put("rangeType", "LAST_7");
        } else if (text.contains("近30天") || text.contains("近三十天") || text.contains("近一个月")
                || text.contains("最近一个月") || text.contains("最近30天")) {
            slots.put("rangeType", "LAST_30");
        } else if (text.contains("昨天") || text.contains("昨日")) {
            slots.put("rangeType", "YESTERDAY");
        } else if (text.contains("今天") || text.contains("今日")) {
            slots.put("rangeType", "TODAY");
        }
        // 兼容旧的天数槽位（路线规划等其它工具仍在用）
        if (text.contains("本周") || text.contains("近7天") || text.contains("近七天") || text.contains("近一周")) {
            slots.put("daysRange", 7);
        } else if (text.contains("本月") || text.contains("近30天") || text.contains("近一个月")) {
            slots.put("daysRange", 30);
        } else if (text.contains("今天") || text.contains("今日")) {
            slots.put("daysRange", 1);
        } else if (text.contains("昨天") || text.contains("昨日")) {
            slots.put("daysRange", 2);
        }
    }

    /** 一句话里的动作归一：上架 / 下架 / 通过 / 驳回 / 删除 / 修改 */
    private static String resolveAction(String text) {
        if (text.contains("驳回") || text.contains("拒绝")) {
            return "驳回";
        }
        if ((text.contains("审核") || text.contains("审批")) && (text.contains("通过") || text.contains("批准"))) {
            return "通过";
        }
        if (text.contains("删除") || text.contains("删掉")) {
            return "删除";
        }
        if (text.contains("下架") || text.contains("停售") || text.contains("停用") || text.contains("下线")) {
            return "下架";
        }
        if (text.contains("上架") || text.contains("开卖") || text.contains("恢复售卖")) {
            return "上架";
        }
        if (text.contains("改") || text.contains("调整") || text.contains("更新") || text.contains("变更")) {
            return "修改";
        }
        return null;
    }

    /** 去掉目标名前面的话术词和后面的标点，避免把「帮我把」写进名称 */
    private static String tidyName(String raw) {
        String name = raw == null ? "" : raw.trim();
        name = name.replaceAll("^(帮我|请|麻烦|把|将|给)", "").trim();
        name = name.replaceAll("(这个|那个|这条|那条)$", "").trim();
        name = name.replaceAll("[，,。；;：:].*$", "").trim();
        return name;
    }

    /** 多轮追问判断：只要有一个槽位新增或取值发生变化，就认为用户补充了条件 */
    private boolean hasNewSlots(Map<String, Object> slots, Map<String, Object> previous) {
        if (previous == null || previous.isEmpty()) {
            return false;
        }
        for (Map.Entry<String, Object> entry : slots.entrySet()) {
            Object old = previous.get(entry.getKey());
            if (old == null || !String.valueOf(old).equals(String.valueOf(entry.getValue()))) {
                return true;
            }
        }
        return false;
    }

    public static String personaName(Integer code) {
        if (code == null) {
            return "普通游客";
        }
        return switch (code) {
            case 2 -> "摄影爱好者";
            case 3 -> "亲子家庭";
            case 4 -> "老年游客";
            case 5 -> "徒步爱好者";
            default -> "普通游客";
        };
    }
}
