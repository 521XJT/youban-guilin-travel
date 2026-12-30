package com.guilin.tourism.domain.entity.merchant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 店铺（数据库域：商户农户与商品域 / shop）。商户与农户共用一套店铺模型。 */
@Data
@TableName("shop")
public class Shop {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String shopCode;
    private String shopName;
    /** 1商户 2农户 */
    private Integer ownerType;
    private Long merchantId;
    private Long farmerId;
    /** 1农特产品 2民宿 3餐饮 4体验项目 5游玩项目 */
    private Integer shopType;
    private Long spotId;
    private Long ruralResourceId;
    private String intro;
    private String contactPhone;
    /** 1快递发货 2到店自提 3现场服务 */
    private Integer deliverType;
    private BigDecimal commissionRate;
    private BigDecimal score;
    private Integer orderCount;
    /** 0待上架 1营业中 2已下架 */
    private Integer status;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer isDeleted;
}
