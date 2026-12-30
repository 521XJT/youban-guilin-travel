package com.guilin.tourism.domain.entity.merchant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 商户 / 农户入驻申请（数据库域：商户农户与商品域 / merchant_apply）。 */
@Data
@TableName("merchant_apply")
public class MerchantApply {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String applyNo;
    /** 1商户 2农户 */
    private Integer applyType;
    private String subjectName;
    private String contactName;
    private String contactPhone;
    private String idCardHash;
    private String businessLicenseNo;
    private String licenseFileIds;
    private Long spotId;
    private String county;
    private String town;
    private String village;
    private String mainCategory;
    private String applyDesc;
    /** 0待审核 1已通过 2已驳回 3材料补充中 */
    private Integer status;
    private String rejectReason;
    private Long auditorId;
    private LocalDateTime auditTime;
    private Long chainRecordId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
