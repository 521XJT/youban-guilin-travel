package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 退款记录（数据库域：交易与结算域 / refund_record）。 */
@Data
@TableName("refund_record")
public class RefundRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String refundNo;
    private Long orderId;
    private Long paymentId;
    private BigDecimal refundAmount;
    /** 1全额 2部分 */
    private Integer refundType;
    private String refundReason;
    private Long applyUserId;
    private Integer auditStatus;
    /** 0待处理 1处理中 2已退款 3已驳回 */
    private Integer refundStatus;
    private String thirdRefundNo;
    private LocalDateTime refundTime;
    private LocalDateTime createdAt;
}
