package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.row.HeatCellRow;
import com.guilin.tourism.service.traffic.TrafficCollectService;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import com.guilin.tourism.api.security.SecurityUtils;

/**
 * 客流采集与统计接口（核心链路之二）。
 *
 * <pre>
 * POST /api/v1/traffic/collect        硬件上报原始客流数据（支持批量与弱网补传）
 * GET  /api/v1/traffic/realtime       实时客流看板
 * GET  /api/v1/traffic/trend          小时客流曲线（今日 vs 昨日）
 * GET  /api/v1/traffic/heat           客流热力分布
 * POST /api/v1/traffic/stat/rebuild   由原始数据重算统计与预警
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/traffic")
public class TrafficController {

    private final TrafficCollectService collectService;
    private final TrafficStatService statService;

    public TrafficController(TrafficCollectService collectService, TrafficStatService statService) {
        this.collectService = collectService;
        this.statService = statService;
    }

    /** 硬件上报报文 */
    public record CollectRequest(List<TrafficCollectService.CollectItem> items) {
    }

    @PostMapping("/collect")
    public Result<TrafficCollectService.CollectResult> collect(@RequestBody CollectRequest request) {
        return Result.ok(collectService.collect(request == null ? List.of() : request.items()));
    }

    @GetMapping("/realtime")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public Result<TrafficStatService.Realtime> realtime(@RequestParam Long spotId) {
        return Result.ok(statService.realtime(SecurityUtils.resolveSpotId(spotId)));
    }

    @GetMapping("/trend")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public Result<TrafficStatService.Trend> trend(
            @RequestParam Long spotId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate compareDate) {
        return Result.ok(statService.trend(SecurityUtils.resolveSpotId(spotId), date, compareDate));
    }

    @GetMapping("/heat")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public Result<List<HeatCellRow>> heat(
            @RequestParam Long spotId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(statService.heat(SecurityUtils.resolveSpotId(spotId), date));
    }

    /** 历史客流查询（按日期区间，最多查 90 天） */
    @GetMapping("/history")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public Result<List<TrafficStatService.DailyTraffic>> history(
            @RequestParam Long spotId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return Result.ok(statService.history(SecurityUtils.resolveSpotId(spotId), startDate, endDate));
    }

    /** 导出客流统计报表（CSV） */
    @GetMapping("/history/export")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public ResponseEntity<byte[]> exportHistory(
            @RequestParam Long spotId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        String csv = statService.exportHistoryCsv(SecurityUtils.resolveSpotId(spotId), startDate, endDate);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=traffic-history.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/stat/rebuild")
    @PreAuthorize("hasAuthority('flow:monitor:view')")
    public Result<TrafficStatService.RebuildResult> rebuild(
            @RequestParam Long spotId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok("统计重算完成", statService.rebuild(SecurityUtils.resolveSpotId(spotId), date));
    }
}
