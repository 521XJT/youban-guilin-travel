package com.guilin.tourism.domain.entity.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 智能体调用审计（数据库域：智能体域 / agent_audit_log）。
 *
 * <p>每一次提问都会留痕：谁问的、什么角色、命中什么意图、执行了什么查询、
 * 是否被安全策略拦截。越权提问与危险 SQL 会以 blocked=1 记录在这里。</p>
 */
@Data
@TableName("agent_audit_log")
public class AgentAuditLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String sessionNo;
    private Long userId;
    private String userName;
    private String agentRole;
    private String channel;
    private String question;
    private String intent;
    private String toolCode;
    /** 实际执行的只读查询（Text2SQL 场景） */
    private String queryText;
    /** 1 放行 0 拦截 */
    private Integer allowed;
    private String blockReason;
    private Integer rowCount;
    private Integer costMs;
    private LocalDateTime createdAt;
}