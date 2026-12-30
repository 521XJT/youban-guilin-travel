package com.guilin.tourism.domain.entity.content;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 景区基础信息（数据库域：景区与内容域 / scenic_spot）。
 */
@Data
@TableName("scenic_spot")
public class ScenicSpot {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String spotCode;
    private String spotName;
    private String regionCode;
    private String regionName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String spotLevel;
    /** 最大承载量（人） */
    private Integer maxCapacity;
    /** 客流预警阈值（人） */
    private Integer warnCapacity;
    private LocalTime openTime;
    private LocalTime closeTime;
    private String terrainDesc;
    private Integer isPilot;
    private Integer status;
    @TableLogic
    private Integer isDeleted;
}
