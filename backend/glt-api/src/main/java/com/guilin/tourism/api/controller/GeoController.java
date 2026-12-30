package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.service.manage.ManageScenicService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 地图与定位数据接口（对应「地图与定位」页）。
 *
 * <p>只吐坐标与承载量这类公开字段，不做任何定位采集：
 * 用户的当前位置由浏览器定位后随请求参数带给智能体，平台侧不落库、不追踪。</p>
 *
 * <p>坐标统一为 WGS-84（与浏览器 Geolocation 一致）。高德 / 腾讯瓦片是 GCJ-02，
 * 直接叠加会有 300~500 米偏移，因此本接口不提供也不可能提供「纠偏后的」坐标，
 * 前端如需底图必须自行做坐标转换，这一点写在页面说明里。</p>
 */
@RestController
@RequestMapping("/api/v1/geo")
public class GeoController {

    private final ManageScenicService scenicService;

    public GeoController(ManageScenicService scenicService) {
        this.scenicService = scenicService;
    }

    /** 景区 + 景点坐标全集：一次取回，前端按当前定位自行算距离与排序。 */
    @GetMapping("/points")
    @PreAuthorize("hasAuthority('geo:map:view')")
    public Result<GeoView> points() {
        List<ScenicSpot> spots = scenicService.pageSpots(null, 1, 1, 200).getRecords();
        List<Attraction> attractions = scenicService.listAttractions(null, null);
        return Result.ok(new GeoView(spots, attractions, "WGS-84", "浏览器定位，平台不落库"));
    }

    /** 地图页数据包：两个列表 + 坐标系声明，避免前端靠猜。 */
    public record GeoView(List<ScenicSpot> spots,
                          List<Attraction> attractions,
                          String coordinateSystem,
                          String locationPolicy) {
    }
}
