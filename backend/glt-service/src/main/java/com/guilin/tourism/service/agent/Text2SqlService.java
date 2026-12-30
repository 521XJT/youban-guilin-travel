package com.guilin.tourism.service.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text2SQL 服务（平台管理员专用）——把自然语言问题转成<b>只读</b>查询并执行。
 *
 * <p>这是整个智能体里风险最高的一环，因此做了四层防护：</p>
 * <ol>
 *   <li><b>语句类型白名单</b>：只允许 SELECT / WITH 开头，且不含分号（禁止多语句）；</li>
 *   <li><b>关键字黑名单</b>：拒绝 insert / update / delete / drop / truncate / grant 等写操作与注释符、系统库；</li>
 *   <li><b>表名白名单</b>：解析 from / join 后的表名，必须命中业务表白名单；用户、角色、权限、配置表一律拒绝，避免泄露账号信息；</li>
 *   <li><b>强制分页与超时</b>：没有 limit 自动补 limit，并设置查询超时，防止拖垮数据库。</li>
 * </ol>
 *
 * <p>远程大模型可用时，SQL 由大模型生成，但<b>生成结果同样要过这四层</b>；
 * 离线时由内置的模式编译器生成，保证现场演示无网也能跑。</p>
 */
@Service
public class Text2SqlService {

    private static final Logger log = LoggerFactory.getLogger(Text2SqlService.class);

    /** 允许查询的业务表 */
    private static final Set<String> ALLOWED_TABLES = Set.of(
            "scenic_spot", "attraction", "attraction_terrain", "spot_zone",
            "product", "product_sku", "shop", "merchant", "farmer",
            "biz_order", "order_item", "payment_record", "refund_record",
            "settlement_batch", "settlement_detail", "rural_resource", "visitor_feedback",
            "traffic_flow_stat", "traffic_heat_stat", "traffic_raw_record",
            "visitor_portrait", "visitor_tag", "content_article", "user_route", "route_item");

