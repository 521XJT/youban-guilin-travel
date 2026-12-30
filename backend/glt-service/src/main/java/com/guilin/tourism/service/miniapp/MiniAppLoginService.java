package com.guilin.tourism.service.miniapp;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.system.SysUser;
import com.guilin.tourism.domain.mapper.system.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 小程序微信登录（演示实现）。
 *
 * <p>真实上线时这里应调用 {@code code2Session} 用 wx.login 的 code 换取 openid，
 * 本项目在实验室环境用 code 派生一个稳定的 openid 并落库，保证同一台设备
 * 重复登录拿到同一个 userId —— 这样「我的路线 / 我的订单 / 我的收藏」才能串起来。</p>
 */
@Service
public class MiniAppLoginService {

    private final SysUserMapper userMapper;

    public MiniAppLoginService(SysUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    /**
     * 微信一键登录：按 openid 找游客账号，没有就自动注册一个。
     *
     * @param code      小程序 wx.login 返回的 code
     * @param nickname  授权得到的昵称（可空）
     * @param avatarUrl 授权得到的头像（可空）
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> wxLogin(String code, String nickname, String avatarUrl) {
        String raw = (code == null || code.isBlank()) ? "demo" : code.trim();
        // 只保留安全字符，避免把任意输入直接拼进 openid
        String safe = raw.replaceAll("[^A-Za-z0-9_-]", "");
        if (safe.isEmpty()) {
            safe = "demo";
        }
        String openId = "enc(openid_wx" + safe + ")";

        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getOpenId, openId).last("LIMIT 1"));

        if (user == null) {
            user = new SysUser();
            user.setUsername("wx_" + safe);
            user.setNickname(nickname == null || nickname.isBlank() ? "微信游客" : nickname);
            user.setAvatarUrl(avatarUrl);
            user.setOpenId(openId);
            user.setUserType(1);
            user.setStatus(1);
            user.setRegisterSource(1);
            user.setGender(0);
            user.setLastLoginAt(LocalDateTime.now());
            user.setCreatedAt(LocalDateTime.now());
            userMapper.insert(user);
        } else {
            SysUser update = new SysUser();
            update.setId(user.getId());
            update.setLastLoginAt(LocalDateTime.now());
            if (nickname != null && !nickname.isBlank()) {
                update.setNickname(nickname);
            }
            if (avatarUrl != null && !avatarUrl.isBlank()) {
                update.setAvatarUrl(avatarUrl);
            }
            userMapper.updateById(update);
            user = userMapper.selectById(user.getId());
        }

        user.setPassword(null);
        Map<String, Object> result = new HashMap<>();
        result.put("userId", user.getId());
        result.put("nickname", user.getNickname());
        result.put("avatarUrl", user.getAvatarUrl());
        result.put("user", user);
        return result;
    }
}