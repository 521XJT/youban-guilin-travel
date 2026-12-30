package com.guilin.tourism.service.traffic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.traffic.Device;
import com.guilin.tourism.domain.mapper.traffic.DeviceMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 硬件设备服务（硬件感知与客流域）。
 */
@Service
public class DeviceService {

    private final DeviceMapper deviceMapper;

    public DeviceService(DeviceMapper deviceMapper) {
        this.deviceMapper = deviceMapper;
    }

    /** 按景区查询设备，默认只返回启用中的设备 */
    public List<Device> listBySpot(Long spotId) {
        return deviceMapper.selectList(Wrappers.<Device>lambdaQuery()
                .eq(spotId != null, Device::getSpotId, spotId)
                .eq(Device::getStatus, 1)
                .orderByAsc(Device::getId));
    }

    /** 弱网缓存场景：待补传记录总数 */
    public int pendingCacheCount(Long spotId) {
        return listBySpot(spotId).stream()
                .mapToInt(d -> d.getCachePendingCount() == null ? 0 : d.getCachePendingCount())
                .sum();
    }
}
