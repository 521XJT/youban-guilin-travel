package com.guilin.tourism.common.security;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 登录用户上下文。
 *
 * <p>作为 Spring Security 的认证主体存放，业务层与接口层用它拿当前登录人信息：
 * 角色、权限编码，以及最关键的<b>数据范围</b>（能看全平台，还是只看本景区 / 本店铺）。</p>
 */
public class LoginUser implements Serializable {

    private Long userId;
    private String username;
    private String nickname;
    /** 1游客 2平台管理员 3景区管理员 4商户 5农户 */
    private Integer userType;
    private String roleCode;
    private String roleName;
    /** 1全平台 2本景区 3本店铺 4仅本人 */
    private Integer dataScope;
    /** dataScope=2 时绑定的景区 */
    private Long spotId;
    private String spotName;
    /** dataScope=3 时绑定的商户 / 农户 ID */
    private Long ownerId;
    private List<String> permissions = new ArrayList<>();

    public boolean isPlatformAdmin() {
        return dataScope != null && dataScope == 1;
    }

    public boolean isSpotAdmin() {
        return dataScope != null && dataScope == 2 && spotId != null;
    }

    public boolean isOwnerAccount() {
        return dataScope != null && dataScope == 3;
    }

    public boolean hasPermission(String permCode) {
        return permissions != null && permissions.contains(permCode);
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public Integer getUserType() {
        return userType;
    }

    public void setUserType(Integer userType) {
        this.userType = userType;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public String getRoleName() {
        return roleName;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public Integer getDataScope() {
        return dataScope;
    }

    public void setDataScope(Integer dataScope) {
        this.dataScope = dataScope;
    }

    public Long getSpotId() {
        return spotId;
    }

    public void setSpotId(Long spotId) {
        this.spotId = spotId;
    }

    public String getSpotName() {
        return spotName;
    }

    public void setSpotName(String spotName) {
        this.spotName = spotName;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }

    public List<String> getPermissions() {
        return permissions;
    }

    public void setPermissions(List<String> permissions) {
        this.permissions = permissions == null ? new ArrayList<>() : permissions;
    }
}