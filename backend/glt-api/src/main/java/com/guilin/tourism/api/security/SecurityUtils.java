package com.guilin.tourism.api.security;

import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.security.LoginUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录人工具。
 *
 * <p>数据范围在这里落地：景区管理员的请求会被强制改成本景区，
 * 商户 / 农户账号的订单查询会被强制改成本店铺，避免越权访问别人的数据。</p>
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /** 当前登录人，未登录返回 null */
    public static LoginUser current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser user) {
            return user;
        }
        return null;
    }

    /** 当前登录人，未登录直接抛 401 */
    public static LoginUser require() {
        LoginUser user = current();
        if (user == null) {
            throw new BizException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        return user;
    }

    /**
     * 解析要查询的景区 ID：景区管理员忽略请求参数，强制使用自己绑定的景区。
     */
    public static Long resolveSpotId(Long requested) {
        LoginUser user = current();
        if (user != null && user.isSpotAdmin()) {
            return user.getSpotId();
        }
        return requested;
    }

    /**
     * 解析要查询的用户 ID：普通游客只能查自己，管理端可以按参数查。
     */
    public static Long resolveUserId(Long requested) {
        LoginUser user = current();
        if (user == null) {
            return requested;
        }
        if (user.isPlatformAdmin() || user.isSpotAdmin()) {
            return requested;
        }
        return user.getUserId();
    }

    /** 操作人名称，写审计日志用 */
    public static String currentName() {
        LoginUser user = current();
        return user == null ? "匿名" : (user.getNickname() == null ? user.getUsername() : user.getNickname());
    }
}