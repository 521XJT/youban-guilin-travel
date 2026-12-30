package com.guilin.tourism.domain.mapper.traffic;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.traffic.Device;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 硬件设备 Mapper（硬件感知与客流域）。
 */
@Mapper
public interface DeviceMapper extends BaseMapper<Device> {

    /**
     * 设备上报后累加本地待补传条数（弱网补传场景）。
     */
    @Select("SELECT cache_pending_count FROM device WHERE id = #{deviceId}")
    Integer selectPendingCount(@Param("deviceId") Long deviceId);
}