    /** 危险关键字（命中即拒绝） */
    private static final Pattern FORBIDDEN = Pattern.compile(
            "\\b(insert|update|delete|drop|alter|truncate|create|replace|grant|revoke|merge|call|exec|execute"
                    + "|outfile|dumpfile|load_file|shutdown|sleep|benchmark|handler|lock|unlock|rename|set)\\b"
                    + "|--|/\\*|\\*/|#|information_schema|performance_schema|mysql\\.|pg_catalog"
                    + "|sys_user|sys_role|sys_permission|sys_config|agent_",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern TABLE_REF = Pattern.compile(
            "\\b(?:from|join)\\s+`?([a-z_][a-z0-9_]*)`?", Pattern.CASE_INSENSITIVE);

    private static final int MAX_ROWS = 200;

    private final JdbcTemplate jdbcTemplate;

    public Text2SqlService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record GuardResult(boolean allowed, String reason, String sql) {
    }

    public record QueryResult(String sql, List<String> columns, List<List<String>> rows,
                              int rowCount, long costMs, boolean truncated) {
    }

    /**
     * 校验 SQL 是否可执行。任何一条不通过都返回 allowed=false 并给出中文原因，
     * 该原因会写进审计日志、也会直接告诉管理员为什么被拦。
     */
    public GuardResult guard(String rawSql) {
        if (rawSql == null || rawSql.isBlank()) {
            return new GuardResult(false, "未生成有效 SQL", null);
        }
        String sql = rawSql.trim();
        while (sql.endsWith(";")) {
            sql = sql.substring(0, sql.length() - 1).trim();
        }
        String lower = sql.toLowerCase(Locale.ROOT);

        if (!(lower.startsWith("select") || lower.startsWith("with"))) {
            return new GuardResult(false, "只允许执行 SELECT 只读查询", sql);
        }
        if (sql.contains(";")) {
            return new GuardResult(false, "禁止一次提交多条语句", sql);
        }
        Matcher bad = FORBIDDEN.matcher(sql);
        if (bad.find()) {
            return new GuardResult(false, "语句包含被禁止的关键字：" + bad.group(), sql);
        }

        Set<String> tables = new LinkedHashSet<>();
        Matcher ref = TABLE_REF.matcher(sql);
        while (ref.find()) {
            tables.add(ref.group(1).toLowerCase(Locale.ROOT));
        }
        if (tables.isEmpty()) {
            return new GuardResult(false, "未能解析出查询的数据表", sql);
        }
        for (String t : tables) {
            if (!ALLOWED_TABLES.contains(t)) {
                return new GuardResult(false, "数据表 " + t + " 不在允许查询的白名单内", sql);
            }
        }
        if (!lower.contains("limit")) {
            sql = sql + " LIMIT " + MAX_ROWS;
        }
        return new GuardResult(true, "通过只读白名单校验", sql);
    }

    /** 执行已通过校验的只读查询 */
    public QueryResult execute(String guardedSql) {
        long start = System.currentTimeMillis();
        List<String> columns = new ArrayList<>();
        List<List<String>> rows = new ArrayList<>();
        boolean[] truncated = {false};

        jdbcTemplate.setQueryTimeout(8);
        jdbcTemplate.query(guardedSql, rs -> {
            int count = rs.getMetaData().getColumnCount();
            if (columns.isEmpty()) {
                for (int i = 1; i <= count; i++) {
                    columns.add(rs.getMetaData().getColumnLabel(i));
                }
            }
            int rowIndex = 0;
            while (rs.next()) {
                if (rowIndex >= MAX_ROWS) {
                    truncated[0] = true;
                    break;
                }
                List<String> row = new ArrayList<>();
                for (int i = 1; i <= count; i++) {
                    Object value = rs.getObject(i);
                    String text = value == null ? "" : String.valueOf(value);
                    row.add(text.length() > 60 ? text.substring(0, 60) + "…" : text);
                }
                rows.add(row);
                rowIndex++;
            }
        });
        log.info("[agent] Text2SQL 执行完成：{} 行，耗时 {}ms", rows.size(), System.currentTimeMillis() - start);
        return new QueryResult(guardedSql, columns, rows, rows.size(),
                System.currentTimeMillis() - start, truncated[0]);
    }

    /**
     * 离线 NL2SQL：把常见的管理类提问编译成安全的只读 SQL。
     *
     * <p>配置了远程大模型时，SQL 优先由大模型生成；本方法作为无网/超时时的兜底，
     * 保证「Text2SQL」这条演示链路在实验室断网环境下依然可跑。</p>
     */
    public String compileFromQuestion(String question) {
        String q = question == null ? "" : question;
        if (q.contains("商品") && (q.contains("销售额") || q.contains("销量") || q.contains("排行"))) {
            return "SELECT p.product_name AS product_name, SUM(oi.amount) AS sales_amount, "
                    + "SUM(oi.quantity) AS sales_qty FROM order_item oi "
                    + "JOIN product p ON p.id = oi.product_id "
                    + "GROUP BY p.product_name ORDER BY sales_amount DESC LIMIT 5";
        }
        // 趋势类问题：按日期分组，才能画出折线图
        if ((q.contains("趋势") || q.contains("走势") || q.contains("按天") || q.contains("每天"))
                && q.contains("订单")) {
            return "SELECT CAST(created_at AS DATE) AS stat_date, COUNT(*) AS order_count, "
                    + "SUM(pay_amount) AS pay_amount FROM biz_order WHERE is_deleted = 0 "
                    + "GROUP BY CAST(created_at AS DATE) ORDER BY stat_date DESC LIMIT 14";
        }
        if ((q.contains("趋势") || q.contains("走势") || q.contains("按天") || q.contains("每天"))
                && (q.contains("客流") || q.contains("人流") || q.contains("入园"))) {
            return "SELECT stat_date, SUM(in_count) AS in_count, MAX(peak_count) AS peak_count "
                    + "FROM traffic_flow_stat GROUP BY stat_date ORDER BY stat_date DESC LIMIT 14";
        }
        if (q.contains("景区") && (q.contains("订单") || q.contains("销售"))) {
            return "SELECT s.spot_name AS spot_name, COUNT(*) AS order_count, "
                    + "SUM(o.pay_amount) AS pay_amount FROM biz_order o "
                    + "JOIN scenic_spot s ON s.id = o.spot_id "
                    + "GROUP BY s.spot_name ORDER BY pay_amount DESC LIMIT 10";
        }
        if (q.contains("门票") || q.contains("票价")) {
            return "SELECT a.attr_name AS attraction, s.spot_name AS spot_name, "
                    + "a.ticket_price AS ticket_price FROM attraction a "
                    + "LEFT JOIN scenic_spot s ON s.id = a.spot_id "
                    + "WHERE a.status = 1 ORDER BY a.ticket_price DESC LIMIT 20";
        }
        if (q.contains("助农") || q.contains("农产品") || q.contains("土特产")) {
            return "SELECT product_name, price, sold_count, stock FROM product "
                    + "WHERE is_farmer_direct = 1 AND audit_status = 1 "
                    + "ORDER BY sold_count DESC LIMIT 20";
        }
        if (q.contains("客流") || q.contains("承载")) {
            return "SELECT s.spot_name AS spot_name, MAX(f.peak_count) AS peak_count, "
                    + "MAX(f.capacity_rate) AS capacity_rate FROM traffic_flow_stat f "
                    + "JOIN scenic_spot s ON s.id = f.spot_id "
                    + "GROUP BY s.spot_name ORDER BY peak_count DESC LIMIT 10";
        }
        if (q.contains("订单")) {
            return "SELECT COUNT(*) AS order_count, SUM(pay_amount) AS pay_amount, "
                    + "SUM(commission_amount) AS commission_amount, SUM(owner_amount) AS owner_amount "
                    + "FROM biz_order WHERE is_deleted = 0";
        }
        return "SELECT order_no, order_status, pay_amount, created_at FROM biz_order "
                + "ORDER BY id DESC LIMIT 20";
    }

    /** 判断管理员输入里是否直接写了 SQL（用于演示 Text2SQL 通道） */
    public boolean looksLikeSql(String question) {
        return question != null && Pattern.compile("\\bselect\\b[\\s\\S]{1,300}?\\bfrom\\b",
                Pattern.CASE_INSENSITIVE).matcher(question).find();
    }

    /** 从问题中截取用户直接给出的 SQL 片段 */
    public String extractSql(String question) {
        if (question == null) {
            return null;
        }
        int idx = question.toLowerCase(Locale.ROOT).indexOf("select");
        return idx < 0 ? null : question.substring(idx).trim();
    }
}