package com.guilin.tourism.domain.entity.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 小程序用户收藏（数据库域：游客与画像域 / user_favorite）。 */
@Data
@TableName("user_favorite")
public class UserFavorite {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** 1景区 2商品 3路线 */
    private Integer bizType;
    private Long bizId;
    private String bizNo;
    private String bizName;
    private LocalDateTime createdAt;
}