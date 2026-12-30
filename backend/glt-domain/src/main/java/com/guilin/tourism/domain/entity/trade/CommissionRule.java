package com.guilin.tourism.domain.entity.trade;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 分成规则（数据库域：交易与结算域 / commission_rule）。 */
@Data
@TableName("commission_rule")
public class CommissionRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String ruleCode;
    private String ruleName;
    /** 1民宿餐饮 2农产品 3门票 4乡村体验 5游玩项目 */
    private Integer bizType;
    /** 1商户 2农户 */
    private Integer ownerType;
    private BigDecimal commissionRate;
    /** 1T+1 2T+7 3月结 */
    private Integer settlePeriod;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;
    private Integer status;
    private String remark;
}
