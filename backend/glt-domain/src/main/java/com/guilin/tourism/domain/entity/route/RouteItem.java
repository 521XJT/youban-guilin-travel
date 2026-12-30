package com.guilin.tourism.domain.entity.route;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 路线行程节点（数据库域：路线与算法域 / route_item）。
 */
@Data
@TableName("route_item")
public class RouteItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long routeId;
    private Integer seqNo;
    /** 1景点 2餐饮 3住宿 4交通 5乡村体验 6购物 */
    private Integer itemType;
    private Long attractionId;
    private String itemName;
    private LocalTime startTime;
    private LocalTime endTime;
    private Integer stayMinutes;
    private BigDecimal costAmount;
    private BigDecimal walkDistance;
    private Integer climbHeight;
    /** 1步行 2接驳车 3竹筏游船 4骑行 5自驾 */
    private Integer transportMode;
    private Integer crowdLevel;
    private String tipText;
}
