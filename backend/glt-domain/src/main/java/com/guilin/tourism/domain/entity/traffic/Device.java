package com.guilin.tourism.domain.entity.traffic;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 硬件感知设备（数据库域：硬件感知与客流域 / device）。
 */
@Data
@TableName("device")
public class Device {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String deviceCode;
    private String deviceName;
    /** 1客流摄像头 2定位基站 3边缘缓存节点 */
    private Integer deviceType;
    private Long spotId;
    private Long zoneId;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String ipAddress;
    private String firmwareVersion;
    /** 覆盖半径（米） */
    private Integer coverRadius;
    /** 定位精度（米） */
    private BigDecimal accuracy;
    /** 0离线 1在线 2弱网缓存 */
    private Integer onlineStatus;
    private LocalDateTime lastHeartbeatAt;
    /** 本地待补传记录数 */
    private Integer cachePendingCount;
    private Integer status;
    @TableLogic
    private Integer isDeleted;
}
