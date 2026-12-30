package com.guilin.tourism.service.manage;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.profile.VisitorFeedback;
import com.guilin.tourism.domain.entity.system.SysConfig;
import com.guilin.tourism.domain.entity.system.SysLoginLog;
import com.guilin.tourism.domain.entity.system.SysMessage;
import com.guilin.tourism.domain.entity.system.SysPermission;
import com.guilin.tourism.domain.entity.system.SysRole;
import com.guilin.tourism.domain.entity.system.SysRolePermission;
import com.guilin.tourism.domain.entity.system.SysUser;
import com.guilin.tourism.domain.mapper.profile.VisitorFeedbackMapper;
import com.guilin.tourism.domain.mapper.system.SysConfigMapper;
import com.guilin.tourism.domain.mapper.system.SysLoginLogMapper;
import com.guilin.tourism.domain.mapper.system.SysMessageMapper;
import com.guilin.tourism.domain.mapper.system.SysPermissionMapper;
import com.guilin.tourism.domain.mapper.system.SysRoleMapper;
import com.guilin.tourism.domain.mapper.system.SysRolePermissionMapper;
import com.guilin.tourism.domain.mapper.system.SysUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统管理服务：后台账号、角色权限分配、平台配置、登录日志、用户反馈、消息推送。
 * 对应大创方案里的「系统管理 & 权限模块」。
 */
