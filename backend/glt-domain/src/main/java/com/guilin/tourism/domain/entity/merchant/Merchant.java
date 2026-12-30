package com.guilin.tourism.domain.entity.merchant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 入驻商户（数据库域：商户农户与商品域 / merchant）。 */
@Data
@TableName("merchant")
public class Merchant {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String merchantCode;
    private String merchantName;
    /** 1民宿 2餐饮 3景区运营方 4其他 */
    private Integer merchantType;
    private Long userId;
    private Long applyId;
    private String contactName;
    private String contactPhone;
    private Long spotId;
    private String address;
    private String licenseNo;
    private BigDecimal commissionRate;
    private BigDecimal score;
    private Integer orderCount;
    private Integer status;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer isDeleted;
}
