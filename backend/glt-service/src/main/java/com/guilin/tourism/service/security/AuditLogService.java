package com.guilin.tourism.service.security;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.domain.entity.security.AuditLog;
import com.guilin.tourism.domain.mapper.security.AuditLogMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 后台操作审计服务（安全与存证域）。
 * 审核、上下架、下发调度指令等敏感操作都会留痕，配合分级权限做责任追溯。
 */
@Service
public class AuditLogService {

    /** 1新增 2修改 3删除 4审核 5导出 6登录 7下发指令 */
    public static final int ACTION_UPDATE = 2;
    public static final int ACTION_AUDIT = 4;
    public static final int ACTION_DISPATCH = 7;

    private final AuditLogMapper auditLogMapper;

    public AuditLogService(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    public void log(Long userId, String userName, Integer userType, String module, int action,
                    String bizType, Long bizId, String before, String after, String remark) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setUserName(userName);
        log.setUserType(userType);
        log.setModule(module);
        log.setAction(action);
        log.setBizType(bizType);
        log.setBizId(bizId);
        log.setBeforeData(before);
        log.setAfterData(after);
        log.setResult(1);
        log.setRemark(remark);
        log.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(log);
    }

    public PageResult<AuditLog> page(String module, long current, long size) {
        Page<AuditLog> page = auditLogMapper.selectPage(new Page<>(current, size),
                Wrappers.<AuditLog>lambdaQuery()
                        .eq(module != null && !module.isBlank(), AuditLog::getModule, module)
                        .orderByDesc(AuditLog::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }
}
