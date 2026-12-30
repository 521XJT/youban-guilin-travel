package com.guilin.tourism.domain.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 登录日志（数据库域：用户与权限域 / sys_login_log）。 */
@Data
@TableName("sys_login_log")
public class SysLoginLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String loginName;
    /** 1微信小程序 2管理后台 */
    private Integer loginType;
    private String loginIp;
    private String userAgent;
    /** 0失败 1成功 */
    private Integer loginResult;
    private String failReason;
    private LocalDateTime createdAt;
}