package com.guilin.tourism.domain.mapper.trade;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 订单 Mapper（交易与结算域）。 */
@Mapper
public interface BizOrderMapper extends BaseMapper<BizOrder> {

    /** 指定时间范围内的订单数 */
    @Select("SELECT COUNT(*) FROM biz_order WHERE is_deleted = 0 AND created_at >= #{from} AND created_at < #{to}")
    Long countOrders(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 指定时间范围内已支付订单的交易额 */
    @Select("SELECT COALESCE(SUM(pay_amount), 0) FROM biz_order "
            + "WHERE is_deleted = 0 AND pay_status = 1 AND created_at >= #{from} AND created_at < #{to}")
    BigDecimal sumPaidAmount(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 指定时间范围内平台佣金合计 */
    @Select("SELECT COALESCE(SUM(commission_amount), 0) FROM biz_order "
            + "WHERE is_deleted = 0 AND pay_status = 1 AND created_at >= #{from} AND created_at < #{to}")
    BigDecimal sumCommission(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 指定时间范围内助农订单数 */
    @Select("SELECT COUNT(*) FROM biz_order "
            + "WHERE is_deleted = 0 AND has_farmer_item = 1 AND created_at >= #{from} AND created_at < #{to}")
    Long countFarmerOrders(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 已支付订单总额（管理端订单统计） */
    @Select("SELECT COALESCE(SUM(pay_amount), 0) FROM biz_order WHERE is_deleted = 0 AND pay_status = 1")
    BigDecimal sumPaidTotal();

    /** 已支付订单的平台佣金合计 */
    @Select("SELECT COALESCE(SUM(commission_amount), 0) FROM biz_order WHERE is_deleted = 0 AND pay_status = 1")
    BigDecimal sumCommissionTotal();

    /** 助农订单中农户实收合计 */
    @Select("SELECT COALESCE(SUM(owner_amount), 0) FROM biz_order "
            + "WHERE is_deleted = 0 AND pay_status = 1 AND has_farmer_item = 1")
    BigDecimal sumFarmerAmount();

    /** 商品销售额排行（按订单明细聚合） */
    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT oi.product_name AS label, CAST(SUM(oi.amount) AS DECIMAL(12,2)) AS cnt FROM order_item oi "
            + "JOIN biz_order o ON o.id = oi.order_id AND o.is_deleted = 0 AND o.pay_status = 1 "
            + "GROUP BY oi.product_name ORDER BY cnt DESC LIMIT 10")
    java.util.List<com.guilin.tourism.domain.row.DistributionRow> topProducts();

    /** 热门景区排行（按订单数） */
    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT s.spot_name AS label, COUNT(*) AS cnt FROM biz_order o "
            + "JOIN scenic_spot s ON s.id = o.spot_id "
            + "WHERE o.is_deleted = 0 AND o.spot_id IS NOT NULL "
            + "GROUP BY s.spot_name ORDER BY cnt DESC LIMIT 8")
    java.util.List<com.guilin.tourism.domain.row.DistributionRow> topSpots();
}