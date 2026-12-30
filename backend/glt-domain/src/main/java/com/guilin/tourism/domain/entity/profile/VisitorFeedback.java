package com.guilin.tourism.domain.entity.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 小程序用户反馈与投诉（数据库域：游客与画像域 / visitor_feedback）。 */
@Data
@TableName("visitor_feedback")
public class VisitorFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String contact;
    /** 1投诉 2建议 3故障 4咨询 */
    private Integer fbType;
    private String content;
    private String images;
    private Long spotId;
    /** 0待处理 1处理中 2已回复 3已关闭 */
    private Integer status;
    private String reply;
    private Long handlerId;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;
}