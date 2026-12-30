package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.traffic.Device;
import com.guilin.tourism.service.traffic.DeviceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import com.guilin.tourism.api.security.SecurityUtils;

/**
 * 硬件设备状态接口。
 *
 * <pre>
 * GET /api/v1/device/status?spotId=1
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/device")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    /** 设备状态总览：设备明细 + 在线 / 离线 / 弱网缓存统计 */
    public record DeviceStatus(int total, int online, int offline, int weakNetwork,
                               int pendingCacheCount, List<Device> devices) {
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public Result<DeviceStatus> status(@RequestParam(required = false) Long spotId) {
        Long scopedSpotId = SecurityUtils.resolveSpotId(spotId);
        List<Device> devices = deviceService.listBySpot(scopedSpotId);
        int online = 0;
        int offline = 0;
        int weak = 0;
        for (Device device : devices) {
            Integer status = device.getOnlineStatus();
            if (status == null || status == 0) {
                offline++;
            } else if (status == 2) {
                weak++;
                online++;
            } else {
                online++;
            }
        }
        return Result.ok(new DeviceStatus(devices.size(), online, offline, weak,
                deviceService.pendingCacheCount(scopedSpotId), devices));
    }
}
