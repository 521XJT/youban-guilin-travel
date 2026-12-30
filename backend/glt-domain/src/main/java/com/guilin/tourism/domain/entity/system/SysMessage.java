package com.guilin.tourism.domain.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 小程序消息推送记录（数据库域：用户与权限域 / sys_message）。 */
@Data
@TableName("sys_message")
public class SysMessage {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String content;
    /** 1景区限流 2助农上新 3系统通知 4订单提醒 */
    private Integer msgType;
    /** 1全部游客 2指定景区游客 3指定用户 */
    private Integer targetType;
    private Long targetId;
    private Long senderId;
    private String senderName;
    private Integer sentCount;
    private Integer status;
    private LocalDateTime sentAt;
    private LocalDateTime createdAt;
}