package com.guilin.tourism.domain.entity.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** 游客画像标签字典（数据库域：游客与画像域 / visitor_tag）。 */
@Data
@TableName("visitor_tag")
public class VisitorTag {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String tagCode;
    private String tagName;
    /** 1人群 2偏好 3消费 4地形 */
    private Integer tagGroup;
    private Integer tagWeight;
    private Integer status;
}
