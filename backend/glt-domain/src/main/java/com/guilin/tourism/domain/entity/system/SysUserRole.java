package com.guilin.tourism.domain.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户角色关联（数据库域：用户与权限域 / sys_user_role）。
 * data_scope 决定账号能看到多少数据：全平台 / 本景区 / 本店铺 / 仅本人。
 */
@Data
@TableName("sys_user_role")
public class SysUserRole {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long roleId;
    /** 1全平台 2本景区 3本店铺 4仅本人 */
    private Integer dataScope;
    /** data_scope=2 时绑定的景区 */
    private Long scopeSpotId;
    /** data_scope=3 时绑定的商户 / 农户 */
    private Long scopeOwnerId;
    private LocalDateTime createdAt;
}