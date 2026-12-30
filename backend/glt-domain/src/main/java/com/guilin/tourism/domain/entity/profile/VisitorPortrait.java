package com.guilin.tourism.domain.entity.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 游客画像聚合（数据库域：游客与画像域 / visitor_portrait）。 */
@Data
@TableName("visitor_portrait")
public class VisitorPortrait {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String statPeriod;
    private Integer gender;
    private String ageRange;
    private Integer ageValue;
    private String sourceProvince;
    private String sourceCity;
    /** 1独自 2亲子 3情侣 4朋友结伴 5团队 */
    private Integer travelType;
    /** 1普通游客 2摄影爱好者 3亲子家庭 4老年游客 5徒步爱好者 */
    private Integer personaType;
    private Integer powerLevel;
    private BigDecimal crowdSensitive;
    private String tagCodes;
    private Integer visitCount;
    private BigDecimal avgStayDays;
    private Integer orderCount;
    private BigDecimal totalAmount;
    private BigDecimal avgAmount;
    private BigDecimal ruralAmount;
    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;
}
