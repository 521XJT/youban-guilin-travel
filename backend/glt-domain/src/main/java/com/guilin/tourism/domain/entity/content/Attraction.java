package com.guilin.tourism.domain.entity.content;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 景点 / 点位信息（数据库域：景区与内容域 / attraction）。
 */
@Data
@TableName("attraction")
public class Attraction {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String attrCode;
    private String attrName;
    private Long spotId;
    private Long zoneId;
    /** 1自然景观 2人文古迹 3体验项目 4餐饮 5住宿 6观景机位 */
    private Integer attrType;
    private String regionName;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private BigDecimal ticketPrice;
    /** 建议游览时长（分钟） */
    private Integer suggestMinutes;
    private LocalTime openTime;
    private LocalTime closeTime;
    private String bestTimeDesc;
    private String intro;
    /** 标签 JSON 字符串 */
    private String tags;
    private Integer status;
    @TableLogic
    private Integer isDeleted;
}
