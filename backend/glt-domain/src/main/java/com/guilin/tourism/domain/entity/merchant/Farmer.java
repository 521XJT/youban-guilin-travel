package com.guilin.tourism.domain.entity.merchant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 入驻农户 / 合作社（数据库域：商户农户与商品域 / farmer）。 */
@Data
@TableName("farmer")
public class Farmer {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String farmerCode;
    private String farmerName;
    private Long userId;
    private Long applyId;
    private String idCardHash;
    private String phone;
    private String county;
    private String town;
    private String village;
    /** 1种植 2养殖 3手作 4合作社 */
    private Integer farmerType;
    private String mainProducts;
    private BigDecimal landArea;
    private Long ruralResourceId;
    private String cooperativeName;
    private BigDecimal commissionRate;
    private Integer verifyStatus;
    private BigDecimal score;
    private Integer orderCount;
    private Integer status;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer isDeleted;
}
