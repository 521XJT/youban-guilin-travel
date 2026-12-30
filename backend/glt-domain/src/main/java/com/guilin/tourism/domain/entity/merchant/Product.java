package com.guilin.tourism.domain.entity.merchant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 商品 / 服务（数据库域：商户农户与商品域 / product）。 */
@Data
@TableName("product")
public class Product {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String productCode;
    private Long shopId;
    private String productName;
    /** 1农特产品 2民宿房型 3餐饮套餐 4乡村体验 5景区门票 6游玩项目 */
    private Integer productType;
    private String categoryCode;
    private Long coverMediaId;
    private String detail;
    private BigDecimal price;
    private BigDecimal marketPrice;
    private String unit;
    private Integer stock;
    private Integer soldCount;
    /** 是否农户直供 */
    private Integer isFarmerDirect;
    private String originPlace;
    private String shelfLife;
    private String deliveryNote;
    /** 0待审核 1已通过 2已驳回 */
    private Integer auditStatus;
    private String auditRemark;
    private Long auditorId;
    /** 0下架 1上架 */
    private Integer status;
    private Integer sortNo;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer isDeleted;
}
