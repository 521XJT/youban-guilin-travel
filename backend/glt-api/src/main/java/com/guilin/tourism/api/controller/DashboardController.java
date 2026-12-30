package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.service.dashboard.DashboardService;
import com.guilin.tourism.service.insight.InsightBriefingService;
import com.guilin.tourism.service.insight.InsightService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 全局数据看板接口。
 *
 * <pre>
 * GET /api/v1/dashboard/overview   客流 / 订单 / 交易额 / 设备 / 存证 一屏聚合
 * GET /api/v1/dashboard/insights   主动洞察简报（系统找人：环比、承载率、预测、库存与待办）
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final InsightBriefingService briefingService;

    public DashboardController(DashboardService dashboardService,
                               InsightBriefingService briefingService) {
        this.dashboardService = dashboardService;
        this.briefingService = briefingService;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<DashboardService.DashboardOverview> overview() {
        return Result.ok(dashboardService.overview());
    }

    /**
     * 今日洞察简报：规则引擎找事实，大模型（可用时）负责说人话。
     * 返回的每条洞察都可能带 action（例如「一键发布限流公告」）。
     */
    @GetMapping("/insights")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public Result<InsightService.Briefing> insights() {
        return Result.ok(briefingService.briefing());
    }
}