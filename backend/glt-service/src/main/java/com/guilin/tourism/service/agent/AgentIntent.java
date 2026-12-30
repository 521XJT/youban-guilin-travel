package com.guilin.tourism.service.agent;

/**
 * 智能体意图枚举。
 *
 * <p>每个意图绑定三件事：所需权限等级、要调用的工具编码、给用户看的中文名。
 * 意图识别结果必须落到这张表里的某一项，否则一律按「未识别」处理——
 * <b>不做兜底猜测，避免智能体为了回答而编造</b>。</p>
 */
public enum AgentIntent {

    /* ---------- 游客意图 ---------- */
    HELP("HELP", "能力咨询", AgentPermission.VISITOR, "agent.help"),
    SPOT_INFO("SPOT_INFO", "景点信息与票价", AgentPermission.VISITOR, "spot.info"),
    SPOT_RECOMMEND("SPOT_RECOMMEND", "景点推荐", AgentPermission.VISITOR, "spot.recommend"),
    STAY_QUERY("STAY_QUERY", "民宿酒店查询", AgentPermission.VISITOR, "stay.list"),
    FOOD_QUERY("FOOD_QUERY", "餐饮查询", AgentPermission.VISITOR, "food.list"),
    RURAL_QUERY("RURAL_QUERY", "乡村旅游与农产品", AgentPermission.VISITOR, "rural.list"),
    CROWD_QUERY("CROWD_QUERY", "实时客流查询", AgentPermission.VISITOR, "traffic.now"),
    TRAFFIC_FORECAST("TRAFFIC_FORECAST", "客流预测", AgentPermission.VISITOR, "traffic.forecast"),
    ROUTE_PLAN("ROUTE_PLAN", "个性化路线规划", AgentPermission.VISITOR, "route.plan"),
    ORDER_MINE("ORDER_MINE", "我的订单", AgentPermission.VISITOR, "order.mine"),

    /* ---------- 运营 / 管理员意图 ---------- */
    ORDER_STATS("ORDER_STATS", "订单统计", AgentPermission.OPERATOR, "order.stats"),
    ORDER_LIST("ORDER_LIST", "订单明细查询", AgentPermission.OPERATOR, "order.list"),
    TRAFFIC_STATS("TRAFFIC_STATS", "客流统计", AgentPermission.OPERATOR, "traffic.stats"),
    VISITOR_PROFILE("VISITOR_PROFILE", "游客画像分析", AgentPermission.OPERATOR, "profile.stats"),
    PRODUCT_STATS("PRODUCT_STATS", "助农商品统计", AgentPermission.OPERATOR, "product.stats"),

    /* ---------- 管理员专属意图 ---------- */
    SPOT_CREATE("SPOT_CREATE", "新增景点", AgentPermission.ADMIN, "spot.create"),
    NOTICE_CREATE("NOTICE_CREATE", "发布景区公告", AgentPermission.ADMIN, "notice.publish"),
    SQL_QUERY("SQL_QUERY", "数据即席查询（Text2SQL）", AgentPermission.ADMIN, "sql.select"),

    /* ---------- 对话式写操作：查免确认，改与删二次确认（2026-11-10 扩容） ---------- */
    SPOT_UPDATE("SPOT_UPDATE", "修改景点", AgentPermission.ADMIN, "spot.update"),
    SPOT_OFFLINE("SPOT_OFFLINE", "景点下架", AgentPermission.ADMIN, "spot.offline"),
    NOTICE_DELETE("NOTICE_DELETE", "删除公告", AgentPermission.ADMIN, "notice.delete"),
    BATCH_IMPORT("BATCH_IMPORT", "批量导入", AgentPermission.ADMIN, "batch.import"),
    PRODUCT_SHELF("PRODUCT_SHELF", "商品上下架", AgentPermission.OPERATOR, "product.shelf"),
    PRODUCT_AUDIT("PRODUCT_AUDIT", "商品审核", AgentPermission.OPERATOR, "product.audit"),

    /* ---------- 定位与地图 ---------- */
    GEO_NEARBY("GEO_NEARBY", "附近资源", AgentPermission.VISITOR, "geo.nearby"),
    LOCATE_ME("LOCATE_ME", "定位与导航", AgentPermission.VISITOR, "geo.locate"),

    /* ---------- 安全兜底意图 ---------- */
    DANGEROUS_OP("DANGEROUS_OP", "高危数据操作", AgentPermission.ADMIN, null),
    BLOCKED_REQUEST("BLOCKED_REQUEST", "越界或注入请求", AgentPermission.VISITOR, null),
    UNKNOWN("UNKNOWN", "未能识别的请求", AgentPermission.VISITOR, null);

    private final String code;
    private final String label;
    private final AgentPermission permission;
    private final String toolCode;

    AgentIntent(String code, String label, AgentPermission permission, String toolCode) {
        this.code = code;
        this.label = label;
        this.permission = permission;
        this.toolCode = toolCode;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public AgentPermission getPermission() {
        return permission;
    }

    public String getToolCode() {
        return toolCode;
    }
}