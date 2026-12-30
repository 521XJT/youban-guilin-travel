package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 订单主表（数据库域：交易与结算域 / biz_order）。 */
@Data
@TableName("biz_order")
public class BizOrder {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    /** 1景区门票 2民宿住宿 3餐饮 4乡村体验 5农特产品 6游玩项目 */
    private Integer orderType;
    private Long spotId;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private BigDecimal commissionAmount;
    private BigDecimal ownerAmount;
    /** 是否含助农商品 */
    private Integer hasFarmerItem;
    /** 0待支付 1已支付 2已退款 3部分退款 */
    private Integer payStatus;
    /** 0待付款 1待接单 2待出行 3服务中 4已完成 5已取消 6已退款 */
    private Integer orderStatus;
    /** 0无退款 1退款中 2已退款 3已驳回 */
    private Integer refundStatus;
    private Integer channel;
    private String contactName;
    private String contactPhone;
    private LocalDate travelDate;
    private Integer visitorCount;
    private String remark;
    private String cancelReason;
    private Long chainRecordId;
    private LocalDateTime paidAt;
    private LocalDateTime finishedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer isDeleted;
}
