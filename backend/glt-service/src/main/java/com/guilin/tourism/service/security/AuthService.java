package com.guilin.tourism.service.security;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.security.LoginUser;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.system.SysLoginLog;
import com.guilin.tourism.domain.entity.system.SysRole;
import com.guilin.tourism.domain.entity.system.SysUser;
import com.guilin.tourism.domain.entity.system.SysUserRole;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.system.SysLoginLogMapper;
import com.guilin.tourism.domain.mapper.system.SysPermissionMapper;
import com.guilin.tourism.domain.mapper.system.SysRoleMapper;
import com.guilin.tourism.domain.mapper.system.SysUserMapper;
import com.guilin.tourism.domain.mapper.system.SysUserRoleMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 认证服务（用户与权限域）。
 *
 * <p>负责：账号密码校验（BCrypt）、装配登录上下文（角色 + 权限 + 数据范围）、
 * 签发 JWT、写登录日志。数据范围是这一层的重点——它决定账号能看到哪些数据。</p>
 */
@Service
public class AuthService {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysPermissionMapper sysPermissionMapper;
    private final SysLoginLogMapper sysLoginLogMapper;
    private final ScenicSpotMapper scenicSpotMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(SysUserMapper sysUserMapper, SysRoleMapper sysRoleMapper,
                       SysUserRoleMapper sysUserRoleMapper, SysPermissionMapper sysPermissionMapper,
                       SysLoginLogMapper sysLoginLogMapper, ScenicSpotMapper scenicSpotMapper,
                       PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysPermissionMapper = sysPermissionMapper;
        this.sysLoginLogMapper = sysLoginLogMapper;
        this.scenicSpotMapper = scenicSpotMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    public record LoginCommand(String username, String password) {
    }

    public record LoginResult(String token, long expiresIn, LoginUser user) {
    }

    /** 账号密码登录 */
    @Transactional(rollbackFor = Exception.class)
    public LoginResult login(LoginCommand command, String ip, String userAgent) {
        if (command == null || command.username() == null || command.password() == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "请输入用户名和密码");
        }
        SysUser user = sysUserMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, command.username().trim())
                .last("LIMIT 1"));
        if (user == null) {
            writeLoginLog(null, command.username(), ip, userAgent, 0, "账号不存在");
            throw new BizException(ResultCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            writeLoginLog(user.getId(), command.username(), ip, userAgent, 0, "账号已停用");
            throw new BizException(ResultCode.FORBIDDEN, "账号已停用，请联系平台管理员");
        }
        if (user.getPassword() == null || !passwordEncoder.matches(command.password(), user.getPassword())) {
            writeLoginLog(user.getId(), command.username(), ip, userAgent, 0, "密码错误");
            throw new BizException(ResultCode.UNAUTHORIZED, "用户名或密码错误");
        }

        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setLastLoginAt(LocalDateTime.now());
        sysUserMapper.updateById(update);
        writeLoginLog(user.getId(), command.username(), ip, userAgent, 1, null);

        LoginUser loginUser = loadLoginUser(user);
        String token = jwtTokenProvider.createToken(loginUser);
        return new LoginResult(token, jwtTokenProvider.getExpireSeconds(), loginUser);
    }

    /** 装配登录上下文：角色（取层级最高的一个）+ 权限编码 + 数据范围 */
    public LoginUser loadLoginUser(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.UNAUTHORIZED, "登录状态已失效，请重新登录");
        }
        // 账号被停用后，已签发的 token 也应立即失效（过滤器会把异常当作未登录处理）
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ResultCode.UNAUTHORIZED, "账号已停用，请联系平台管理员");
        }
        return loadLoginUser(user);
    }

    private LoginUser loadLoginUser(SysUser user) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setNickname(user.getNickname() == null ? user.getUsername() : user.getNickname());
        loginUser.setUserType(user.getUserType());

        List<SysRole> roles = sysRoleMapper.selectRolesByUserId(user.getId());
        if (!roles.isEmpty()) {
            SysRole primary = roles.get(0);
            loginUser.setRoleCode(primary.getRoleCode());
            loginUser.setRoleName(primary.getRoleName());
        }

        SysUserRole userRole = sysUserRoleMapper.selectOne(Wrappers.<SysUserRole>lambdaQuery()
                .eq(SysUserRole::getUserId, user.getId())
                .orderByAsc(SysUserRole::getRoleId)
                .last("LIMIT 1"));
        if (userRole != null) {
            loginUser.setDataScope(userRole.getDataScope());
            loginUser.setSpotId(userRole.getScopeSpotId());
            loginUser.setOwnerId(userRole.getScopeOwnerId());
            if (userRole.getScopeSpotId() != null) {
                ScenicSpot spot = scenicSpotMapper.selectById(userRole.getScopeSpotId());
                if (spot != null) {
                    loginUser.setSpotName(spot.getSpotName());
                }
            }
        } else {
            // 没配数据范围的账号按最小权限处理：只看自己
            loginUser.setDataScope(4);
        }
        loginUser.setPermissions(sysPermissionMapper.selectPermCodesByUserId(user.getId()));
        return loginUser;
    }

    private void writeLoginLog(Long userId, String loginName, String ip, String userAgent,
                               int result, String failReason) {
        SysLoginLog log = new SysLoginLog();
        log.setUserId(userId);
        log.setLoginName(loginName);
        log.setLoginType(2);
        log.setLoginIp(ip);
        log.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(200, userAgent.length())));
        log.setLoginResult(result);
        log.setFailReason(failReason);
        log.setCreatedAt(LocalDateTime.now());
        sysLoginLogMapper.insert(log);
    }
}
