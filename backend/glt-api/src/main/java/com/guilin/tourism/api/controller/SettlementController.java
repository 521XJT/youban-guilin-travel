package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.trade.SettlementBatch;
import com.guilin.tourism.domain.entity.trade.SettlementDetail;
import com.guilin.tourism.service.trade.SettlementService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 分成结算接口。
 *
 * <pre>
 * POST /api/v1/settlement/batches/generate                按周期生成结算批次（农户批次自动上链）
 * GET  /api/v1/settlement/batches                         结算批次列表
 * GET  /api/v1/settlement/batches/{batchNo}/details       批次明细
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/settlement")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    @PostMapping("/batches/generate")
    @PreAuthorize("hasAuthority('settlement:view')")
    public Result<SettlementService.GenerateResult> generate(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodEnd,
            @RequestParam(required = false) Long operatorId) {
        return Result.ok("结算批次生成完成", settlementService.generate(periodStart, periodEnd, operatorId));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAuthority('settlement:view')")
    public Result<PageResult<SettlementBatch>> batches(@RequestParam(required = false) Integer ownerType,
                                                       @RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "10") long size) {
        return Result.ok(settlementService.pageBatches(ownerType, page, size));
    }

    @GetMapping("/batches/{batchNo}/details")
    @PreAuthorize("hasAuthority('settlement:view')")
    public Result<List<SettlementDetail>> details(@PathVariable String batchNo) {
        return Result.ok(settlementService.batchDetails(batchNo));
    }
}
