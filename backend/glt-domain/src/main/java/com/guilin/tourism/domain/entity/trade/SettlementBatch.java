package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 结算批次（数据库域：交易与结算域 / settlement_batch）。 */
@Data
@TableName("settlement_batch")
public class SettlementBatch {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    /** 1商户 2农户 3平台 */
    private Integer ownerType;
    private Long ownerId;
    private String ownerName;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private Integer orderCount;
    private BigDecimal totalAmount;
    private BigDecimal commissionAmount;
    private BigDecimal settleAmount;
    /** 0待结算 1结算中 2已结算 3已驳回 */
    private Integer settleStatus;
    private LocalDateTime settleTime;
    private Long operatorId;
    private Long chainRecordId;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
