package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 支付记录（数据库域：交易与结算域 / payment_record）。 */
@Data
@TableName("payment_record")
public class PaymentRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String payNo;
    private Long orderId;
    private String orderNo;
    private Long userId;
    /** 1微信支付 2余额 3线下收款 */
    private Integer payChannel;
    private String transactionId;
    private BigDecimal amount;
    /** 0待支付 1成功 2失败 3已退款 */
    private Integer payStatus;
    private LocalDateTime payTime;
    private LocalDateTime notifyTime;
    private LocalDateTime createdAt;
}
