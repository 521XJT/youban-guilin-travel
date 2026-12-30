package com.guilin.tourism.domain.entity.route;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 遗传算法求解任务（数据库域：路线与算法域 / algo_task）。
 * 记录种群规模、迭代代数、最优适应度与云函数耗时，便于算法调参与问题追溯。
 */
@Data
@TableName("algo_task")
public class AlgoTask {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String taskNo;
    private Long userId;
    private Long routeId;
    /** 1路线规划 2行程重算 3客流预测 */
    private Integer taskType;
    private String inputParams;
    private String constraints;
    private Integer populationSize;
    private Integer maxGeneration;
    private Integer actualGeneration;
    private BigDecimal bestFitness;
    private Integer resultCount;
    private Integer costMs;
    /** 1云函数弹性计算 2本地服务实例 */
    private Integer engine;
    /** 0排队中 1求解中 2成功 3失败 */
    private Integer status;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;
}
