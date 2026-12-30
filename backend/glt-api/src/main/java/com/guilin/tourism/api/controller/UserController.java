package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.system.SysUser;
import com.guilin.tourism.domain.mapper.system.SysUserMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户接口（当前仅提供基础查询，登录鉴权在接入阶段补充）。
 *
 * <pre>
 * GET /api/v1/user/{userId}   用户信息，小程序个人中心使用
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/user")
public class UserController {

    private final SysUserMapper sysUserMapper;

    public UserController(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @GetMapping("/{userId}")
    public Result<SysUser> detail(@PathVariable Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "用户不存在");
        }
        return Result.ok(user);
    }
}
