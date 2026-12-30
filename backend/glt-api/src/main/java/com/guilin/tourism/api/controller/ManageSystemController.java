package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.profile.VisitorFeedback;
import com.guilin.tourism.domain.entity.system.SysConfig;
import com.guilin.tourism.domain.entity.system.SysLoginLog;
import com.guilin.tourism.domain.entity.system.SysMessage;
import com.guilin.tourism.domain.entity.system.SysPermission;
import com.guilin.tourism.domain.entity.system.SysUser;
import com.guilin.tourism.service.manage.ManageSystemService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统管理与权限接口（对应「系统管理 & 权限模块」）。
 *
 * <pre>
 * 账号   ：GET/POST /manage/system/users     POST /users/{id}/reset-password   POST /users/{id}/status
 * 权限   ：GET /manage/system/roles         GET /roles/permissions   POST /roles/{id}/permissions
 * 配置   ：GET /manage/system/configs       POST /configs
 * 日志   ：GET /manage/system/login-logs
 * 反馈   ：GET /manage/system/feedback      POST /feedback/{id}/reply
 * 消息   ：GET /manage/system/messages      POST /messages
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/manage/system")
public class ManageSystemController {

    private final ManageSystemService service;

    public ManageSystemController(ManageSystemService service) {
        this.service = service;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<PageResult<SysUser>> users(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) Integer userType,
                                             @RequestParam(defaultValue = "1") long page,
                                             @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageUsers(keyword, userType, page, size));
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<SysUser> saveUser(@RequestBody SysUser user,
                                    @RequestParam(required = false) String password) {
        return Result.ok(user.getId() == null ? "账号已创建" : "账号已更新", service.saveUser(user, password));
    }

    @PostMapping("/users/{userId}/reset-password")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<Void> resetPassword(@PathVariable Long userId, @RequestParam String password) {
        service.resetPassword(userId, password);
        return Result.ok("密码已重置", null);
    }

    @PostMapping("/users/{userId}/status")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<SysUser> toggleUser(@PathVariable Long userId, @RequestParam boolean enabled) {
        return Result.ok(enabled ? "账号已启用" : "账号已禁用", service.toggleUser(userId, enabled));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<List<ManageSystemService.RoleView>> roles() {
        return Result.ok(service.roles());
    }

    @GetMapping("/roles/permissions")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<List<SysPermission>> permissions() {
        return Result.ok(service.permissions());
    }

    @PostMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<ManageSystemService.RoleView> assignPermissions(@PathVariable Long roleId,
                                                                  @RequestBody List<Long> permissionIds) {
        return Result.ok("权限已保存，相关账号刷新页面即可生效", service.assignPermissions(roleId, permissionIds));
    }

    @GetMapping("/configs")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<List<SysConfig>> configs(@RequestParam(required = false) String group) {
        return Result.ok(service.configs(group));
    }

    @PostMapping("/configs")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<SysConfig> saveConfig(@RequestParam String key, @RequestParam String value,
                                        @RequestParam(required = false) Long updatedBy) {
        return Result.ok("配置已保存", service.saveConfig(key, value, updatedBy));
    }

    @GetMapping("/login-logs")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<PageResult<SysLoginLog>> loginLogs(@RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageLoginLogs(page, size));
    }

    @GetMapping("/feedback")
    @PreAuthorize("hasAuthority('feedback:manage')")
    public Result<PageResult<VisitorFeedback>> feedback(@RequestParam(required = false) Integer status,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageFeedback(status, page, size));
    }

    @PostMapping("/feedback/{id}/reply")
    @PreAuthorize("hasAuthority('feedback:manage')")
    public Result<VisitorFeedback> reply(@PathVariable Long id, @RequestParam String reply,
                                         @RequestParam(required = false) Long handlerId,
                                         @RequestParam(required = false) Integer status) {
        return Result.ok("回复已发送", service.replyFeedback(id, reply, handlerId, status));
    }

    @GetMapping("/messages")
    @PreAuthorize("hasAuthority('feedback:manage')")
    public Result<PageResult<SysMessage>> messages(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageMessages(page, size));
    }

    @PostMapping("/messages")
    @PreAuthorize("hasAuthority('feedback:manage')")
    public Result<SysMessage> sendMessage(@RequestBody ManageSystemService.MessageCommand command) {
        return Result.ok("消息已推送", service.sendMessage(command));
    }
}
