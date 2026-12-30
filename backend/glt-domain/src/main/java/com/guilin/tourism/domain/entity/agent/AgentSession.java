package com.guilin.tourism.domain.entity.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 业务智能体会话（数据库域：智能体域 / agent_session）。
 *
 * <p>一次对话一个会话，slots_json 保存槽位（目的地、天数、预算、人群标签等），
 * 用于多轮对话的上下文继承——游客第二句只说「改成 3 天」也能被理解。</p>
 */
@Data
@TableName("agent_session")
public class AgentSession {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String sessionNo;
    private Long userId;
    /** VISITOR 游客 / OPERATOR 运营与商户 / ADMIN 平台管理员 */
    private String agentRole;
    /** MINI 小程序 / ADMIN 管理端 */
    private String channel;
    private String title;
    /** 槽位 JSON：{"spotName":"象鼻山","days":3,"budget":2000,...} */
    private String slotsJson;
    /** 待确认的高危动作 JSON（新增景点等），确认后才执行 */
    private String pendingAction;
    private Integer messageCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}