package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.security.AuditLog;
import com.guilin.tourism.domain.entity.security.BlockchainRecord;
import com.guilin.tourism.service.security.AuditLogService;
import com.guilin.tourism.service.security.ChainRecordService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 安全与存证接口。
 *
 * <pre>
 * GET  /api/v1/security/chain-records                 存证记录分页
 * GET  /api/v1/security/chain-records/latest          最近存证
 * POST /api/v1/security/chain-records/{recordNo}/verify  校验存证是否被篡改
 * GET  /api/v1/security/audit-logs                    操作审计日志
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/security")
public class SecurityController {

    private final ChainRecordService chainRecordService;
    private final AuditLogService auditLogService;

    public SecurityController(ChainRecordService chainRecordService, AuditLogService auditLogService) {
        this.chainRecordService = chainRecordService;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/chain-records")
    @PreAuthorize("hasAuthority('security:chain:view')")
    public Result<PageResult<BlockchainRecord>> chainRecords(@RequestParam(required = false) Integer bizType,
                                                             @RequestParam(defaultValue = "1") long page,
                                                             @RequestParam(defaultValue = "10") long size) {
        return Result.ok(chainRecordService.page(bizType, page, size));
    }

    @GetMapping("/chain-records/latest")
    @PreAuthorize("hasAuthority('security:chain:view')")
    public Result<List<BlockchainRecord>> latestChainRecords(@RequestParam(defaultValue = "6") int limit) {
        return Result.ok(chainRecordService.latest(limit));
    }

    @PostMapping("/chain-records/{recordNo}/verify")
    @PreAuthorize("hasAuthority('security:chain:view')")
    public Result<ChainRecordService.VerifyResult> verify(@PathVariable String recordNo) {
        return Result.ok(chainRecordService.verify(recordNo));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('security:chain:view')")
    public Result<PageResult<AuditLog>> auditLogs(@RequestParam(required = false) String module,
                                                  @RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size) {
        return Result.ok(auditLogService.page(module, page, size));
    }
}
