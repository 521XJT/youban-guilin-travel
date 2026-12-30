package com.guilin.tourism.domain.entity.security;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 后台操作审计日志（数据库域：安全与存证域 / audit_log）。 */
@Data
@TableName("audit_log")
public class AuditLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String userName;
    private Integer userType;
    private String module;
    /** 1新增 2修改 3删除 4审核 5导出 6登录 7下发指令 */
    private Integer action;
    private String bizType;
    private Long bizId;
    private String beforeData;
    private String afterData;
    private String operationIp;
    private Integer result;
    private String remark;
    private LocalDateTime createdAt;
}
