package com.guilin.tourism.domain.entity.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 智能体对话消息（数据库域：智能体域 / agent_message）。
 *
 * <p>保留每轮的意图、命中工具与取数结果，既支撑多轮上下文，
 * 也让「这答案是查了哪张表得来的」可追溯——答辩时可直接展示。</p>
 */
@Data
@TableName("agent_message")
public class AgentMessage {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    /** user 提问 / assistant 回答 / system 系统提示 */
    private String role;
    private String content;
    /** 意图编码 */
    private String intent;
    /** 命中的工具编码 */
    private String toolCode;
    /** 取数结果 JSON（已脱敏，供前端展示引用数据） */
    private String dataJson;
    /** local-rule / deepseek / huaweicloud ... */
    private String provider;
    /** 答案是否完全由取数结果支撑（防幻觉校验结果） */
    private Integer grounded;
    private Integer latencyMs;
    private LocalDateTime createdAt;
}