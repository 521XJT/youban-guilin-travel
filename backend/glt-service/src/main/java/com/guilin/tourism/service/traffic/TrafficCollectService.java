package com.guilin.tourism.service.traffic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.traffic.Device;
import com.guilin.tourism.domain.entity.traffic.TrafficRawRecord;
import com.guilin.tourism.domain.mapper.traffic.DeviceMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficRawRecordMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 客流数据采集服务（硬件感知与客流域）。
 *
 * <p>处理硬件设备上报的原始客流数据，覆盖三个真实场景：</p>
 * <ul>
 *   <li><b>幂等去重</b>：设备断网重连后可能重复上报同一条记录，
 *       依靠 (device_id, device_record_id) 唯一键 + 存在性校验保证不产生脏数据；</li>
 *   <li><b>弱网补传</b>：标记为 cached 的记录表示设备本地缓存后补传，
 *       入库后同步扣减设备待补传条数，并把设备状态恢复为在线；</li>
 *   <li><b>设备心跳</b>：每次上报顺带刷新 last_heartbeat_at，管理端据此判断设备在线状态。</li>
 * </ul>
 */
@Service
public class TrafficCollectService {

    private final DeviceMapper deviceMapper;
    private final TrafficRawRecordMapper rawRecordMapper;

    public TrafficCollectService(DeviceMapper deviceMapper, TrafficRawRecordMapper rawRecordMapper) {
        this.deviceMapper = deviceMapper;
        this.rawRecordMapper = rawRecordMapper;
    }

    /** 单条上报数据 */
    public record CollectItem(String deviceCode,
                              Integer recordType,
                              String deviceRecordId,
                              Integer visitorCount,
                              LocalDateTime collectTime,
                              Boolean cached) {
    }

    /** 采集结果统计 */
    public record CollectResult(int accepted,
                                int duplicated,
                                int rejected,
                                int pendingSync,
                                List<String> messages) {
    }

    @Transactional(rollbackFor = Exception.class)
    public CollectResult collect(List<CollectItem> items) {
        List<String> messages = new ArrayList<>();
        if (items == null || items.isEmpty()) {
            return new CollectResult(0, 0, 0, rawRecordMapper.countPendingSync(), List.of("上报数据为空"));
        }

        LocalDateTime now = LocalDateTime.now();
        Map<String, Device> deviceCache = new HashMap<>();
        Map<Long, Integer> uploadedByDevice = new HashMap<>();
        Map<Long, Integer> cachedByDevice = new HashMap<>();
        int accepted = 0;
        int duplicated = 0;
        int rejected = 0;

        for (CollectItem item : items) {
            if (item.deviceCode() == null || item.deviceRecordId() == null) {
                rejected++;
                messages.add("缺少 deviceCode 或 deviceRecordId，已忽略");
                continue;
            }
            Device device = deviceCache.get(item.deviceCode());
            if (device == null) {
                device = deviceMapper.selectOne(Wrappers.<Device>lambdaQuery()
                        .eq(Device::getDeviceCode, item.deviceCode()));
                deviceCache.put(item.deviceCode(), device);
            }
            if (device == null || (device.getStatus() != null && device.getStatus() == 0)) {
                rejected++;
                messages.add("设备未注册或已停用：" + item.deviceCode());
                continue;
            }

            Long exists = rawRecordMapper.selectCount(Wrappers.<TrafficRawRecord>lambdaQuery()
                    .eq(TrafficRawRecord::getDeviceId, device.getId())
                    .eq(TrafficRawRecord::getDeviceRecordId, item.deviceRecordId()));
            if (exists != null && exists > 0) {
                duplicated++;
                continue;
            }

            boolean cached = Boolean.TRUE.equals(item.cached());
            TrafficRawRecord record = new TrafficRawRecord();
            record.setDeviceId(device.getId());
            record.setSpotId(device.getSpotId());
            record.setZoneId(device.getZoneId());
            record.setRecordType(item.recordType() == null ? 1 : item.recordType());
            record.setDeviceRecordId(item.deviceRecordId());
            record.setVisitorCount(item.visitorCount() == null ? 0 : item.visitorCount());
            record.setCollectTime(item.collectTime() == null ? now : item.collectTime());
            record.setUploadTime(now);
            record.setIsCached(cached ? 1 : 0);
            record.setSyncStatus(1);
            rawRecordMapper.insert(record);

            accepted++;
            uploadedByDevice.merge(device.getId(), 1, Integer::sum);
            if (cached) {
                cachedByDevice.merge(device.getId(), 1, Integer::sum);
            }
        }

        // 刷新设备心跳；补传场景同步扣减待补传条数
        for (Map.Entry<Long, Integer> entry : uploadedByDevice.entrySet()) {
            Long deviceId = entry.getKey();
            Device cachedDevice = deviceCache.values().stream()
                    .filter(d -> deviceId.equals(d.getId())).findFirst().orElse(null);
            Device update = new Device();
            update.setId(deviceId);
            update.setLastHeartbeatAt(now);
            int cachedCount = cachedByDevice.getOrDefault(deviceId, 0);
            if (cachedCount > 0 && cachedDevice != null) {
                int pending = cachedDevice.getCachePendingCount() == null ? 0 : cachedDevice.getCachePendingCount();
                update.setOnlineStatus(1);
                update.setCachePendingCount(Math.max(0, pending - cachedCount));
            }
            deviceMapper.updateById(update);
        }

        if (duplicated > 0) {
            messages.add("重复上报 " + duplicated + " 条，已按幂等规则忽略");
        }
        return new CollectResult(accepted, duplicated, rejected, rawRecordMapper.countPendingSync(), messages);
    }
}
