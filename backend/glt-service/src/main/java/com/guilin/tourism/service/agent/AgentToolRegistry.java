package com.guilin.tourism.service.agent;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 智能体工具白名单注册表。
 *
 * <p>这是「大模型不能直接碰数据库」这条红线的落地方式：模型只能从这份清单里选一个工具，
 * 每个工具背后是我们写好的参数化查询（或既有的业务服务方法），模型既看不到也不允许写 SQL。</p>
 *
 * <p>只有 {@code sql.select} 例外——那是给平台管理员的只读即席查询，
 * 需要再经过 {@link Text2SqlService} 的语句白名单与关键字黑名单双重校验。</p>
 */
@Component
public class AgentToolRegistry {

    /**
     * @param code        工具编码
     * @param name        工具名称
     * @param description 给大模型看的能力描述（会拼进系统提示词）
     * @param permission  触发该工具所需的最低权限
     * @param highRisk    是否高危（需要二次确认）
     * @param required    必填槽位，缺失时智能体会反问补槽
     * @param sample      示例问法
     */
    public record Tool(String code, String name, String description, AgentPermission permission,
                       boolean highRisk, List<String> required, String sample) {
    }

    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public AgentToolRegistry() {
        register(new Tool("agent.help", "能力清单", "说明智能体能做什么、不能做什么", AgentPermission.VISITOR,
                false, List.of(), "你能做什么？"));
        register(new Tool("spot.info", "景点信息", "按名称或关键词查询景点门票价格、开放时间、建议游玩时长", AgentPermission.VISITOR,
                false, List.of(), "象鼻山门票多少钱"));
        register(new Tool("spot.recommend", "景点推荐", "按人群标签（亲子/老年/摄影/徒步）与关键词推荐景点", AgentPermission.VISITOR,
                false, List.of(), "推荐适合亲子的景点"));
        register(new Tool("stay.list", "民宿酒店", "按景区、价格上限查询平台入驻的民宿与酒店房型", AgentPermission.VISITOR,
                false, List.of(), "推荐遇龙河附近 300 元以内的民宿"));
        register(new Tool("food.list", "餐饮服务", "查询景区周边餐饮套餐与特色美食", AgentPermission.VISITOR,
                false, List.of(), "景区附近有什么好吃的"));
        register(new Tool("rural.list", "乡村助农", "查询乡村旅游点位、农家体验与农户直供农产品", AgentPermission.VISITOR,
                false, List.of(), "有什么乡村体验和土特产"));
        register(new Tool("traffic.now", "实时客流", "查询景区当前在园人数、承载率与错峰建议", AgentPermission.VISITOR,
                false, List.of(), "现在象鼻山人多吗"));
        register(new Tool("traffic.forecast", "客流预测", "预测未来某天的小时级客流、峰值时段与错峰建议（周内模式法，可解释）",
                AgentPermission.VISITOR, false, List.of(), "明天遇龙河人多吗"));
        register(new Tool("route.plan", "路线规划", "收集出行天数、预算、人群标签后，调用遗传算法模块生成多套行程方案",
                AgentPermission.VISITOR, false, List.of("days"), "帮我规划桂林3天2000元的行程"));
        register(new Tool("order.mine", "我的订单", "查询本人订单状态、金额与分成", AgentPermission.VISITOR,
                false, List.of(), "我的订单到哪一步了"));

        register(new Tool("order.stats", "订单经营分析",
                "按自然月口径（本月/上月/近7天/近30天）统计订单量、成交额、客单价、助农占比，"
                        + "并给出环比变化、景区结构拆解、原因分析与可执行的运营建议",
                AgentPermission.OPERATOR, false, List.of(), "本月订单情况怎么样？"));
        register(new Tool("order.list", "订单明细", "按状态、关键词查询订单明细列表", AgentPermission.OPERATOR,
                false, List.of(), "查询所有已支付订单"));
        register(new Tool("traffic.stats", "客流统计", "景区客流趋势与峰值统计", AgentPermission.OPERATOR,
                false, List.of(), "最近的客流趋势怎么样"));
        register(new Tool("profile.stats", "游客画像", "游客来源地、年龄、人群标签与消费偏好分布", AgentPermission.OPERATOR,
                false, List.of(), "分析一下游客画像"));
        register(new Tool("product.stats", "助农商品统计", "助农产品销量与销售额排行", AgentPermission.OPERATOR,
                false, List.of(), "助农商品销量排行"));

        register(new Tool("geo.nearby", "附近资源", "根据当前定位查询附近的景区、景点与乡村旅游点，给出直线距离与方位",
                AgentPermission.VISITOR, false, List.of(), "离我最近的景区有多远"));
        register(new Tool("geo.locate", "定位与导航", "识别当前所在位置、最近的景区，并给出前往目的地的方向与距离",
                AgentPermission.VISITOR, false, List.of(), "我在哪？怎么去象鼻山"));

        register(new Tool("spot.create", "新增景点", "新增一个景点到指定景区（高危，需二次确认）", AgentPermission.ADMIN,
                true, List.of("spotName", "ticketPrice"), "新增一个景点：七星公园，门票55元"));
        register(new Tool("notice.publish", "发布公告", "发布景区公告并推送到小程序首页（高危，需二次确认）", AgentPermission.ADMIN,
                true, List.of("title"), "发布公告：遇龙河今日限流"));
        register(new Tool("spot.update", "修改景点", "修改景点的门票价格、名称或建议游玩时长（高危，需二次确认）", AgentPermission.ADMIN,
                true, List.of("spotName", "targetPrice"), "把象鼻山门票改成 60 元"));
        register(new Tool("spot.offline", "景点下架", "把景点从线路与小程序下架（软删除，保留数据；高危，需二次确认）", AgentPermission.ADMIN,
                true, List.of("spotName"), "下架景点：七星公园"));
        register(new Tool("notice.delete", "删除公告", "删除一条景区公告（高危，需二次确认）", AgentPermission.ADMIN,
                true, List.of("title"), "删除公告：遇龙河今日限流"));
        register(new Tool("batch.import", "批量导入", "按表格批量导入景点或商品，一次生成多条数据（高危，需二次确认）",
                AgentPermission.ADMIN, true, List.of("rows"), "批量导入景点：七星公园 55；訾洲公园 30"));
        register(new Tool("product.shelf", "商品上下架", "把助农或民宿商品上架 / 下架（高危，需二次确认）", AgentPermission.OPERATOR,
                true, List.of("productName", "action"), "把竹筒饭套餐下架"));
        register(new Tool("product.audit", "商品审核", "审核通过或驳回农户提交的商品，驳回需说明理由（高危，需二次确认）",
                AgentPermission.OPERATOR, true, List.of("productName", "action"), "审核通过商品：荔浦芋头 5 斤装"));
        register(new Tool("sql.select", "数据即席查询", "把自然语言转成只读 SELECT 语句查询平台数据库（只读，四层安全校验）",
                AgentPermission.ADMIN, false, List.of("sql"), "查询本月订单金额最高的前5个商品"));
    }

    private void register(Tool tool) {
        tools.put(tool.code(), tool);
    }

    public Tool find(String code) {
        return code == null ? null : tools.get(code);
    }

    public List<Tool> all() {
        return new ArrayList<>(tools.values());
    }

    /** 当前权限等级可用的工具（用于生成提示词与前端能力清单） */
    public List<Tool> listFor(AgentPermission permission) {
        List<Tool> list = new ArrayList<>();
        for (Tool tool : tools.values()) {
            if (permission.covers(tool.permission())) {
                list.add(tool);
            }
        }
        return list;
    }

    /**
     * 拼成提示词里的「可用能力」段落。
     * 只列出该角色能用的工具，模型因此不会（也无法）越权调用。
     */
    public String capabilityText(AgentPermission permission) {
        StringBuilder sb = new StringBuilder();
        for (Tool tool : listFor(permission)) {
            sb.append("- ").append(tool.code()).append('（').append(tool.name()).append("）：")
                    .append(tool.description());
            if (tool.highRisk()) {
                sb.append("［高危，需用户二次确认］");
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
