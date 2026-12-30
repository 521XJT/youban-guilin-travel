package com.guilin.tourism.domain.entity.content;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 景区分区，客流热力图的网格单元（数据库域：景区与内容域 / spot_zone）。
 */
@Data
@TableName("spot_zone")
public class SpotZone {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spotId;
    private String zoneCode;
    private String zoneName;
    /** 1入园口 2核心游览区 3水域河岸 4外围配套区 */
    private Integer zoneType;
    private Integer capacity;
    private BigDecimal longitude;
    private BigDecimal latitude;
    /** 热力图行号 */
    private Integer heatRow;
    /** 热力图列号 */
    private Integer heatCol;
    private Integer sortNo;
    private Integer status;
}
