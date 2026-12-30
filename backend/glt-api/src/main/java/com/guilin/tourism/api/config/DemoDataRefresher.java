package com.guilin.tourism.api.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示数据日期刷新（h2 与 dev/MySQL 两个 profile 都生效）。
 *
 * <p>种子数据里的时间写死在 9 月，跑几天之后「今日客流」「今日订单」就查不到数据，
 * 答辩现场一进仪表盘全是 0。启动时把<b>写死日期的列</b>整体平移到当前日期，
 * 保持相对天数关系（这样 7 天趋势曲线还能用）。</p>
 *
 * <p>方言差异：H2 用 {@code DATEADD('DAY', n, col)}，MySQL 用
 * {@code DATE_ADD(col, INTERVAL n DAY)}；这里通过 {@link DatabaseMetaData#getDatabaseProductName()}
 * 判断，而不是再加一个 @Profile，避免两套代码各改一半。</p>
 *
 * <p>注意：biz_order / order_item / blockchain_record 等表的 created_at 用的是
 * DEFAULT CURRENT_TIMESTAMP，插入时就已经是当天，不能再平移，否则会跑到未来。</p>
 */
@Component
@Profile({"h2", "dev"})
public class DemoDataRefresher implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataRefresher.class);

    /** 表 -> 需要平移的时间列（顺序无关，逐条执行） */
    private static final Map<String, String[]> DATE_COLUMNS = new LinkedHashMap<>();

    static {
        DATE_COLUMNS.put("traffic_flow_stat", new String[]{"stat_date"});
        DATE_COLUMNS.put("traffic_heat_stat", new String[]{"stat_date"});
        DATE_COLUMNS.put("traffic_raw_record", new String[]{"collect_time", "upload_time"});
        DATE_COLUMNS.put("device", new String[]{"last_heartbeat_at"});
        DATE_COLUMNS.put("device_status_log", new String[]{"report_at"});
        DATE_COLUMNS.put("visitor_portrait", new String[]{"last_active_at"});
        DATE_COLUMNS.put("content_article", new String[]{"published_at"});
        DATE_COLUMNS.put("biz_order", new String[]{"created_at", "paid_at", "finished_at"});
        DATE_COLUMNS.put("payment_record", new String[]{"pay_time", "notify_time"});
        DATE_COLUMNS.put("refund_record", new String[]{"refund_time"});
        DATE_COLUMNS.put("blockchain_record", new String[]{"confirm_time"});
        DATE_COLUMNS.put("visitor_feedback", new String[]{"created_at"});
    }

    private final JdbcTemplate jdbcTemplate;

    public DemoDataRefresher(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        // 用 Java 计算天数差，避开 H2 与 MySQL 的 DATEDIFF 参数差异
        Date maxDate = jdbcTemplate.query(
                "SELECT MAX(stat_date) FROM traffic_flow_stat",
                rs -> rs.next() ? rs.getDate(1) : null);
        if (maxDate == null) {
            log.info("演示数据缺少客流统计，跳过日期平移");
            return;
        }
        int offset = (int) java.time.temporal.ChronoUnit.DAYS.between(
                maxDate.toLocalDate(), java.time.LocalDate.now());
        if (offset == 0) {
            log.info("演示数据日期已是当天，无需平移");
            return;
        }
        boolean mysql = isMysql();
        int changed = 0;
        for (Map.Entry<String, String[]> entry : DATE_COLUMNS.entrySet()) {
            for (String column : entry.getValue()) {
                changed += shift(mysql, entry.getKey(), column, offset);
            }
        }
        log.info("演示数据日期已平移 {} 天（共 {} 行，方言 {}），7 天客流趋势保持完整",
                offset, changed, mysql ? "MySQL" : "H2");
    }

    private boolean isMysql() {
        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            return meta.getDatabaseProductName().toLowerCase().contains("mysql");
        } catch (Exception e) {
            log.warn("读取数据库方言失败，按 H2 处理：{}", e.getMessage());
            return false;
        }
    }

    /** 把某列的时间整体平移 offset 天（正数向后、负数向前） */
    private int shift(boolean mysql, String table, String column, int offset) {
        String sql = mysql
                ? "UPDATE " + table + " SET " + column + " = DATE_ADD(" + column + ", INTERVAL " + offset + " DAY)"
                  + " WHERE " + column + " IS NOT NULL"
                : "UPDATE " + table + " SET " + column + " = DATEADD('DAY', " + offset + ", " + column + ")"
                  + " WHERE " + column + " IS NOT NULL";
        try {
            return jdbcTemplate.update(sql);
        } catch (Exception e) {
            // 某张表不存在（裁剪过的库）不应阻塞启动
            log.debug("平移 {}.{} 失败：{}", table, column, e.getMessage());
            return 0;
        }
    }
}
