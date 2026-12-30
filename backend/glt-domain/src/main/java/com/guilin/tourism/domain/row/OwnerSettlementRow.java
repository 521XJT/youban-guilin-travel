package com.guilin.tourism.domain.row;

import lombok.Data;

import java.math.BigDecimal;

/** 结算聚合行：按经营主体汇总已支付订单明细。 */
@Data
public class OwnerSettlementRow {

    private Integer ownerType;
    private Long ownerId;
    private String ownerName;
    private Integer orderCount;
    private BigDecimal totalAmount;
    private BigDecimal commissionAmount;
    private BigDecimal settleAmount;
}
