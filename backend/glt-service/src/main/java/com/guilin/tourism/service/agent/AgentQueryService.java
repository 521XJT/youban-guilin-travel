package com.guilin.tourism.service.agent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import com.guilin.tourism.domain.entity.content.RuralResource;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.mapper.content.AttractionMapper;
import com.guilin.tourism.domain.mapper.content.ContentArticleMapper;
import com.guilin.tourism.domain.mapper.content.RuralResourceMapper;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.trade.BizOrderMapper;
import com.guilin.tourism.domain.row.DistributionRow;
import com.guilin.tourism.domain.row.ProductCardRow;
import com.guilin.tourism.service.content.ScenicSpotService;
import com.guilin.tourism.service.manage.ManageOrderService;
import com.guilin.tourism.service.manage.ManageProductService;
import com.guilin.tourism.service.manage.ManageScenicService;
import com.guilin.tourism.service.miniapp.MiniAppService;
import com.guilin.tourism.service.profile.VisitorProfileService;
import com.guilin.tourism.service.route.RoutePlanService;
import com.guilin.tourism.service.trade.TradeService;
import com.guilin.tourism.service.traffic.TrafficForecastService;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 智能体取数服务：把「工具编码」映射成真实的平台数据查询。
 *
 * <p>这里是大模型与数据库之间的那堵墙——大模型只会得到一个工具编码，
 * 具体查哪张表、加什么条件、取哪些字段，全部由这里的代码决定，模型无法干预。</p>
 */
@Service
public class AgentQueryService {

    /** 取数结果：文本化内容（给大模型/防幻觉校验用）+ 结构化数据（给前端渲染） */
    public record ToolResult(String dataText, Object data, int rowCount, String queryText) {
        public static ToolResult empty() {
            return new ToolResult("", null, 0, null);
        }
    }

    /** 调用上下文：谁在问、什么权限、关注哪个景区 */
    public record Context(Long userId, AgentPermission permission, Long spotId, String operator) {
    }

    private static final int TYPE_HOTEL = 2;
    private static final int TYPE_FOOD = 3;
    private static final int TYPE_FARM_PRODUCT = 1;

    private final ScenicSpotMapper spotMapper;
    private final AttractionMapper attractionMapper;
    private final ContentArticleMapper articleMapper;
    private final RuralResourceMapper ruralMapper;
    private final BizOrderMapper orderMapper;
    private final ScenicSpotService spotService;
    private final MiniAppService miniAppService;
    private final TradeService tradeService;
    private final TrafficStatService trafficStatService;
    private final RoutePlanService routePlanService;
    private final ManageOrderService manageOrderService;
    private final ManageProductService manageProductService;
    private final ManageScenicService manageScenicService;
    private final VisitorProfileService visitorProfileService;
    private final Text2SqlService text2SqlService;
    private final AgentToolRegistry registry;
    private final com.guilin.tourism.service.traffic.TrafficForecastService forecastService;
    private final ChartAdvisor chartAdvisor;
    private final com.guilin.tourism.service.manage.OrderAnalyticsService orderAnalyticsService;

    public AgentQueryService(ScenicSpotMapper spotMapper, AttractionMapper attractionMapper,
                             ContentArticleMapper articleMapper,
                             RuralResourceMapper ruralMapper, BizOrderMapper orderMapper,
                             ScenicSpotService spotService, MiniAppService miniAppService,
                             TradeService tradeService, TrafficStatService trafficStatService,
                             RoutePlanService routePlanService, ManageOrderService manageOrderService,
                             ManageProductService manageProductService, ManageScenicService manageScenicService,
                             VisitorProfileService visitorProfileService,
                             Text2SqlService text2SqlService, AgentToolRegistry registry,
                             com.guilin.tourism.service.traffic.TrafficForecastService forecastService,
                             ChartAdvisor chartAdvisor,
                             com.guilin.tourism.service.manage.OrderAnalyticsService orderAnalyticsService) {
        this.spotMapper = spotMapper;
        this.attractionMapper = attractionMapper;
        this.articleMapper = articleMapper;
        this.ruralMapper = ruralMapper;
        this.orderMapper = orderMapper;
        this.spotService = spotService;
        this.miniAppService = miniAppService;
        this.tradeService = tradeService;
        this.trafficStatService = trafficStatService;
        this.routePlanService = routePlanService;
        this.manageOrderService = manageOrderService;
        this.manageProductService = manageProductService;
        this.manageScenicService = manageScenicService;
        this.visitorProfileService = visitorProfileService;
        this.text2SqlService = text2SqlService;
        this.registry = registry;
        this.forecastService = forecastService;
        this.chartAdvisor = chartAdvisor;
        this.orderAnalyticsService = orderAnalyticsService;
    }

