package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 订单明细（数据库域：交易与结算域 / order_item）。
 * 按履约方拆分，商户与农户的分成结算都以明细为最小单位。
 */
@Data
@TableName("order_item")
public class OrderItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private String orderNo;
    private Long productId;
    private Long skuId;
    private Long shopId;
    /** 1商户 2农户 */
    private Integer ownerType;
    private Long ownerId;
    private String ownerName;
    private String productName;
    private String specName;
    private BigDecimal unitPrice;
    private Integer quantity;
    private BigDecimal amount;
    private BigDecimal commissionRate;
    private BigDecimal commissionAmount;
    private BigDecimal ownerAmount;
    private LocalDate useDate;
    private Integer useStatus;
    private LocalDateTime createdAt;
}