@Service
public class ManageSystemService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysConfigMapper configMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final VisitorFeedbackMapper feedbackMapper;
    private final SysMessageMapper messageMapper;
    private final PasswordEncoder passwordEncoder;

    public ManageSystemService(SysUserMapper userMapper, SysRoleMapper roleMapper,
                               SysPermissionMapper permissionMapper, SysRolePermissionMapper rolePermissionMapper,
                               SysConfigMapper configMapper, SysLoginLogMapper loginLogMapper,
                               VisitorFeedbackMapper feedbackMapper, SysMessageMapper messageMapper,
                               PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.configMapper = configMapper;
        this.loginLogMapper = loginLogMapper;
        this.feedbackMapper = feedbackMapper;
        this.messageMapper = messageMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /** 角色视图：角色 + 已分配的权限点 ID */
    public record RoleView(Long id, String roleCode, String roleName, Integer roleLevel,
                           String description, List<Long> permissionIds) {
    }

    public record MessageCommand(String title, String content, Integer msgType,
                                 Integer targetType, Long targetId, Long senderId, String senderName) {
    }

    /* ---------------- 后台账号 ---------------- */

    public PageResult<SysUser> pageUsers(String keyword, Integer userType, long current, long size) {
        Page<SysUser> page = userMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysUser>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), SysUser::getUsername, keyword)
                        .eq(userType != null, SysUser::getUserType, userType)
                        .orderByAsc(SysUser::getUserType)
                        .orderByAsc(SysUser::getId));
        page.getRecords().forEach(u -> u.setPassword(null));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 新增或编辑后台账号；新增时必须给初始密码 */
    @Transactional(rollbackFor = Exception.class)
    public SysUser saveUser(SysUser user, String rawPassword) {
        if (user.getUsername() == null || user.getUsername().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "账号不能为空");
        }
        if (user.getId() == null) {
            Long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getUsername, user.getUsername()));
            if (exists != null && exists > 0) {
                throw new BizException(ResultCode.OPERATION_CONFLICT, "账号已存在");
            }
            if (rawPassword == null || rawPassword.length() < 6) {
                throw new BizException(ResultCode.PARAM_ERROR, "初始密码至少 6 位");
            }
            user.setPassword(passwordEncoder.encode(rawPassword));
            user.setStatus(user.getStatus() == null ? 1 : user.getStatus());
            user.setUserType(user.getUserType() == null ? 2 : user.getUserType());
            user.setRegisterSource(2);
            user.setCreatedAt(LocalDateTime.now());
            user.setUpdatedAt(LocalDateTime.now());
            userMapper.insert(user);
        } else {
            user.setPassword(null);
            user.setUsername(null);
            user.setUpdatedAt(LocalDateTime.now());
            userMapper.updateById(user);
        }
        SysUser saved = userMapper.selectById(user.getId());
        if (saved != null) {
            saved.setPassword(null);
        }
        return saved;
    }

    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long userId, String rawPassword) {
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new BizException(ResultCode.PARAM_ERROR, "新密码至少 6 位");
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "账号不存在");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(rawPassword));
        update.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(update);
    }

    @Transactional(rollbackFor = Exception.class)
    public SysUser toggleUser(Long userId, boolean enabled) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ResultCode.NOT_FOUND, "账号不存在");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setStatus(enabled ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(update);
        SysUser saved = userMapper.selectById(userId);
        saved.setPassword(null);
        return saved;
    }

    /* ---------------- 角色与权限 ---------------- */

    public List<RoleView> roles() {
        List<SysRole> roles = roleMapper.selectList(Wrappers.<SysRole>lambdaQuery().orderByAsc(SysRole::getRoleLevel));
        List<RoleView> views = new ArrayList<>();
        for (SysRole role : roles) {
            List<SysRolePermission> mappings = rolePermissionMapper.selectList(
                    Wrappers.<SysRolePermission>lambdaQuery().eq(SysRolePermission::getRoleId, role.getId()));
            List<Long> permIds = new ArrayList<>();
            mappings.forEach(m -> permIds.add(m.getPermissionId()));
            views.add(new RoleView(role.getId(), role.getRoleCode(), role.getRoleName(),
                    role.getRoleLevel(), role.getDescription(), permIds));
        }
        return views;
    }

    public List<SysPermission> permissions() {
        return permissionMapper.selectList(Wrappers.<SysPermission>lambdaQuery()
                .eq(SysPermission::getStatus, 1).orderByAsc(SysPermission::getSortNo));
    }

    /** 重新分配角色权限：先清空再写入，保证与前端勾选结果一致 */
    @Transactional(rollbackFor = Exception.class)
    public RoleView assignPermissions(Long roleId, List<Long> permissionIds) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(ResultCode.NOT_FOUND, "角色不存在");
        }
        rolePermissionMapper.delete(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleId, roleId));
        if (permissionIds != null) {
            for (Long permId : permissionIds) {
                SysRolePermission rp = new SysRolePermission();
                rp.setRoleId(roleId);
                rp.setPermissionId(permId);
                rp.setCreatedAt(LocalDateTime.now());
                rolePermissionMapper.insert(rp);
            }
        }
        return roles().stream().filter(r -> r.id().equals(roleId)).findFirst().orElse(null);
    }

    /* ---------------- 平台配置 ---------------- */

    public List<SysConfig> configs(String group) {
        return configMapper.selectList(Wrappers.<SysConfig>lambdaQuery()
                .eq(group != null && !group.isBlank(), SysConfig::getConfigGroup, group)
                .orderByAsc(SysConfig::getConfigGroup)
                .orderByAsc(SysConfig::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public SysConfig saveConfig(String key, String value, Long updatedBy) {
        SysConfig config = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, key).last("LIMIT 1"));
        if (config == null) {
            throw new BizException(ResultCode.NOT_FOUND, "配置项不存在：" + key);
        }
        SysConfig update = new SysConfig();
        update.setId(config.getId());
        update.setConfigValue(value);
        update.setUpdatedBy(updatedBy);
        update.setUpdatedAt(LocalDateTime.now());
        configMapper.updateById(update);
        return configMapper.selectById(config.getId());
    }

    /* ---------------- 日志 / 反馈 / 消息 ---------------- */

    public PageResult<SysLoginLog> pageLoginLogs(long current, long size) {
        Page<SysLoginLog> page = loginLogMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysLoginLog>lambdaQuery().orderByDesc(SysLoginLog::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    public PageResult<VisitorFeedback> pageFeedback(Integer status, long current, long size) {
        Page<VisitorFeedback> page = feedbackMapper.selectPage(new Page<>(current, size),
                Wrappers.<VisitorFeedback>lambdaQuery()
                        .eq(status != null, VisitorFeedback::getStatus, status)
                        .orderByAsc(VisitorFeedback::getStatus)
                        .orderByDesc(VisitorFeedback::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    @Transactional(rollbackFor = Exception.class)
    public VisitorFeedback replyFeedback(Long id, String reply, Long handlerId, Integer status) {
        VisitorFeedback fb = feedbackMapper.selectById(id);
        if (fb == null) {
            throw new BizException(ResultCode.NOT_FOUND, "反馈不存在");
        }
        VisitorFeedback update = new VisitorFeedback();
        update.setId(id);
        update.setReply(reply);
        update.setHandlerId(handlerId);
        update.setStatus(status == null ? 2 : status);
        update.setHandledAt(LocalDateTime.now());
        feedbackMapper.updateById(update);
        return feedbackMapper.selectById(id);
    }

    public PageResult<SysMessage> pageMessages(long current, long size) {
        Page<SysMessage> page = messageMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysMessage>lambdaQuery().orderByDesc(SysMessage::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 发送小程序推送：真实环境应对接微信订阅消息，这里落库记录并返回预估触达人数 */
    @Transactional(rollbackFor = Exception.class)
    public SysMessage sendMessage(MessageCommand command) {
        if (command == null || command.title() == null || command.title().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "消息标题不能为空");
        }
        int targetType = command.targetType() == null ? 1 : command.targetType();
        int reach;
        if (targetType == 3) {
            reach = 1;
        } else if (targetType == 2) {
            reach = 2860;
        } else {
            reach = (int) (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()) * 200);
        }
        SysMessage message = new SysMessage();
        message.setTitle(command.title());
        message.setContent(command.content());
        message.setMsgType(command.msgType() == null ? 3 : command.msgType());
        message.setTargetType(targetType);
        message.setTargetId(command.targetId());
        message.setSenderId(command.senderId());
        message.setSenderName(command.senderName());
        message.setSentCount(reach);
        message.setStatus(1);
        message.setSentAt(LocalDateTime.now());
        message.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);
        return message;
    }
}