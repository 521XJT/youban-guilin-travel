package com.guilin.tourism.domain.entity.content;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 旅游资讯内容（数据库域：景区与内容域 / content_article）。 */
@Data
@TableName("content_article")
public class ContentArticle {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    /** 1景区公告 2客流提示 3乡村文旅 4出行提示 5活动推广 */
    private Integer category;
    private Long spotId;
    private Long coverMediaId;
    private String summary;
    private String content;
    private Long authorId;
    /** 0草稿 1已发布 2已下架 */
    private Integer publishStatus;
    private Integer isTop;
    private LocalDateTime publishedAt;
    private Integer viewCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer isDeleted;
}
