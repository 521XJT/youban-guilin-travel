package com.guilin.tourism.domain.entity.content;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 乡村旅游资源点位（数据库域：景区与内容域 / rural_resource）。 */
@Data
@TableName("rural_resource")
public class RuralResource {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String resourceCode;
    private String resourceName;
    private Long spotId;
    private String county;
    private String town;
    private String village;
    /** 1农事体验 2非遗手作 3乡村民宿 4采摘园 5农产品基地 */
    private Integer resourceType;
    private Long hostFarmerId;
    private Integer farmerCount;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private BigDecimal priceFrom;
    private String intro;
    private String bestSeason;
    private Integer status;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer isDeleted;
}
