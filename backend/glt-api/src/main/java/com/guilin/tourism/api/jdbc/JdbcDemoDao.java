package com.guilin.tourism.api.jdbc;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 原生 JDBC 数据访问层（课程演示专用）。
 *
 * <p>整个类不依赖 MyBatis / JdbcTemplate，只用 JDBC 标准 API：
 * {@link DriverManager} 获取连接、{@link PreparedStatement} 预编译执行、
 * {@link ResultSet} 逐行读取、{@link ResultSetMetaData} 读列结构、
 * {@link DatabaseMetaData} 读数据库能力，以及手写的 commit / rollback 事务。</p>
 *
 * <p>为什么单独保留一份：课程要求掌握 JDBC 的「连接 - 执行 - 遍历 - 关闭 - 事务」五步，
 * 而工程里 MyBatis-Plus 把 SQL 都藏进了 Mapper，教学时看不到底层调用。</p>
 */
@Component
public class JdbcDemoDao {

    /** 只允许查询白名单内的表，防止把用户输入拼进 SQL 造成注入 */
    private static final int MAX_SPOTS = 20;

    private final String driverClassName;
    private final String url;
    private final String username;
    private final String password;

    public JdbcDemoDao(@Value("${spring.datasource.driver-class-name}") String driverClassName,
                       @Value("${spring.datasource.url}") String url,
                       @Value("${spring.datasource.username}") String username,
                       @Value("${spring.datasource.password}") String password) {
        this.driverClassName = driverClassName;
        this.url = url;
        this.username = username;
        this.password = password;
    }

    /** 第 1 步：注册驱动并获取连接。放在 try-with-resources 里，方法结束自动 close。 */
    private Connection openConnection() throws SQLException {
        try {
            Class.forName(driverClassName);
        } catch (ClassNotFoundException e) {
            throw new SQLException("找不到 JDBC 驱动：" + driverClassName, e);
        }
        return DriverManager.getConnection(url, username, password);
    }

    /* ------------------------------------------------------------------ */
    /* 1. 连接信息：DatabaseMetaData 能拿到驱动版本、数据库版本、事务能力      */
    /* ------------------------------------------------------------------ */
    public Map<String, Object> connectionInfo() throws SQLException {
        Map<String, Object> info = new LinkedHashMap<>();
        long start = System.currentTimeMillis();
        try (Connection conn = openConnection()) {
            long cost = System.currentTimeMillis() - start;
            DatabaseMetaData meta = conn.getMetaData();
            info.put("driverClass", driverClassName);
            info.put("driverName", meta.getDriverName());
            info.put("driverVersion", meta.getDriverVersion());
            info.put("productName", meta.getDatabaseProductName());
            info.put("productVersion", meta.getDatabaseProductVersion());
            info.put("url", mask(url));
            info.put("userName", meta.getUserName());
            info.put("catalog", conn.getCatalog());
            info.put("autoCommit", conn.getAutoCommit());
            info.put("transactionIsolation", isolationName(conn.getTransactionIsolation()));
            info.put("supportsTransactions", meta.supportsTransactions());
            info.put("supportsBatchUpdates", meta.supportsBatchUpdates());
            info.put("connectMillis", cost);
            info.put("tableCount", countTables(conn));
            info.put("serverTime", queryServerTime(conn));
        }
        return info;
    }

    private int countTables(Connection conn) throws SQLException {
        int count = 0;
        // getTables(catalog, schemaPattern, tableNamePattern, types)
        // catalog 必须传当前库名，否则 MySQL 会把同实例其它库的表一起算进来
        try (ResultSet rs = conn.getMetaData().getTables(conn.getCatalog(), null, "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String schema = rs.getString("TABLE_SCHEM");
                if (schema != null && isSystemSchema(schema)) {
                    continue;
                }
                count++;
            }
        }
        return count;
    }

    /**
     * H2/PG 会把 INFORMATION_SCHEMA 等系统表算进同一个 catalog，
     * 统计与下拉框只保留业务表。
     */
    private boolean isSystemSchema(String schema) {
        String s = schema.toUpperCase();
        return s.equals("INFORMATION_SCHEMA") || s.equals("SYS") || s.equals("PG_CATALOG");
    }

