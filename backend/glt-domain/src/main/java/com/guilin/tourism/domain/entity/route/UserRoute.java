package com.guilin.tourism.domain.entity.route;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户个性化路线方案（数据库域：路线与算法域 / user_route）。
 */
@Data
@TableName("user_route")
public class UserRoute {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String routeNo;
    private Long userId;
    private String routeName;
    /** 1普通游客 2摄影爱好者 3亲子家庭 4老年游客 5徒步爱好者 */
    private Integer personaType;
    private String personaTags;
    private LocalDate travelDate;
    private BigDecimal dayCount;
    private BigDecimal budgetAmount;
    /** 1轻松 2适中 3较强 */
    private Integer powerLevel;
    /** 1高效优选 2慢游人文 3错峰小众 */
    private Integer strategyType;
    private BigDecimal totalHours;
    private BigDecimal totalCost;
    private BigDecimal totalWalkKm;
    private Integer totalClimbM;
    private Integer crowdLevel;
    private BigDecimal matchScore;
    private Long algoTaskId;
    /** 1生成中 2已生成 3已保存 4已出行 5已过期 */
    private Integer planStatus;
    private Integer isSaved;
    private Integer isShared;
    private String shareCode;
    /** 来源 1用户生成 2官方推荐线路 */
    private Integer source;
    /** 是否推荐到小程序首页 */
    private Integer isRecommended;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer isDeleted;
}
