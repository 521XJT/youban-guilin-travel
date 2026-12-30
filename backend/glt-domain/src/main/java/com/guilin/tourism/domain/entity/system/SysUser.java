package com.guilin.tourism.domain.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 用户账号（数据库域：用户与权限域 / sys_user）。游客、管理员、商户、农户统一账号。 */
@Data
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String nickname;
    private String realName;
    private String phone;
    private String avatarUrl;
    /** 登录密码（BCrypt 哈希），对外返回时会被清空 */
    private String password;
    private String idCardHash;
    /** 1游客 2平台管理员 3景区管理员 4商户 5农户 */
    private Integer userType;
    private String openId;
    private String unionId;
    private Integer gender;
    /** 0禁用 1正常 2待激活 */
    private Integer status;
    private Integer registerSource;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer isDeleted;
}