    private String queryServerTime(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT NOW()")) {
            return rs.next() ? String.valueOf(rs.getTimestamp(1)) : "";
        }
    }

    /* ------------------------------------------------------------------ */
    /* 2. 聚合统计：一条 SQL 多个 CASE WHEN，ResultSet 按列名取值             */
    /* ------------------------------------------------------------------ */
    public Map<String, Object> overview() throws SQLException {
        Map<String, Object> data = new LinkedHashMap<>();
        String sql = "SELECT COUNT(*) AS total_orders,"
                + " COALESCE(SUM(pay_amount), 0) AS total_amount,"
                + " COALESCE(AVG(pay_amount), 0) AS avg_amount,"
                + " SUM(CASE WHEN DATE(created_at) = CURRENT_DATE THEN 1 ELSE 0 END) AS today_orders,"
                + " COALESCE(SUM(CASE WHEN DATE(created_at) = CURRENT_DATE THEN pay_amount ELSE 0 END), 0) AS today_amount,"
                + " SUM(CASE WHEN has_farmer_item = 1 THEN 1 ELSE 0 END) AS farmer_orders,"
                + " SUM(CASE WHEN pay_status = 1 THEN 1 ELSE 0 END) AS paid_orders"
                + " FROM biz_order WHERE is_deleted = 0";
        long start = System.currentTimeMillis();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                data.put("totalOrders", rs.getLong("total_orders"));
                data.put("totalAmount", rs.getBigDecimal("total_amount"));
                data.put("avgAmount", rs.getBigDecimal("avg_amount"));
                data.put("todayOrders", rs.getLong("today_orders"));
                data.put("todayAmount", rs.getBigDecimal("today_amount"));
                data.put("farmerOrders", rs.getLong("farmer_orders"));
                data.put("paidOrders", rs.getLong("paid_orders"));
            }
        }
        data.put("queryMillis", System.currentTimeMillis() - start);
        data.put("sql", sql);
        return data;
    }

    /* ------------------------------------------------------------------ */
    /* 3. 关联 + 分组 + 排序 + 分页（LIMIT ? 用占位符，不拼字符串）           */
    /* ------------------------------------------------------------------ */
    public List<Map<String, Object>> spotRank(int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(limit, MAX_SPOTS));
        String sql = "SELECT s.spot_name AS spot_name, COUNT(o.id) AS order_count,"
                + " COALESCE(SUM(o.pay_amount), 0) AS amount"
                + " FROM biz_order o JOIN scenic_spot s ON s.id = o.spot_id"
                + " WHERE o.is_deleted = 0 AND o.spot_id IS NOT NULL"
                + " GROUP BY s.id, s.spot_name ORDER BY amount DESC LIMIT ?";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, safeLimit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("spotName", rs.getString("spot_name"));
                    row.put("orderCount", rs.getLong("order_count"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    /**
     * 近 N 天订单趋势：同一个 PreparedStatement 复用 N 次（预编译只发生一次），
     * 是 {@link PreparedStatement} 相对 {@link Statement} 的核心优势之一。
     */
    public List<Map<String, Object>> dailyTrend(int days) throws SQLException {
        int safeDays = Math.max(1, Math.min(days, 30));
        String sql = "SELECT COUNT(*) AS order_count, COALESCE(SUM(pay_amount), 0) AS amount"
                + " FROM biz_order WHERE is_deleted = 0 AND DATE(created_at) = ?";
        List<Map<String, Object>> rows = new ArrayList<>();
        long start = System.currentTimeMillis();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            LocalDate today = LocalDate.now();
            for (int i = safeDays - 1; i >= 0; i--) {
                LocalDate day = today.minusDays(i);
                ps.setDate(1, java.sql.Date.valueOf(day));
                try (ResultSet rs = ps.executeQuery()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("date", day.toString());
                    if (rs.next()) {
                        row.put("orderCount", rs.getLong("order_count"));
                        row.put("amount", rs.getBigDecimal("amount"));
                    }
                    rows.add(row);
                }
            }
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("queryMillis", System.currentTimeMillis() - start);
        meta.put("reusedStatement", true);
        rows.add(meta); // 最后一行放查询耗时，前端单独取出
        return rows;
    }

    /* ------------------------------------------------------------------ */
    /* 4. 结果集元数据：不查数据也能知道表有几列、每列什么类型                 */
    /* ------------------------------------------------------------------ */
    public Map<String, Object> tableColumns(String table) throws SQLException {
        try (Connection conn = openConnection()) {
            // 表名不能写成 ? 占位符，必须先校验是否真实存在（等同白名单）
            if (!tableExists(conn.getMetaData(), table)) {
                throw new SQLException("表不存在或被拒绝访问：" + table);
            }
            String sql = "SELECT * FROM " + table + " LIMIT 1";
            Map<String, Object> result = new LinkedHashMap<>();
            List<Map<String, Object>> columns = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(sql)) {
                ResultSetMetaData md = rs.getMetaData();
                for (int i = 1; i <= md.getColumnCount(); i++) {
                    Map<String, Object> col = new LinkedHashMap<>();
                    col.put("index", i);
                    col.put("name", md.getColumnLabel(i));
                    col.put("type", md.getColumnTypeName(i));
                    col.put("javaType", md.getColumnClassName(i));
                    col.put("nullable", md.isNullable(i) == ResultSetMetaData.columnNullable);
                    columns.add(col);
                }
                result.put("rowCount", rs.next() ? 1 : 0);
            }
            result.put("table", table);
            result.put("columnCount", columns.size());
            result.put("columns", columns);
            return result;
        }
    }

    private boolean tableExists(DatabaseMetaData meta, String table) throws SQLException {
        String name = table == null ? "" : table.trim();
        if (!name.matches("[A-Za-z0-9_]{1,64}")) {
            return false;
        }
        try (ResultSet rs = meta.getTables(null, null, name, new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    public List<String> listTables() throws SQLException {
        List<String> names = new ArrayList<>();
        try (Connection conn = openConnection();
             ResultSet rs = conn.getMetaData().getTables(conn.getCatalog(), null, "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String schema = rs.getString("TABLE_SCHEM");
                if (schema != null && isSystemSchema(schema)) {
                    continue;
                }
                names.add(rs.getString("TABLE_NAME"));
            }
        }
        return names;
    }

    /* ------------------------------------------------------------------ */
    /* 5. 事务演示：扣库存 + 建订单 + 写明细，要么全成功要么全回滚             */
    /* ------------------------------------------------------------------ */
    public Map<String, Object> transactionDemo(boolean simulateFailure) throws SQLException {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> steps = new ArrayList<>();
        long start = System.currentTimeMillis();
        Connection conn = openConnection();
        try {
            conn.setAutoCommit(false); // 关闭自动提交，事务从这里开始
            int productId = pickDemoProduct(conn, steps);
            String productName;
            java.math.BigDecimal price;
            int stockBefore;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT product_name, price, stock FROM product WHERE id = ? FOR UPDATE")) {
                ps.setInt(1, productId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("演示商品不存在，请先执行 database/seed.sql");
                    }
                    productName = rs.getString("product_name");
                    price = rs.getBigDecimal("price");
                    stockBefore = rs.getInt("stock");
                }
            }
            steps.add(step("查询库存并加行锁", "SELECT ... FOR UPDATE", 1));

            if (stockBefore < 1) {
                throw new SQLException("库存不足，事务回滚");
            }

            // 扣库存：WHERE stock >= ? 是乐观的二次校验，避免超卖
            int updated;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE product SET stock = stock - ?, sold_count = sold_count + ? WHERE id = ? AND stock >= ?")) {
                ps.setInt(1, 1);
                ps.setInt(2, 1);
                ps.setInt(3, productId);
                ps.setInt(4, 1);
                updated = ps.executeUpdate();
            }
            steps.add(step("扣减商品库存", "UPDATE product SET stock = stock - ? ...", updated));
            if (updated != 1) {
                throw new SQLException("扣减库存失败，事务回滚");
            }

            String orderNo = "JDBC" + System.currentTimeMillis();
            java.math.BigDecimal amount = price;
            long orderId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO biz_order (order_no, user_id, order_type, total_amount, pay_amount,"
                            + " has_farmer_item, pay_status, order_status, channel, contact_name, contact_phone,"
                            + " visitor_count, remark) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, orderNo);
                ps.setLong(2, 1L);
                ps.setInt(3, 5);
                ps.setBigDecimal(4, amount);
                ps.setBigDecimal(5, amount);
                ps.setInt(6, 1);
                ps.setInt(7, 0);
                ps.setInt(8, 0);
                ps.setInt(9, 2);
                ps.setString(10, "JDBC 演示");
                ps.setString(11, "13800000000");
                ps.setInt(12, 1);
                ps.setString(13, "原生 JDBC 事务演示订单");
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    orderId = keys.next() ? keys.getLong(1) : 0L;
                }
            }
            steps.add(step("插入订单主表并取回主键", "INSERT INTO biz_order ... RETURN_GENERATED_KEYS", 1));

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO order_item (order_id, order_no, product_id, shop_id, owner_type, owner_id,"
                            + " owner_name, product_name, unit_price, quantity, amount, commission_rate,"
                            + " commission_amount, owner_amount) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setLong(1, orderId);
                ps.setString(2, orderNo);
                ps.setInt(3, productId);
                ps.setLong(4, 0L);
                ps.setInt(5, 2);
                ps.setLong(6, 0L);
                ps.setString(7, "JDBC 演示农户");
                ps.setString(8, productName);
                ps.setBigDecimal(9, price);
                ps.setInt(10, 1);
                ps.setBigDecimal(11, amount);
                ps.setBigDecimal(12, new java.math.BigDecimal("10.00"));
                ps.setBigDecimal(13, amount.multiply(new java.math.BigDecimal("0.10")));
                ps.setBigDecimal(14, amount.multiply(new java.math.BigDecimal("0.90")));
                ps.executeUpdate();
            }
            steps.add(step("写入订单明细", "INSERT INTO order_item ...", 1));

            if (simulateFailure) {
                throw new SQLException("模拟支付回调超时：第三步之后抛异常，验证原子性");
            }

            conn.commit(); // 三步全部成功才提交
            result.put("committed", true);
            result.put("orderNo", orderNo);
            result.put("productName", productName);
            result.put("stockBefore", stockBefore);
            result.put("stockAfter", stockBefore - 1);
        } catch (SQLException e) {
            conn.rollback(); // 任何一步失败，整体回滚
            result.put("committed", false);
            result.put("rollbackReason", e.getMessage());
        } finally {
            conn.setAutoCommit(true);
            conn.close();
        }
        result.put("steps", steps);
        result.put("totalMillis", System.currentTimeMillis() - start);
        return result;
    }

    private int pickDemoProduct(Connection conn, List<Map<String, Object>> steps) throws SQLException {
        String sql = "SELECT id FROM product WHERE is_farmer_direct = 1 AND status = 1 AND is_deleted = 0"
                + " ORDER BY stock DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        }
        throw new SQLException("没有可用的助农商品，请先执行 database/seed.sql");
    }

    private Map<String, Object> step(String action, String sql, int affected) {
        Map<String, Object> step = new LinkedHashMap<>();
        step.put("action", action);
        step.put("sql", sql);
        step.put("affected", affected);
        return step;
    }

    private String isolationName(int level) {
        return switch (level) {
            case Connection.TRANSACTION_READ_UNCOMMITTED -> "READ UNCOMMITTED";
            case Connection.TRANSACTION_READ_COMMITTED -> "READ COMMITTED";
            case Connection.TRANSACTION_REPEATABLE_READ -> "REPEATABLE READ（MySQL 默认）";
            case Connection.TRANSACTION_SERIALIZABLE -> "SERIALIZABLE";
            default -> "TRANSACTION_NONE";
        };
    }

    /** 隐去 URL 里可能出现的密码参数再返回给前端 */
    private String mask(String raw) {
        return raw.replaceAll("(password=)[^&]*", "$1******");
    }
}
