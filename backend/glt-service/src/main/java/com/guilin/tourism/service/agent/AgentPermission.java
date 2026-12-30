package com.guilin.tourism.service.agent;

import com.guilin.tourism.common.security.LoginUser;

/**
 * 智能体权限等级（三档）。
 *
 * <p>等级是「包含关系」：ADMIN 能做 OPERATOR 与 VISITOR 的事，OPERATOR 能做 VISITOR 的事。
 * 关键点在于——等级由服务端根据登录态判定，<b>小程序端即使伪造 role 参数也不会被采信</b>。</p>
 */
public enum AgentPermission {

    /** 游客：只能查景点、路线、住宿等公开资源，以及自己的订单 */
    VISITOR(1, "游客"),
    /** 运营 / 审核员 / 景区管理员 / 商户农户：可以看统计与列表，不能改基础配置 */
    OPERATOR(2, "运营人员"),
    /** 平台管理员：全部能力，含新增基础数据与只读 SQL 即席查询 */
    ADMIN(3, "平台管理员");

    private final int level;
    private final String label;

    AgentPermission(int level, String label) {
        this.level = level;
        this.label = label;
    }

    public int getLevel() {
        return level;
    }

    public String getLabel() {
        return label;
    }

    /** 当前等级是否覆盖所需等级 */
    public boolean covers(AgentPermission required) {
        return required == null || this.level >= required.level;
    }

    /**
     * 由登录态推导智能体权限等级。
     * 判定顺序：平台管理权限 → 平台管理员角色 → 其它后台角色 → 游客。
     */
    public static AgentPermission from(LoginUser user) {
        if (user == null) {
            return VISITOR;
        }
        String role = user.getRoleCode();
        // 平台管理员：全平台运维，可以用全部能力（含新增基础数据与只读即席查询）
        if ("PLATFORM_ADMIN".equals(role) || user.hasPermission("system:manage")) {
            return ADMIN;
        }
        // 运营级：审核员、运营人员、景区管理员
        if ("OPERATOR".equals(role) || "REVIEWER".equals(role) || "SPOT_ADMIN".equals(role)) {
            return OPERATOR;
        }
        // 商户 / 农户 / 游客：智能体只开放游客能力。
        // 商户与农户使用各自专属的管理页面，避免通过智能体跨界看到别家的订单数据。
        return VISITOR;
    }
}