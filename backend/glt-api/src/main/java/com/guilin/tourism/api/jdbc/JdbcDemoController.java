package com.guilin.tourism.api.jdbc;

import com.guilin.tourism.common.api.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 原生 JDBC 演示接口（课程结课报告第 7 章）。
 *
 * <pre>
 * GET  /api/v1/jdbc/info            连接信息：驱动、数据库版本、隔离级别、建连耗时
 * GET  /api/v1/jdbc/overview        聚合统计：订单量 / 金额 / 今日 / 助农占比
 * GET  /api/v1/jdbc/spot-rank       景区成交 TOP N（关联 + 分组 + 排序 + 分页）
 * GET  /api/v1/jdbc/trend           近 N 天订单趋势（PreparedStatement 复用）
 * GET  /api/v1/jdbc/table-columns   结果集元数据：表的列名与类型
 * GET  /api/v1/jdbc/tables          数据库表清单（DatabaseMetaData）
 * POST /api/v1/jdbc/tx-demo         事务演示：扣库存 + 建订单 + 写明细，可模拟失败回滚
 * </pre>
 *
 * <p>这些接口和 MyBatis-Plus 的业务接口并存，共用同一个数据源，
 * 用来对比「框架封装」与「原生 JDBC」两种写法的差别。</p>
 */
@RestController
@RequestMapping("/api/v1/jdbc")
public class JdbcDemoController {

    private final JdbcDemoDao jdbcDemoDao;

    public JdbcDemoController(JdbcDemoDao jdbcDemoDao) {
        this.jdbcDemoDao = jdbcDemoDao;
    }

    @GetMapping("/info")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<Map<String, Object>> info() throws SQLException {
        return Result.ok(jdbcDemoDao.connectionInfo());
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<Map<String, Object>> overview() throws SQLException {
        return Result.ok(jdbcDemoDao.overview());
    }

    @GetMapping("/spot-rank")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<List<Map<String, Object>>> spotRank(@RequestParam(defaultValue = "5") int limit)
            throws SQLException {
        return Result.ok(jdbcDemoDao.spotRank(limit));
    }

    @GetMapping("/trend")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<Map<String, Object>> trend(@RequestParam(defaultValue = "7") int days)
            throws SQLException {
        List<Map<String, Object>> rows = jdbcDemoDao.dailyTrend(days);
        // 最后一行是查询耗时元信息，单独拆出来，其余是真正的数据行
        Map<String, Object> meta = rows.remove(rows.size() - 1);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("rows", rows);
        body.putAll(meta);
        return Result.ok(body);
    }

    @GetMapping("/table-columns")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<Map<String, Object>> tableColumns(@RequestParam(defaultValue = "biz_order") String table)
            throws SQLException {
        return Result.ok(jdbcDemoDao.tableColumns(table));
    }

    @GetMapping("/tables")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<List<String>> tables() throws SQLException {
        return Result.ok(jdbcDemoDao.listTables());
    }

    @PostMapping("/tx-demo")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<Map<String, Object>> txDemo(@RequestParam(defaultValue = "false") boolean simulateFailure)
            throws SQLException {
        Map<String, Object> body = jdbcDemoDao.transactionDemo(simulateFailure);
        boolean committed = Boolean.TRUE.equals(body.get("committed"));
        return Result.ok(committed ? "事务已提交" : "事务已回滚", body);
    }
}
