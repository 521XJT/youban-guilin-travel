package com.guilin.tourism.domain.entity.traffic;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 客流预警与调度指令（数据库域：硬件感知与客流域 / traffic_alert）。
 */
@Data
@TableName("traffic_alert")
public class TrafficAlert {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spotId;
    private Long zoneId;
    /** 1承载率预警 2设备离线 3人流拥堵 4预计峰值 */
    private Integer alertType;
    /** 1蓝色 2黄色 3橙色 4红色 */
    private Integer alertLevel;
    private String alertTitle;
    private String alertContent;
    private BigDecimal thresholdValue;
    private BigDecimal actualValue;
    private String suggestAction;
    /** 0待处理 1处理中 2已处理 3已忽略 */
    private Integer handleStatus;
    private Long handlerId;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;
}
