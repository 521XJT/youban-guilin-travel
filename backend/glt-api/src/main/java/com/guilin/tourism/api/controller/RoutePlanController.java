package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.service.route.RoutePlanService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 路线规划接口（核心链路之一）。
 *
 * <pre>
 * POST /api/v1/route/plan          生成个性化路线（调用遗传算法）
 * GET  /api/v1/route/mine          我的路线列表（分页）
 * GET  /api/v1/route/{routeNo}     路线详情（含行程时间轴）
 * POST /api/v1/route/{routeNo}/save    收藏 / 取消收藏
 * POST /api/v1/route/{routeNo}/share   生成分享码
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/route")
public class RoutePlanController {

    private final RoutePlanService routePlanService;

    public RoutePlanController(RoutePlanService routePlanService) {
        this.routePlanService = routePlanService;
    }

    @PostMapping("/plan")
    public Result<RoutePlanService.PlanOutcome> plan(@RequestBody RoutePlanService.PlanCommand command) {
        return Result.ok("路线生成成功", routePlanService.plan(command));
    }

    @GetMapping("/mine")
    public Result<PageResult<UserRoute>> mine(@RequestParam(required = false) Long userId,
                                              @RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size) {
        return Result.ok(routePlanService.myRoutes(userId, page, size));
    }

    @GetMapping("/{routeNo}")
    public Result<RoutePlanService.RouteDetail> detail(@PathVariable String routeNo) {
        return Result.ok(routePlanService.detail(routeNo));
    }

    @PostMapping("/{routeNo}/save")
    public Result<UserRoute> save(@PathVariable String routeNo,
                                  @RequestParam(defaultValue = "true") boolean saved) {
        return Result.ok(saved ? "已收藏路线" : "已取消收藏", routePlanService.changeSaved(routeNo, saved));
    }

    @PostMapping("/{routeNo}/share")
    public Result<Map<String, String>> share(@PathVariable String routeNo) {
        return Result.ok(Map.of("routeNo", routeNo, "shareCode", routePlanService.share(routeNo)));
    }
}
