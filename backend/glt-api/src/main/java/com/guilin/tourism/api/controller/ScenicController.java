package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.service.content.AttractionService;
import com.guilin.tourism.service.content.ScenicSpotService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 景区与景点基础数据接口。
 *
 * <pre>
 * GET /api/v1/scenic/spots                        景区列表（供小程序选择）
 * GET /api/v1/scenic/spots/{spotId}/attractions   景区下的景点列表
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/scenic")
public class ScenicController {

    private final ScenicSpotService scenicSpotService;
    private final AttractionService attractionService;

    public ScenicController(ScenicSpotService scenicSpotService, AttractionService attractionService) {
        this.scenicSpotService = scenicSpotService;
        this.attractionService = attractionService;
    }

    @GetMapping("/spots")
    public Result<List<ScenicSpot>> spots() {
        return Result.ok(scenicSpotService.listActive());
    }

    @GetMapping("/spots/{spotId}/attractions")
    public Result<List<Attraction>> attractions(@PathVariable Long spotId) {
        scenicSpotService.getRequired(spotId);
        return Result.ok(attractionService.listBySpot(spotId));
    }
}
