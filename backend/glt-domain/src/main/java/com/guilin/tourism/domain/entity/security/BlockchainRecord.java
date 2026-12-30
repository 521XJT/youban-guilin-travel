package com.guilin.tourism.domain.entity.security;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 区块链存证记录（数据库域：安全与存证域 / blockchain_record）。
 * 只存业务数据的哈希摘要，不存明文，前一条哈希形成链式校验。
 */
@Data
@TableName("blockchain_record")
public class BlockchainRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String recordNo;
    /** 1订单交易 2游客身份 3农户资质 4结算批次 5路线版权 6操作审计 */
    private Integer bizType;
    private Long bizId;
    private String bizNo;
    private String dataSummary;
    private String dataHash;
    private String prevHash;
    private Long blockHeight;
    private String txHash;
    /** 0待上链 1已上链 2失败 */
    private Integer chainStatus;
    private LocalDateTime confirmTime;
    private Integer costMs;
    private LocalDateTime createdAt;
}
