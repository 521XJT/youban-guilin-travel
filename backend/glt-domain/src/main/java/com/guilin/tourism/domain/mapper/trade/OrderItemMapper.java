package com.guilin.tourism.domain.mapper.trade;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.trade.OrderItem;
import com.guilin.tourism.domain.row.OwnerSettlementRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/** 订单明细 Mapper（交易与结算域）。 */
@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItem> {

    /**
     * 按经营主体聚合已支付订单明细，作为生成结算批次的依据。
     * 只统计已支付订单，未支付与已退款订单不参与分成。
     */
    @Select("SELECT oi.owner_type, oi.owner_id, MAX(oi.owner_name) AS owner_name, "
            + "COUNT(*) AS order_count, SUM(oi.amount) AS total_amount, "
            + "SUM(oi.commission_amount) AS commission_amount, SUM(oi.owner_amount) AS settle_amount "
            + "FROM order_item oi JOIN biz_order o ON o.id = oi.order_id "
            + "WHERE o.is_deleted = 0 AND o.pay_status = 1 "
            + "AND oi.created_at >= #{from} AND oi.created_at < #{to} "
            + "GROUP BY oi.owner_type, oi.owner_id ORDER BY settle_amount DESC")
    List<OwnerSettlementRow> selectOwnerSettlement(@Param("from") LocalDateTime from,
                                                   @Param("to") LocalDateTime to);

    /** 某经营主体在结算周期内已支付的订单明细，用于生成结算批次明细 */
    @Select("SELECT oi.* FROM order_item oi JOIN biz_order o ON o.id = oi.order_id "
            + "WHERE o.is_deleted = 0 AND o.pay_status = 1 "
            + "AND oi.owner_type = #{ownerType} AND oi.owner_id = #{ownerId} "
            + "AND oi.created_at >= #{from} AND oi.created_at < #{to} ORDER BY oi.id")
    List<OrderItem> selectPaidItemsByOwner(@Param("ownerType") Integer ownerType,
                                           @Param("ownerId") Long ownerId,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to);
}