    /** 平台已知实体名称，供意图识别做实体匹配 */
    public List<String> knownNames() {
        List<String> names = new ArrayList<>();
        for (ScenicSpot spot : spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1))) {
            String full = spot.getSpotName();
            if (full == null) {
                continue;
            }
            names.add(full);
            // 补充简称，让「遇龙河」也能匹配到「阳朔遇龙河景区」
            String core = full.replaceAll("(风景区|景区|景点|公园)$", "");
            if (!core.equals(full) && core.length() >= 2) {
                names.add(core);
            }
            // 再去掉行政区前缀：让「遇龙河」也能命中「阳朔遇龙河景区」，
            // 否则用户按简称提问时会识别不到景区，只能退到默认景区，答非所问。
            String shortName = core.replaceFirst(
                    "^(桂林市?|阳朔县?|龙胜各族自治县|龙胜县?|龙胜|荔浦市?|资源县?|兴安县?|恭城瑶族自治县|恭城"
                            + "|全州县?|灵川县?|平乐县?|永福县?|灌阳县?|临桂区?)", "");
            if (!shortName.equals(core) && shortName.length() >= 2) {
                names.add(shortName);
            }
        }
        for (Attraction attraction : attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .eq(Attraction::getStatus, 1))) {
            names.add(attraction.getAttrName());
        }
        return names;
    }

    /** 执行只读工具 */
    public ToolResult execute(AgentIntent intent, Map<String, Object> slots, Context ctx) {
        return switch (intent) {
            case HELP -> help(ctx);
            case SPOT_INFO -> spotInfo(slots);
            case SPOT_RECOMMEND -> spotRecommend(slots);
            case STAY_QUERY -> productList(slots, TYPE_HOTEL, "民宿酒店");
            case FOOD_QUERY -> productList(slots, TYPE_FOOD, "餐饮");
            case RURAL_QUERY -> rural();
            case CROWD_QUERY -> crowdNow(slots, ctx);
            case TRAFFIC_FORECAST -> crowdForecast(slots, ctx);
            case ROUTE_PLAN -> routePlan(slots, ctx);
            case ORDER_MINE -> myOrders(ctx);
            case ORDER_STATS -> orderStats(slots, ctx);
            case ORDER_LIST -> orderList(slots, ctx);
            case TRAFFIC_STATS -> trafficStats(ctx);
            case VISITOR_PROFILE -> visitorProfile();
            case PRODUCT_STATS -> productStats();
            case SQL_QUERY -> sqlQuery(slots);
            case GEO_NEARBY -> geoNearby(slots);
            case LOCATE_ME -> locateMe(slots);
            default -> ToolResult.empty();
        };
    }

    private ToolResult help(Context ctx) {
        StringBuilder sb = new StringBuilder();
        for (AgentToolRegistry.Tool tool : registry.listFor(ctx.permission())) {
            sb.append("• ").append(tool.name()).append("：").append(tool.description())
                    .append("（例如「").append(tool.sample()).append("」）\n");
        }
        List<AgentToolRegistry.Tool> tools = registry.listFor(ctx.permission());
        return new ToolResult(sb.toString().trim(), null, tools.size(), null);
    }

    private ToolResult spotInfo(Map<String, Object> slots) {
        String name = str(slots.get("spotName"));
        List<Attraction> attractions;
        if (name != null) {
            List<Long> spotIds = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                            .like(ScenicSpot::getSpotName, name))
                    .stream().map(ScenicSpot::getId).toList();
            attractions = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                    .eq(Attraction::getStatus, 1)
                    .and(w -> w.like(Attraction::getAttrName, name)
                            .or(!spotIds.isEmpty(), x -> x.in(Attraction::getSpotId, spotIds)))
                    .last("LIMIT 8"));
            if (attractions.isEmpty()) {
                return ToolResult.empty();
            }
        } else {
            attractions = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                    .eq(Attraction::getStatus, 1)
                    .orderByDesc(Attraction::getTicketPrice)
                    .last("LIMIT 8"));
        }

        Map<Long, String> spotNames = new HashMap<>();
        List<Long> ids = attractions.stream().map(Attraction::getSpotId)
                .filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            for (ScenicSpot spot : spotMapper.selectBatchIds(ids)) {
                spotNames.put(spot.getId(), spot.getSpotName());
            }
        }

        StringBuilder sb = new StringBuilder();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Attraction a : attractions) {
            String price = a.getTicketPrice() == null || a.getTicketPrice().compareTo(BigDecimal.ZERO) == 0
                    ? "免费" : money(a.getTicketPrice()) + " 元";
            sb.append("• ").append(a.getAttrName()).append("（")
                    .append(spotNames.getOrDefault(a.getSpotId(), "桂林")).append("）：门票 ")
                    .append(price).append("，建议游玩 ")
                    .append(a.getSuggestMinutes() == null ? 60 : a.getSuggestMinutes()).append(" 分钟")
                    .append(a.getBestTimeDesc() == null ? "" : "，最佳时段 " + a.getBestTimeDesc())
                    .append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("景点", a.getAttrName());
            row.put("所属景区", spotNames.getOrDefault(a.getSpotId(), ""));
            row.put("门票", price);
            row.put("建议时长", (a.getSuggestMinutes() == null ? 60 : a.getSuggestMinutes()) + " 分钟");
            row.put("最佳时段", a.getBestTimeDesc());
            rows.add(row);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }
    @SuppressWarnings("unchecked")
    private ToolResult spotRecommend(Map<String, Object> slots) {
        Integer persona = intOrNull(slots.get("persona"));
        String keyword = str(slots.get("spotName"));
        List<Map<String, Object>> list = miniAppService.attractions(null, persona, keyword, null);
        if (list.isEmpty()) {
            return ToolResult.empty();
        }
        List<Map<String, Object>> top = list.subList(0, Math.min(5, list.size()));
        StringBuilder sb = new StringBuilder();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> item : top) {
            String price = toText(item.get("ticketPrice"));
            List<String> personas = item.get("suitablePersonas") instanceof List
                    ? (List<String>) item.get("suitablePersonas") : List.of();
            sb.append("• ").append(item.get("name")).append("（").append(item.get("regionName")).append("）：门票 ")
                    .append("0".equals(price) || price.isBlank() ? "免费" : price + " 元")
                    .append("，爬升 ").append(toText(item.get("climbHeight"))).append(" 米，适合 ")
                    .append(String.join("/", personas)).append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("景点", item.get("name"));
            row.put("区域", item.get("regionName"));
            row.put("门票", price);
            row.put("爬升(米)", item.get("climbHeight"));
            rows.add(row);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    private ToolResult productList(Map<String, Object> slots, int productType, String label) {
        List<ProductCardRow> products = tradeService.listProducts(productType, null, null);
        Integer limit = intOrNull(slots.get("priceLimit"));
        List<ProductCardRow> filtered = products.stream()
                .filter(p -> limit == null || p.getPrice() == null
                        || p.getPrice().compareTo(BigDecimal.valueOf(limit)) <= 0)
                .limit(8).toList();
        if (filtered.isEmpty()) {
            return ToolResult.empty();
        }
        StringBuilder sb = new StringBuilder();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ProductCardRow p : filtered) {
            sb.append("• ").append(p.getProductName()).append("（").append(p.getShopName()).append("）：")
                    .append(money(p.getPrice())).append(" 元/")
                    .append(p.getUnit() == null ? "份" : p.getUnit())
                    .append(p.getOriginPlace() == null ? "" : "，位于 " + p.getOriginPlace())
                    .append("，已售 ").append(p.getSoldCount() == null ? 0 : p.getSoldCount())
                    .append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put(label, p.getProductName());
            row.put("店铺", p.getShopName());
            row.put("价格", money(p.getPrice()) + " 元");
            row.put("已售", p.getSoldCount());
            rows.add(row);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    private ToolResult rural() {
        List<RuralResource> resources = ruralMapper.selectList(Wrappers.<RuralResource>lambdaQuery()
                .eq(RuralResource::getStatus, 1)
                .orderByDesc(RuralResource::getFarmerCount)
                .last("LIMIT 5"));
        List<ProductCardRow> products = tradeService.listProducts(TYPE_FARM_PRODUCT, null, 1)
                .stream().limit(5).toList();
        if (resources.isEmpty() && products.isEmpty()) {
            return ToolResult.empty();
        }
        StringBuilder sb = new StringBuilder();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RuralResource r : resources) {
            sb.append("• 乡村点位 ").append(r.getResourceName()).append("（")
                    .append(r.getCounty() == null ? "" : r.getCounty())
                    .append(r.getVillage() == null ? "" : r.getVillage()).append("）：对接 ")
                    .append(r.getFarmerCount() == null ? 0 : r.getFarmerCount()).append(" 户农户，起步价 ")
                    .append(r.getPriceFrom() == null ? "面议" : money(r.getPriceFrom()) + " 元")
                    .append(r.getBestSeason() == null ? "" : "，最佳季节 " + r.getBestSeason()).append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("乡村点位", r.getResourceName());
            row.put("位置", (r.getCounty() == null ? "" : r.getCounty())
                    + (r.getVillage() == null ? "" : r.getVillage()));
            row.put("对接农户", r.getFarmerCount());
            row.put("起步价", r.getPriceFrom() == null ? "面议" : money(r.getPriceFrom()) + " 元");
            rows.add(row);
        }
        for (ProductCardRow p : products) {
            sb.append("• 农户直供 ").append(p.getProductName()).append("：").append(money(p.getPrice()))
                    .append(" 元/").append(p.getUnit() == null ? "份" : p.getUnit())
                    .append("，来自 ").append(p.getOwnerName()).append("，已售 ")
                    .append(p.getSoldCount() == null ? 0 : p.getSoldCount()).append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("助农产品", p.getProductName());
            row.put("农户", p.getOwnerName());
            row.put("价格", money(p.getPrice()) + " 元");
            row.put("已售", p.getSoldCount());
            rows.add(row);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    private ToolResult crowdNow(Map<String, Object> slots, Context ctx) {
        Long spotId = resolveSpotId(slots, ctx);
        if (spotId == null) {
            return ToolResult.empty();
        }
        TrafficStatService.Realtime realtime;
        try {
            realtime = trafficStatService.realtime(spotId);
        } catch (Exception e) {
            return ToolResult.empty();
        }
        String text = "• " + realtime.spotName() + "：当前在园 " + realtime.currentCount() + " 人，承载率 "
                + realtime.capacityRate() + "%，预警等级 " + realtime.warnLevel() + "，今日累计入园 "
                + realtime.todayTotal() + " 人，最大承载量 " + realtime.maxCapacity() + " 人。\n"
                + "• 设备情况：在线 " + realtime.deviceOnline() + "/" + realtime.deviceTotal()
                + " 台，待同步 " + realtime.pendingSync() + " 条。\n"
                + "• 建议：" + crowdTip(realtime.capacityRate());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("景区", realtime.spotName());
        data.put("当前在园(人)", realtime.currentCount());
        data.put("承载率(%)", realtime.capacityRate());
        data.put("预警等级", realtime.warnLevel());
        data.put("今日累计入园(人)", realtime.todayTotal());
        return new ToolResult(text, data, 1, null);
    }

    /** 客流预测：回答「明天人多吗」，并说明预测依据，不给出无来源的数字 */
    private ToolResult crowdForecast(Map<String, Object> slots, Context ctx) {
        Long spotId = resolveSpotId(slots, ctx);
        if (spotId == null) {
            spotId = firstSpotId();
        }
        if (spotId == null) {
            return ToolResult.empty();
        }
        Integer ahead = intOrNull(slots.get("daysAhead"));
        LocalDate date = LocalDate.now().plusDays(ahead == null ? 1 : ahead);
        // 该景区没有客流数据时，退到第一个有数据的景区，避免直接回答「暂无」
        try {
            if (forecastService.forecast(spotId, date).hours().isEmpty()) {
                Long fallbackSpot = forecastService.firstSpotWithData(date);
                if (fallbackSpot != null) {
                    spotId = fallbackSpot;
                }
            }
        } catch (Exception ignored) {
            // 忽略，走下面的兜底
        }
        TrafficForecastService.Forecast f;
        try {
            f = forecastService.forecast(spotId, date);
        } catch (Exception e) {
            return ToolResult.empty();
        }
        if (f.hours().isEmpty()) {
            return ToolResult.empty();
        }

        StringBuilder sb = new StringBuilder();
        sb.append("• ").append(f.spotName()).append(' ').append(f.date()).append("（")
                .append(TrafficForecastService.weekdayName(f.date().getDayOfWeek())).append("）预测：\n");
        sb.append("• 预计峰值在园 ").append(f.predictedPeak()).append(" 人，出现在 ")
                .append(f.peakHour()).append(" 时，承载率约 ").append(f.peakCapacityRate()).append("%\n");
        sb.append("• 预测依据：").append(f.basisText()).append("；算法：").append(f.algorithm()).append('\n');
        sb.append("• 建议：").append(f.advice());
        for (String caveat : f.caveats()) {
            sb.append("\n• 注意：").append(caveat);
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        f.hours().stream()
                .sorted(Comparator.comparingInt(TrafficForecastService.HourPoint::predictedCount).reversed())
                .limit(5)
                .forEach(p -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("时段", String.format("%02d:00", p.hour()));
                    row.put("预计在园(人)", p.predictedCount());
                    row.put("承载率(%)", p.capacityRate());
                    rows.add(row);
                });

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("景区", f.spotName());
        data.put("日期", f.date().toString());
        data.put("预计峰值(人)", f.predictedPeak());
        data.put("峰值时段", f.peakHour() + " 时");
        data.put("承载率(%)", f.peakCapacityRate());
        data.put("预测方法", f.algorithm());
        data.put("错峰时段", f.offPeakHours());
        return new ToolResult(sb.toString().trim(), data, rows.size(), null);
    }

    private String crowdTip(double rate) {
        if (rate >= 85) {
            return "承载率已接近上限，建议错峰前往或改约次日。";
        }
        if (rate >= 60) {
            return "客流偏多，建议 14:00 前或 16:00 后入园。";
        }
        return "当前客流宽松，适合游览。";
    }

    /** 路线规划：智能体只负责收集条件，真正的寻优交给遗传算法模块 */
    @SuppressWarnings("unchecked")
    private ToolResult routePlan(Map<String, Object> slots, Context ctx) {
        Integer persona = intOrNull(slots.get("persona"));
        List<Integer> personas = persona == null ? List.of(1) : List.of(persona);
        double days = slots.get("days") == null ? 1.0 : Double.parseDouble(String.valueOf(slots.get("days")));
        int budget = slots.get("budget") == null ? 600 : Integer.parseInt(String.valueOf(slots.get("budget")));
        int power = persona == null ? 2 : (persona == 4 || persona == 3 ? 1 : persona == 5 ? 3 : 2);
        List<String> preferences = slots.get("preferences") instanceof List
                ? (List<String>) slots.get("preferences") : List.of();
        Boolean avoidCrowd = Boolean.TRUE.equals(slots.get("avoidCrowd"));
        Boolean needHotel = slots.get("needHotel") == null ? null : Boolean.TRUE.equals(slots.get("needHotel"));

        RoutePlanService.PlanOutcome outcome = routePlanService.plan(new RoutePlanService.PlanCommand(
                ctx.userId(), resolveSpotId(slots, ctx), personas, days, budget, power, null, null, null,
                LocalDate.now().plusDays(1), 3, null, preferences, avoidCrowd, needHotel));

        StringBuilder sb = new StringBuilder();
        sb.append("• 出行条件：").append(days).append(" 天，人均预算 ").append(budget).append(" 元，人群「")
                .append(AgentIntentResolver.personaName(persona)).append("」\n");
        List<Map<String, Object>> rows = new ArrayList<>();
        int index = 1;
        for (var solution : outcome.plan().getSolutions()) {
            StringBuilder chain = new StringBuilder();
            solution.getNodes().forEach(n -> chain.append(chain.length() == 0 ? "" : " → ").append(n.getSpotName()));
            sb.append("• 方案").append(index).append("：").append(solution.getName())
                    .append("，匹配度 ").append(solution.getMatchScore()).append("%")
                    .append("，约 ").append(solution.getTotalHours()).append(" 小时")
                    .append("，人均 ").append(solution.getTotalCost()).append(" 元")
                    .append("，步行 ").append(solution.getTotalWalkKm()).append(" 公里")
                    .append("，爬升 ").append(solution.getTotalClimbM()).append(" 米\n")
                    .append("   行程：").append(chain).append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("方案", solution.getName());
            row.put("路线编号", outcome.routeNos().size() >= index ? outcome.routeNos().get(index - 1) : "");
            row.put("匹配度(%)", solution.getMatchScore());
            row.put("时长(小时)", solution.getTotalHours());
            row.put("人均费用(元)", solution.getTotalCost());
            row.put("爬升(米)", solution.getTotalClimbM());
            row.put("行程", chain.toString());
            rows.add(row);
            index++;
        }
        if (!outcome.plan().getExplain().isEmpty()) {
            sb.append("• 算法说明：").append(String.join("；", outcome.plan().getExplain())).append('\n');
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    private ToolResult myOrders(Context ctx) {
        if (ctx.userId() == null) {
            return ToolResult.empty();
        }
        var page = tradeService.myOrders(ctx.userId(), 1, 5);
        if (page.getRecords() == null || page.getRecords().isEmpty()) {
            return ToolResult.empty();
        }
        StringBuilder sb = new StringBuilder();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TradeService.OrderView view : page.getRecords()) {
            BizOrder order = view.order();
            String statusName = ManageOrderService.orderStatusName(order.getOrderStatus());
            sb.append("• 订单 ").append(order.getOrderNo()).append("：").append(statusName)
                    .append("，实付 ").append(money(order.getPayAmount())).append(" 元，平台佣金 ")
                    .append(money(order.getCommissionAmount())).append(" 元，履约方实收 ")
                    .append(money(order.getOwnerAmount())).append(" 元\n");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("订单号", order.getOrderNo());
            row.put("状态", statusName);
            row.put("实付(元)", money(order.getPayAmount()));
            row.put("佣金(元)", money(order.getCommissionAmount()));
            row.put("下单时间", String.valueOf(order.getCreatedAt()).replace('T', ' '));
            rows.add(row);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }
    /* ---------------- 管理端工具 ---------------- */

    private ToolResult orderStats(Map<String, Object> slots, Context ctx) {
        // 口径优先取 rangeType（本月 / 上月 / 近30天 / 本周 / 今天 / 昨天），没有才退回天数
        String rangeCode = str(slots.get("rangeType"));
        com.guilin.tourism.service.manage.OrderAnalyticsService.RangeType type =
                com.guilin.tourism.service.manage.OrderAnalyticsService.parse(rangeCode);
        if (rangeCode == null && intOrNull(slots.get("daysRange")) != null) {
            int days = intOrNull(slots.get("daysRange"));
            type = days <= 1
                    ? com.guilin.tourism.service.manage.OrderAnalyticsService.RangeType.TODAY
                    : (days <= 7
                        ? com.guilin.tourism.service.manage.OrderAnalyticsService.RangeType.LAST_7
                        : com.guilin.tourism.service.manage.OrderAnalyticsService.RangeType.LAST_30);
        }
        // 数据范围：景区管理员只看自己景区，平台管理员看全平台
        Long scopeSpotId = ctx == null ? null : ctx.spotId();
        com.guilin.tourism.service.manage.OrderAnalyticsService.Analysis analysis =
                orderAnalyticsService.analyze(type, scopeSpotId);

        StringBuilder sb = new StringBuilder(orderAnalyticsService.render(analysis));
        // 平台累计口径：与「本期」区分开，避免管理者把累计当成当期
        ManageOrderService.OrderStats stats = manageOrderService.stats();
        sb.append("\n【平台累计（全周期）】订单 ").append(stats.total()).append(" 笔，成交额 ")
                .append(money(stats.totalAmount())).append(" 元，累计佣金 ")
                .append(money(stats.commissionAmount())).append(" 元，履约方实收 ")
                .append(money(stats.farmerAmount())).append(" 元；待付款 ").append(stats.unpaid())
                .append(" 笔，已支付 ").append(stats.paid()).append(" 笔，已完成 ")
                .append(stats.finished()).append(" 笔，退款中 ").append(stats.refunding()).append(" 笔。");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("统计口径", analysis.rangeLabel());
        data.put("统计区间", analysis.periodText());
        data.put("对比口径", analysis.compareText());
        data.put("订单量(笔)", analysis.orders());
        data.put("订单金额(元)", money(analysis.amount()));
        data.put("客单价(元)", money(analysis.avgTicket()));
        data.put("平台佣金(元)", money(analysis.commission()));
        data.put("助农订单(笔)", analysis.farmerOrders());
        data.put("助农占比(%)", analysis.farmerRatio());
        data.put("订单量环比(%)", analysis.ordersDelta() == null ? "—" : analysis.ordersDelta());
        data.put("金额环比(%)", analysis.amountDelta() == null ? "—" : analysis.amountDelta());
        data.put("客流(人次)", analysis.traffic());
        data.put("客流环比(%)", analysis.trafficDelta() == null ? "—" : analysis.trafficDelta());
        data.put("待付款(笔)", analysis.unpaid());
        data.put("退款(笔)", analysis.refunded());

        List<List<String>> tableRows = new ArrayList<>();
        for (com.guilin.tourism.service.manage.OrderAnalyticsService.SpotChange s : analysis.spotChanges()) {
            tableRows.add(List.of(s.spotName(), String.valueOf(s.orders()), String.valueOf(s.prevOrders()),
                    (s.deltaOrders() > 0 ? "+" : "") + s.deltaOrders(),
                    s.deltaPct() == null ? "—" : (s.deltaPct() >= 0 ? "+" : "") + s.deltaPct() + "%",
                    money(s.amount())));
        }
        // 前端表格：把景区维度的变化拆解直接给出来（口径 → 景区 → 变化）
        data.put("columns", List.of("景区", "本期订单(笔)", "对比期订单(笔)", "订单变化(笔)", "变化幅度", "成交额(元)"));
        data.put("rows", tableRows);
        return new ToolResult(sb.toString().trim(), data, (int) analysis.orders(), null);
    }

    private ToolResult orderList(Map<String, Object> slots, Context ctx) {
        Integer status = intOrNull(slots.get("orderStatus"));
        Long scopeSpotId = ctx == null ? null : ctx.spotId();
        var records = orderMapper.selectList(Wrappers.<BizOrder>lambdaQuery()
                .eq(status != null, BizOrder::getOrderStatus, status)
                .eq(scopeSpotId != null, BizOrder::getSpotId, scopeSpotId)
                .orderByDesc(BizOrder::getId)
                .last("LIMIT 10"));
        var page = com.guilin.tourism.common.api.PageResult.of(records.size(), 1L, 10L, records);
        if (page.getRecords() == null || page.getRecords().isEmpty()) {
            return ToolResult.empty();
        }
        StringBuilder sb = new StringBuilder();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (BizOrder order : page.getRecords()) {
            sb.append("• ").append(order.getOrderNo()).append("：")
                    .append(ManageOrderService.orderStatusName(order.getOrderStatus()))
                    .append("，金额 ").append(money(order.getPayAmount())).append(" 元，佣金 ")
                    .append(money(order.getCommissionAmount())).append(" 元，下单时间 ")
                    .append(String.valueOf(order.getCreatedAt()).replace('T', ' ')).append('\n');
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("订单号", order.getOrderNo());
            row.put("状态", ManageOrderService.orderStatusName(order.getOrderStatus()));
            row.put("金额(元)", money(order.getPayAmount()));
            row.put("佣金(元)", money(order.getCommissionAmount()));
            row.put("下单时间", String.valueOf(order.getCreatedAt()).replace('T', ' '));
            rows.add(row);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    private ToolResult trafficStats(Context ctx) {
        Long spotId = ctx.spotId() == null ? firstSpotId() : ctx.spotId();
        if (spotId == null) {
            return ToolResult.empty();
        }
        ScenicSpot spot = spotService.getRequired(spotId);
        List<TrafficStatService.DailyTraffic> history = trafficStatService.history(
                spotId, LocalDate.now().minusDays(6), LocalDate.now());
        if (history.isEmpty()) {
            return ToolResult.empty();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("• 统计口径：").append(spot.getSpotName()).append(" 近 7 天（取自小时统计表，不扫原始大表）\n");
        List<Map<String, Object>> rows = new ArrayList<>();
        int maxPeak = history.stream().mapToInt(TrafficStatService.DailyTraffic::peakCount).max().orElse(0);
        for (TrafficStatService.DailyTraffic day : history) {
            sb.append("• ").append(day.statDate()).append("：峰值在园 ").append(day.peakCount())
                    .append(" 人，承载率峰值 ").append(day.peakCapacityRate()).append("%，当日累计入园 ")
                    .append(day.totalIn()).append(" 人\n");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("日期", day.statDate());
            row.put("峰值在园(人)", day.peakCount());
            row.put("累计入园(人)", day.totalIn());
            row.put("承载率峰值(%)", day.peakCapacityRate());
            rows.add(row);
        }
        sb.append("• 近 7 天该景区峰值为 ").append(maxPeak).append(" 人。");
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    private ToolResult visitorProfile() {
        VisitorProfileService.ProfileOverview overview = visitorProfileService.overview();
        StringBuilder sb = new StringBuilder();
        sb.append("• 累计游客 ").append(overview.visitorCount()).append(" 人，人均停留 ")
                .append(overview.avgStayDays()).append(" 天，人均消费 ").append(money(overview.avgAmount()))
                .append(" 元，乡村消费 ").append(money(overview.ruralAmount())).append(" 元\n");
        sb.append("• 人群标签分布：").append(distributionText(overview.personas())).append('\n');
        sb.append("• 来源地分布：").append(distributionText(overview.sources())).append('\n');
        sb.append("• 年龄分布：").append(distributionText(overview.ages()));
        if (overview.tags() != null && !overview.tags().isEmpty()) {
            sb.append("\n• 高频偏好标签：").append(String.join("、", overview.tags()));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("累计游客(人)", overview.visitorCount());
        data.put("人均停留(天)", overview.avgStayDays());
        data.put("人均消费(元)", money(overview.avgAmount()));
        data.put("人群标签", distributionRows(overview.personas()));
        data.put("来源地", distributionRows(overview.sources()));
        return new ToolResult(sb.toString().trim(), data, 1, null);
    }

    private ToolResult productStats() {
        List<DistributionRow> sales = manageProductService.salesRanking();
        List<DistributionRow> amount = manageProductService.amountRanking();
        if (sales.isEmpty() && amount.isEmpty()) {
            return ToolResult.empty();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("• 销量排行：\n");
        for (DistributionRow row : sales.stream().limit(5).toList()) {
            sb.append("   - ").append(row.getLabel()).append("：").append(row.getValue()).append(" 件\n");
        }
        sb.append("• 销售额排行：\n");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (DistributionRow row : amount.stream().limit(5).toList()) {
            sb.append("   - ").append(row.getLabel()).append("：").append(row.getValue()).append(" 元\n");
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("商品", row.getLabel());
            item.put("销售额(元)", row.getValue());
            rows.add(item);
        }
        return new ToolResult(sb.toString().trim(), rows, rows.size(), null);
    }

    /** Text2SQL：编译 → 安全校验 → 只读执行（校验不通过时由编排器给出拦截原因） */
    private ToolResult sqlQuery(Map<String, Object> slots) {
        String sql = str(slots.get("sql"));
        Text2SqlService.GuardResult guard = text2SqlService.guard(sql);
        if (!guard.allowed()) {
            return new ToolResult("__BLOCKED__" + guard.reason(), null, 0, sql);
        }
        Text2SqlService.QueryResult result = text2SqlService.execute(guard.sql());
        StringBuilder sb = new StringBuilder();
        sb.append("• 查询语句：").append(result.sql()).append('\n');
        sb.append("• 返回 ").append(result.rowCount()).append(" 行，列：")
                .append(String.join("、", result.columns())).append('\n');
        int index = 0;
        for (List<String> row : result.rows()) {
            if (index++ >= 10) {
                sb.append("   …（仅展示前 10 行）\n");
                break;
            }
            sb.append("   - ").append(String.join(" | ", row)).append('\n');
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sql", result.sql());
        data.put("columns", result.columns());
        data.put("rows", result.rows());
        data.put("rowCount", result.rowCount());
        // 一句话出图：根据列类型与提问措辞自动选图，前端直接渲染
        String question = slots.get("_question") == null ? "" : String.valueOf(slots.get("_question"));
        ChartAdvisor.ChartSpec chart = chartAdvisor.advise(result.columns(), result.rows(), question);
        if (chart != null) {
            data.put("chart", chart);
            sb.append("\n• 已自动生成").append(chartLabel(chart.type())).append("：").append(chart.reason());
        }
        return new ToolResult(sb.toString().trim(), data, result.rowCount(), result.sql());
    }

    /* ---------------- 高危写操作（二次确认后才执行） ---------------- */

    public ToolResult executeConfirmedAction(String toolCode, Map<String, Object> slots, Context ctx) {
        try {
            return switch (toolCode) {
                case "spot.create" -> createSpot(slots, ctx);
                case "notice.publish" -> publishNotice(slots, ctx);
                case "spot.update" -> spotUpdate(slots);
                case "spot.offline" -> spotOffline(slots);
                case "notice.delete" -> noticeDelete(slots);
                case "product.shelf" -> productShelf(slots);
                case "product.audit" -> productAudit(slots, ctx);
                case "batch.import" -> batchImport(slots, ctx);
                default -> ToolResult.empty();
            };
        } catch (RuntimeException ex) {
            return fail(ex.getMessage() == null ? "执行时出现异常，请稍后重试。" : ex.getMessage());
        }
    }

    private ToolResult createSpot(Map<String, Object> slots, Context ctx) {
        Attraction attraction = new Attraction();
        attraction.setAttrName(str(slots.get("spotName")));
        attraction.setAttrType(1);
        // 未指定景区时落到第一个在营景区，避免新增失败
        Long targetSpot = resolveSpotId(slots, ctx);
        if (targetSpot == null) {
            targetSpot = firstSpotId();
        }
        attraction.setSpotId(targetSpot);
        attraction.setTicketPrice(slots.get("ticketPrice") == null ? BigDecimal.ZERO
                : BigDecimal.valueOf(Long.parseLong(String.valueOf(slots.get("ticketPrice")))));
        attraction.setSuggestMinutes(90);
        attraction.setRegionName("桂林");
        attraction.setIntro("由管理端智能体按自然语言指令新增，参与小程序景区详情与智能路线规划");
        Attraction saved = manageScenicService.saveAttraction(attraction);
        String text = "• 景点名称：" + saved.getAttrName() + "（编号 " + saved.getAttrCode() + "）\n"
                + "• 门票价格：" + money(saved.getTicketPrice()) + " 元\n"
                + "• 所属景区：" + spotLabel(saved.getSpotId()) + "\n"
                + "• 状态：已上架，已同步到小程序景区详情与路线规划候选点位";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("景点", saved.getAttrName());
        data.put("编号", saved.getAttrCode());
        data.put("门票(元)", money(saved.getTicketPrice()));
        return new ToolResult(text, data, 1, null);
    }

    private ToolResult publishNotice(Map<String, Object> slots, Context ctx) {
        ContentArticle article = new ContentArticle();
        article.setTitle(str(slots.get("title")));
        article.setCategory(1);
        article.setSummary("由管理端智能体发布");
        article.setContent(str(slots.get("title")) + "。本公告由平台智能体根据管理员指令发布，小程序端同步展示。");
        article.setIsTop(1);
        article.setPublishStatus(1);
        article.setSpotId(resolveSpotId(slots, ctx));
        ContentArticle saved = manageScenicService.saveNotice(article);
        String text = "• 公告标题：" + saved.getTitle() + "（编号 " + saved.getId() + "）\n"
                + "• 状态：已发布并置顶，小程序首页会以弹窗形式推送给游客";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("公告", saved.getTitle());
        data.put("状态", "已发布并置顶");
        return new ToolResult(text, data, 1, null);
    }

    /* ---------------- 定位与附近：无需地图 Key 也能跑 ---------------- */

    /** 桂林市中心（象鼻山附近）作为没拿到定位时的兜底中心点 */
    private static final double DEFAULT_LAT = 25.273566;
    private static final double DEFAULT_LNG = 110.290063;

    /** 「七星公园 55」——批量导入时用空格把名称和票价写在一起 */
    private static final Pattern NAME_PRICE =
            Pattern.compile("^(.+?)[\\s:：]+(\\d{1,5}(?:\\.\\d{1,2})?)$");

    private ToolResult locateMe(Map<String, Object> slots) {
        Double lat = dbl(slots.get("lat"));
        Double lng = dbl(slots.get("lng"));
        if (lat == null || lng == null) {
            return new ToolResult("还没有拿到你的位置。请在浏览器弹窗里允许定位授权；"
                    + "如果不方便授权，也可以直接把坐标发给我，例如「我在 25.2736,110.2901」。", null, 0, null);
        }
        List<Map<String, Object>> rows = nearbyRows(lat, lng, 3000, 3);
        StringBuilder sb = new StringBuilder();
        sb.append("• 当前位置：").append(String.format(java.util.Locale.ROOT, "%.4f, %.4f", lat, lng)).append('\n');
        sb.append("• 定位来源：浏览器 Geolocation（WGS-84 坐标系，室外误差约 10~50 米，室内可能上百米）\n");
        sb.append("• 坐标系提示：高德 / 腾讯地图使用 GCJ-02，与 WGS-84 直接叠加会有约 300~500 米偏移，"
                + "导航链接已按 coordinate=wgs84 声明\n");
        if (rows.isEmpty()) {
            sb.append("• 周边 3 公里内暂无平台收录的景点，可换到景区附近再试");
        } else {
            sb.append("• 你附近最近的 ").append(rows.size()).append(" 个点位：\n");
            for (Map<String, Object> row : rows) {
                sb.append("  - ").append(row.get("名称")).append("（").append(row.get("类型")).append("，约 ")
                        .append(row.get("距离文本")).append("）\n");
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("纬度", lat);
        data.put("经度", lng);
        data.put("坐标系", "WGS-84");
        data.put("附近", rows);
        data.put("导航链接", "https://uri.amap.com/marker?position=" + lng + "," + lat
                + "&name=" + urlEncode("我的位置") + "&coordinate=wgs84&callnative=1&src=youban");
        return new ToolResult(sb.toString().trim(), data, rows.size(), null);
    }

    private ToolResult geoNearby(Map<String, Object> slots) {
        Double lat = dbl(slots.get("lat"));
        Double lng = dbl(slots.get("lng"));
        Integer radius = intOrNull(slots.get("radius"));
        int meters = radius == null || radius <= 0 ? 5000 : Math.min(radius, 50000);
        boolean located = lat != null && lng != null;
        double centerLat = located ? lat : DEFAULT_LAT;
        double centerLng = located ? lng : DEFAULT_LNG;

        List<Map<String, Object>> rows = nearbyRows(centerLat, centerLng, meters, 5);
        StringBuilder sb = new StringBuilder();
        sb.append(located ? "• 以你的当前位置为中心" : "• 没有拿到定位，先以桂林市中心（象鼻山）为中心")
                .append("，半径 ").append(meters >= 1000 ? (meters / 1000) + " 公里" : meters + " 米")
                .append("内找到 ").append(rows.size()).append(" 个点位：\n");
        for (Map<String, Object> row : rows) {
            sb.append("  - ").append(row.get("名称")).append("（").append(row.get("类型")).append("，直线距离约 ")
                    .append(row.get("距离文本")).append("）\n");
        }
        if (!located) {
            sb.append("\n允许浏览器定位后，这个结果会换成你真实位置周边。");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("中心点", String.format(java.util.Locale.ROOT, "%.4f, %.4f", centerLat, centerLng));
        data.put("定位来源", located ? "浏览器 Geolocation" : "默认中心点");
        data.put("半径(米)", meters);
        data.put("点位", rows);
        return new ToolResult(sb.toString().trim(), data, rows.size(), null);
    }

    /** 用直线距离（haversine）算附近点位：地图 SDK 不可用时也能给出可解释的距离 */
    private List<Map<String, Object>> nearbyRows(double lat, double lng, int radius, int limit) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Attraction a : attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .eq(Attraction::getStatus, 1)
                .isNotNull(Attraction::getLatitude).isNotNull(Attraction::getLongitude))) {
            double distance = haversine(lat, lng, a.getLatitude().doubleValue(), a.getLongitude().doubleValue());
            if (distance <= radius) {
                rows.add(nearbyRow("景点", a.getAttrName(), distance, a.getLatitude(), a.getLongitude(), a.getSpotId()));
            }
        }
        for (ScenicSpot s : spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1)
                .isNotNull(ScenicSpot::getLatitude).isNotNull(ScenicSpot::getLongitude))) {
            double distance = haversine(lat, lng, s.getLatitude().doubleValue(), s.getLongitude().doubleValue());
            if (distance <= radius) {
                rows.add(nearbyRow("景区", s.getSpotName(), distance, s.getLatitude(), s.getLongitude(), s.getId()));
            }
        }
        // 距离用 Math.round 存的是 Long，不能直接强转 double，统一走 Number
        rows.sort(Comparator.comparingDouble(m -> ((Number) m.get("距离(米)")).doubleValue()));
        return rows.size() > limit ? new ArrayList<>(rows.subList(0, limit)) : rows;
    }

    private Map<String, Object> nearbyRow(String type, String name, double distance,
                                          BigDecimal lat, BigDecimal lng, Long spotId) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("类型", type);
        row.put("名称", name);
        row.put("距离(米)", Math.round(distance));
        row.put("距离文本", distance >= 1000
                ? String.format(java.util.Locale.ROOT, "%.1f 公里", distance / 1000)
                : Math.round(distance) + " 米");
        row.put("所属景区", spotId);
        row.put("导航链接", "https://uri.amap.com/marker?position=" + lng + "," + lat
                + "&name=" + urlEncode(name) + "&coordinate=wgs84&src=youban");
        return row;
    }

    private static double haversine(double lat1, double lng1, double lat2, double lng2) {
        double earth = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * earth * Math.asin(Math.sqrt(a));
    }

    private static String urlEncode(String text) {
        return java.net.URLEncoder.encode(text == null ? "" : text, java.nio.charset.StandardCharsets.UTF_8);
    }

    /* ---------------- 对话式写操作落地 ---------------- */

    private ToolResult spotUpdate(Map<String, Object> slots) {
        String name = targetName(slots);
        BigDecimal price = slots.get("targetPrice") == null ? null
                : new BigDecimal(String.valueOf(slots.get("targetPrice")));
        if (name == null || price == null) {
            return fail("需要景点名称和新价格，例如「把象鼻山门票改成 60 元」。");
        }
        List<Attraction> found = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .like(Attraction::getAttrName, name).last("LIMIT 1"));
        if (found.isEmpty()) {
            return fail("平台里没有找到景点「" + name + "」，请先确认名称。");
        }
        Attraction attraction = found.get(0);
        BigDecimal before = attraction.getTicketPrice();
        attraction.setTicketPrice(price);
        Attraction saved = manageScenicService.saveAttraction(attraction);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("景点", saved.getAttrName());
        data.put("原价(元)", money(before));
        data.put("现价(元)", money(saved.getTicketPrice()));
        return new ToolResult("• 已修改：" + saved.getAttrName() + "\n"
                + "• 门票价格：" + money(before) + " → " + money(saved.getTicketPrice()) + " 元\n"
                + "• 已同步到小程序景点详情与路线预算", data, 1, null);
    }

    private ToolResult spotOffline(Map<String, Object> slots) {
        String name = targetName(slots);
        if (name == null) {
            return fail("需要景点或景区名称，例如「把七星公园下架」。");
        }
        List<ScenicSpot> spots = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getSpotName, name).last("LIMIT 1"));
        if (!spots.isEmpty()) {
            manageScenicService.disableSpot(spots.get(0).getId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("景区", spots.get(0).getSpotName());
            data.put("状态", "已停用");
            return new ToolResult("• 已停用景区：" + spots.get(0).getSpotName()
                    + "\n• 停用后小程序不再展示该景区，已生成行程不受影响", data, 1, null);
        }
        List<Attraction> found = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .like(Attraction::getAttrName, name).last("LIMIT 1"));
        if (found.isEmpty()) {
            return fail("平台里没有找到「" + name + "」，请确认名称。");
        }
        Attraction saved = manageScenicService.changeAttractionStatus(found.get(0).getId(), 0);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("景点", saved.getAttrName());
        data.put("状态", "已下架");
        return new ToolResult("• 已下架景点：" + saved.getAttrName() + "\n• 停止参与新的路线规划，历史行程保留",
                data, 1, null);
    }

    private ToolResult noticeDelete(Map<String, Object> slots) {
        String title = str(slots.get("title")) == null ? targetName(slots) : str(slots.get("title"));
        if (title == null) {
            return fail("需要公告标题，例如「删除公告：遇龙河今日限流」。");
        }
        List<ContentArticle> found = articleMapper.selectList(Wrappers.<ContentArticle>lambdaQuery()
                .eq(ContentArticle::getCategory, 1)
                .like(ContentArticle::getTitle, title).last("LIMIT 1"));
        if (found.isEmpty()) {
            return fail("没有找到标题包含「" + title + "」的公告。");
        }
        ContentArticle article = found.get(0);
        manageScenicService.deleteNotice(article.getId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("公告", article.getTitle());
        data.put("状态", "已删除");
        return new ToolResult("• 已删除公告：" + article.getTitle() + "\n• 小程序首页不再展示该公告", data, 1, null);
    }

    private ToolResult productShelf(Map<String, Object> slots) {
        Product product = findProduct(targetName(slots));
        if (product == null) {
            return fail("没有找到该商品，请确认名称（例如「把竹筒饭套餐上架」）。");
        }
        String action = str(slots.get("action"));
        boolean onShelf = !"下架".equals(action) && !"停售".equals(action);
        Product saved = manageProductService.changeStatus(product.getId(), onShelf);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("商品", saved.getProductName());
        data.put("状态", onShelf ? "已上架" : "已下架");
        return new ToolResult("• 商品：" + saved.getProductName() + "\n• 当前状态：" + (onShelf ? "已上架" : "已下架")
                + "\n• 库存 " + saved.getStock() + "，售价 " + money(saved.getPrice()) + " 元", data, 1, null);
    }

    private ToolResult productAudit(Map<String, Object> slots, Context ctx) {
        Product product = findProduct(targetName(slots));
        if (product == null) {
            return fail("没有找到待审核商品，请确认名称（例如「审核通过商品：荔浦芋头 5 斤装」）。");
        }
        boolean approved = !"驳回".equals(str(slots.get("action")));
        Product saved = manageProductService.audit(product.getId(), approved,
                approved ? "智能体按管理员指令审核通过" : "智能体按管理员指令驳回，请补充产地证明与质检信息后重新提交",
                ctx == null ? null : ctx.userId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("商品", saved.getProductName());
        data.put("审核结果", approved ? "通过（已自动上架）" : "驳回（已强制下架）");
        return new ToolResult("• 商品：" + saved.getProductName() + "\n• 审核结果："
                + (approved ? "通过，已自动上架并在小程序展示" : "驳回，已通知农户补充材料"), data, 1, null);
    }

    private ToolResult batchImport(Map<String, Object> slots, Context ctx) {
        List<String> lines = new ArrayList<>();
        Object raw = slots.get("rows");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    lines.add(String.valueOf(item));
                }
            }
        } else if (raw != null) {
            for (String line : String.valueOf(raw).split("[\\n;；]+")) {
                if (!line.isBlank()) {
                    lines.add(line);
                }
            }
        }
        if (lines.isEmpty()) {
            return fail("没有可导入的数据。每行一条，格式「名称,门票价,所属景区」，例如「七星公园,55,象鼻山」。");
        }
        Long defaultSpot = resolveSpotId(slots, ctx);
        if (defaultSpot == null) {
            defaultSpot = firstSpotId();
        }
        List<Map<String, Object>> created = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.split("[,，|\\t]");
            // 兼容「七星公园 55」这种用空格把名称和票价写在一起的分隔
            if (parts.length == 1) {
                Matcher sep = NAME_PRICE.matcher(parts[0].trim());
                if (sep.matches()) {
                    parts = new String[]{sep.group(1), sep.group(2)};
                }
            }
            String name = parts.length > 0 ? parts[0].trim() : "";
            if (name.length() < 2) {
                failed.add(line.trim() + "（名称太短）");
                continue;
            }
            try {
                Attraction attraction = new Attraction();
                attraction.setAttrName(name);
                attraction.setAttrType(1);
                attraction.setSpotId(parts.length > 2 && !parts[2].isBlank()
                        ? resolveSpotId(Map.of("spotName", parts[2].trim()), ctx) : defaultSpot);
                attraction.setTicketPrice(parts.length > 1 && !parts[1].isBlank()
                        ? new BigDecimal(parts[1].trim()) : BigDecimal.ZERO);
                attraction.setSuggestMinutes(90);
                attraction.setRegionName("桂林");
                attraction.setStatus(1);
                attraction.setIntro("由管理端智能体批量导入");
                Attraction saved = manageScenicService.saveAttraction(attraction);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("景点", saved.getAttrName());
                row.put("编号", saved.getAttrCode());
                row.put("门票(元)", money(saved.getTicketPrice()));
                created.add(row);
            } catch (RuntimeException ex) {
                failed.add(name + "（" + ex.getMessage() + "）");
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("• 共收到 ").append(lines.size()).append(" 条，成功导入 ").append(created.size())
                .append(" 条，失败 ").append(failed.size()).append(" 条\n");
        created.stream().limit(5).forEach(row -> sb.append("  - ").append(row.get("景点"))
                .append("（").append(row.get("编号")).append("）\n"));
        if (!failed.isEmpty()) {
            sb.append("• 失败明细：").append(String.join("；", failed));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("成功", created);
        data.put("失败", failed);
        return new ToolResult(sb.toString().trim(), data, created.size(), null);
    }

    private Product findProduct(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        var page = manageProductService.page(
                new ManageProductService.ProductQuery(null, null, null, null, name), 1, 5);
        return page.getRecords().isEmpty() ? null : page.getRecords().get(0);
    }

    /** 写操作的确认卡片要能显示「改的是谁」：优先 productName/title，其次 targetName/spotName */
    private static String targetName(Map<String, Object> slots) {
        for (String key : List.of("productName", "title", "targetName", "spotName")) {
            String value = str(slots.get(key));
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static ToolResult fail(String message) {
        return new ToolResult("• 未能执行：" + message, null, 0, null);
    }

    private static Double dbl(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /* ---------------- 工具方法 ---------------- */

    private Long resolveSpotId(Map<String, Object> slots, Context ctx) {
        String name = str(slots.get("spotName"));
        if (name != null) {
            List<ScenicSpot> spots = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                    .like(ScenicSpot::getSpotName, name).last("LIMIT 1"));
            if (!spots.isEmpty()) {
                return spots.get(0).getId();
            }
            List<Attraction> attractions = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                    .like(Attraction::getAttrName, name).last("LIMIT 1"));
            if (!attractions.isEmpty()) {
                return attractions.get(0).getSpotId();
            }
            // 兜底：用户说「漓江景区」而库里只有「漓江」时，去掉后缀再试一次
            String core = name.replaceAll("(风景区|景区|景点|公园)$", "");
            if (!core.equals(name) && core.length() >= 2) {
                List<ScenicSpot> retry = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                        .like(ScenicSpot::getSpotName, core).last("LIMIT 1"));
                if (!retry.isEmpty()) {
                    return retry.get(0).getId();
                }
                List<Attraction> retryAttr = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                        .like(Attraction::getAttrName, core).last("LIMIT 1"));
                if (!retryAttr.isEmpty()) {
                    return retryAttr.get(0).getSpotId();
                }
            }
        }
        return ctx.spotId();
    }

    private Long firstSpotId() {
        List<ScenicSpot> spots = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1).orderByAsc(ScenicSpot::getId).last("LIMIT 1"));
        return spots.isEmpty() ? null : spots.get(0).getId();
    }

    private String spotLabel(Long spotId) {
        if (spotId == null) {
            return "未指定";
        }
        ScenicSpot spot = spotMapper.selectById(spotId);
        return spot == null ? "未指定" : spot.getSpotName();
    }

    private String distributionText(List<VisitorProfileService.Distribution> list) {
        if (list == null || list.isEmpty()) {
            return "暂无数据";
        }
        List<String> parts = new ArrayList<>();
        list.stream().limit(5).forEach(d -> parts.add(d.label() + " " + d.count() + " 人（" + d.percent() + "%）"));
        return String.join("，", parts);
    }

    private List<Map<String, Object>> distributionRows(List<VisitorProfileService.Distribution> list) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (list == null) {
            return rows;
        }
        for (VisitorProfileService.Distribution d : list.stream().limit(6).toList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("维度", d.label());
            row.put("人数", d.count());
            row.put("占比", d.percent() + "%");
            rows.add(row);
        }
        return rows;
    }

    private String chartLabel(String type) {
        return switch (type) {
            case "line" -> "折线图";
            case "pie" -> "饼图";
            default -> "条形图";
        };
    }

    private static String money(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static String money(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static String toText(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String str(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static Integer intOrNull(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return (int) Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
