package com.guilin.tourism.service.agent.llm;

import org.springframework.stereotype.Component;

/**
 * 本地模板「大模型」，用于<b>离线演示与兜底</b>。
 *
 * <p>它不做生成，而是根据命中的工具把平台取数结果组织成规范回答。
 * 好处是：比赛现场没网、API Key 失效或远程调用超时，智能体依然能完整演示，
 * 而且答案 100% 来自数据库，天然不存在幻觉。</p>
 *
 * <p>配置了远程大模型后，它会退居为 fallback：远程失败时自动接管。</p>
 */
@Component
public class LocalTemplateLlmClient implements LlmClient {

    public static final String PROVIDER = "local-template";

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public String model() {
        return "rule-based-template";
    }

    @Override
    public boolean remote() {
        return false;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public LlmReply chat(LlmRequest request) {
        long start = System.currentTimeMillis();
        String content = compose(request.toolCode(), request.intentCode(), request.dataText());
        return new LlmReply(content, provider(), model(),
                System.currentTimeMillis() - start, false, null);
    }

    /** 按工具选择回答骨架；没有数据时统一如实告知，不编造 */
    private String compose(String toolCode, String intentCode, String dataText) {
        boolean empty = dataText == null || dataText.isBlank()
                || dataText.contains("__EMPTY__");
        String data = empty ? "" : dataText.replace("__EMPTY__", "").trim();

        if (empty) {
            return switch (String.valueOf(toolCode)) {
                case "route.plan" -> "我可以帮你规划行程，不过还需要确认一下：计划玩几天？人均预算大概多少？"
                        + "另外同行的是亲子、长辈还是朋友结伴？告诉我这些我就去调用路线算法给你出方案。";
                case "agent.help" -> "我是桂林智慧旅游平台的智能助手，可以帮你查景点票价、推荐景点、"
                        + "找民宿酒店、看实时客流、规划行程和查订单。";
                default -> "抱歉，平台数据里暂时查询不到相关信息，暂无该资源。"
                        + "你可以换个景点名或关键词再问我一次。";
            };
        }

        String lead = switch (String.valueOf(toolCode)) {
            case "spot.info" -> "为你查到以下景点信息：\n";
            case "spot.recommend" -> "根据你的偏好，平台推荐这些景点：\n";
            case "stay.list" -> "平台已入驻的住宿资源如下：\n";
            case "food.list" -> "景区周边可预订的餐饮如下：\n";
            case "rural.list" -> "平台对接的乡村资源如下：\n";
            case "traffic.now" -> "这是当前实时客流情况：\n";
            case "traffic.forecast" -> "这是未来客流预测：\n";
            case "route.plan" -> "已调用路线规划算法为你生成方案：\n";
            case "order.mine" -> "这是你本人的订单：\n";
            case "order.list" -> "订单查询结果如下：\n";
            case "order.stats" -> "订单统计结果如下：\n";
            case "traffic.stats" -> "客流统计结果如下：\n";
            case "profile.stats" -> "游客画像分析结果如下：\n";
            case "product.stats" -> "助农商品统计结果如下：\n";
            case "spot.create" -> "景点信息已新增：\n";
            case "notice.publish" -> "公告已发布：\n";
            case "sql.select" -> "只读查询结果如下：\n";
            case "agent.help" -> "我可以为你做这些事：\n";
            default -> "查询结果如下：\n";
        };

        String tail = switch (String.valueOf(toolCode)) {
            case "route.plan" -> "\n\n以上行程由平台遗传算法模块计算得出（已把实时人流与地形爬升作为约束），"
                    + "你可以在小程序「路线」页查看完整时间轴并保存。";
            case "traffic.now" -> "\n\n数据来自景区摄像头与定位基站的实时上报，建议出行前再确认一次。";
            case "traffic.forecast" -> "\n\n预测采用周内模式法（同星期几优先，缺失时取近 7 天均值），可逐项追溯依据；"
                    + "平台规划行程时用的就是这份预测数据。";
            case "spot.info" -> "\n\n票价与开放时间以景区现场公示为准；需要的话我也可以帮你规划一条包含该景点的路线。";
            case "stay.list" -> "\n\n以上均为平台入驻商户，可直接在助农或预订频道下单。";
            case "order.stats", "order.list", "traffic.stats", "profile.stats", "product.stats" ->
                    "\n\n数据来源：平台业务数据库（MySQL），统计口径为当前查询条件下的实时结果。";
            case "sql.select" -> "\n\n该查询为只读 SELECT，已通过语句白名单校验，不会对数据产生任何修改。";
            case "spot.create" -> "\n\n新增的景点会同步出现在小程序景区详情与路线规划的候选点位中。";
            default -> "";
        };
        return lead + data + tail;
    }
}