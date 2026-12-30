package com.guilin.tourism.domain.entity.content;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 景点地形与体力属性（数据库域：景区与内容域 / attraction_terrain）。
 * 是遗传算法「喀斯特地形约束」的数据来源。
 */
@Data
@TableName("attraction_terrain")
public class AttractionTerrain {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long attractionId;
    /** 累计爬升（米） */
    private Integer climbHeight;
    private Integer stepCount;
    /** 步行距离（公里） */
    private BigDecimal walkDistance;
    /** 1平缓 2一般 3较陡 4陡峭 */
    private Integer slopeLevel;
    /** 体力强度 1-5 */
    private Integer difficulty;
    private Integer hasRamp;
    private Integer wheelchairOk;
    private Integer elderFriendly;
    private Integer childFriendly;
    /** 通信信号 1弱 2一般 3良好 */
    private Integer signalLevel;
    private String remark;
}
