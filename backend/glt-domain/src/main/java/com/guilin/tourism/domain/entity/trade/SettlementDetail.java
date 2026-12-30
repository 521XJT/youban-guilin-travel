package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 结算批次明细（数据库域：交易与结算域 / settlement_detail）。 */
@Data
@TableName("settlement_detail")
public class SettlementDetail {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long orderId;
    private String orderNo;
    private Long orderItemId;
    private Integer bizType;
    private BigDecimal orderAmount;
    private BigDecimal commissionRate;
    private BigDecimal commissionAmount;
    private BigDecimal settleAmount;
    private LocalDateTime createdAt;
}
