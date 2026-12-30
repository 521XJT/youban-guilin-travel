package com.guilin.tourism.api.controller;

import com.guilin.tourism.api.security.SecurityUtils;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.common.security.LoginUser;
import com.guilin.tourism.service.security.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口。
 *
 * <pre>
 * POST /api/v1/auth/login    账号密码登录，返回 JWT
 * GET  /api/v1/auth/me       当前登录人（含角色 / 权限 / 数据范围），前端用来渲染菜单
 * POST /api/v1/auth/logout   退出登录（无状态 token，前端丢弃即可）
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<AuthService.LoginResult> login(@RequestBody AuthService.LoginCommand command,
                                                 HttpServletRequest request) {
        String ip = clientIp(request);
        String userAgent = request.getHeader("User-Agent");
        return Result.ok("登录成功", authService.login(command, ip, userAgent));
    }

    @GetMapping("/me")
    public Result<LoginUser> me() {
        return Result.ok(SecurityUtils.require());
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.ok("已退出登录", null);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}