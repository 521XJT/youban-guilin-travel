package com.guilin.tourism.domain.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** 权限点（数据库域：用户与权限域 / sys_permission）。 */
@Data
@TableName("sys_permission")
public class SysPermission {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String permCode;
    private String permName;
    private String module;
    /** 1菜单 2按钮 3接口 */
    private Integer permType;
    private Long parentId;
    private Integer sortNo;
    private Integer status;
}