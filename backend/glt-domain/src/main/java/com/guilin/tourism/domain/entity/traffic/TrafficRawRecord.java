package com.guilin.tourism.domain.entity.traffic;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客流原始采集记录（数据库域：硬件感知与客流域 / traffic_raw_record）。
 * 弱网时设备先本地缓存，网络恢复后补传，靠 (device_id, device_record_id) 唯一键保证幂等。
 */
@Data
@TableName("traffic_raw_record")
public class TrafficRawRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    private Long spotId;
    private Long zoneId;
    /** 1入园客流计数 2定位轨迹点 3出园客流计数 */
    private Integer recordType;
    /** 设备本地记录 ID，用于幂等去重 */
    private String deviceRecordId;
    private Integer visitorCount;
    private LocalDateTime collectTime;
    private LocalDateTime uploadTime;
    /** 是否弱网本地缓存后补传 */
    private Integer isCached;
    /** 0待同步 1已同步 2同步失败 */
    private Integer syncStatus;
}
