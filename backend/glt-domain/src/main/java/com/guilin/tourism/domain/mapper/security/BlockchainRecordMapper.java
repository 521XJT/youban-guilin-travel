package com.guilin.tourism.domain.mapper.security;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.security.BlockchainRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 区块链存证 Mapper（安全与存证域）。 */
@Mapper
public interface BlockchainRecordMapper extends BaseMapper<BlockchainRecord> {

    /** 取链上最后一条存证，用于拼接 prev_hash */
    @Select("SELECT * FROM blockchain_record ORDER BY id DESC LIMIT 1")
    BlockchainRecord selectLatest();

    /** 当前最大区块高度 */
    @Select("SELECT COALESCE(MAX(block_height), 4286000) FROM blockchain_record")
    Long selectMaxBlockHeight();
}
