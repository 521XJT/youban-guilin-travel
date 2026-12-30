package com.guilin.tourism.service.security;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.common.util.HashUtils;
import com.guilin.tourism.domain.entity.security.BlockchainRecord;
import com.guilin.tourism.domain.mapper.security.BlockchainRecordMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 区块链存证服务（安全与存证域）。
 *
 * <p>设计要点：<b>不对全部数据上链</b>，只对订单交易、游客身份、农户资质、结算批次、
 * 路线版权这几类关键数据做哈希存证；上链内容只有哈希摘要与概要文字，
 * 明文仍留在业务库并加密存储，兼顾不可篡改与隐私保护。</p>
 *
 * <p>哈希载荷由 {@link ChainPayloads} 规范化生成，保证「用当前数据库数据能重新算出同一个哈希」，
 * 这样管理端才能做篡改校验。</p>
 */
@Service
public class ChainRecordService {

    /** 1订单交易 2游客身份 3农户资质 4结算批次 5路线版权 6操作审计 */
    public static final int BIZ_ORDER = 1;
    public static final int BIZ_VISITOR = 2;
    public static final int BIZ_FARMER = 3;
    public static final int BIZ_SETTLEMENT = 4;
    public static final int BIZ_ROUTE = 5;
    public static final int BIZ_AUDIT = 6;

    private final BlockchainRecordMapper chainMapper;

    public ChainRecordService(BlockchainRecordMapper chainMapper) {
        this.chainMapper = chainMapper;
    }

    /** 校验结果 */
    public record VerifyResult(String recordNo, boolean valid, String dataHash,
                               String chainTip, String message) {
    }

    /** 篡改校验结果（订单维度） */
    public record TamperCheck(String bizNo, boolean chained, boolean dataMatched, boolean chainLinked,
                              String storedHash, String recomputedHash, String message) {
    }

    /**
     * 写入一条存证。payload 必须是 {@link ChainPayloads} 生成的规范化字符串。
     */
    @Transactional(rollbackFor = Exception.class)
    public BlockchainRecord record(int bizType, Long bizId, String bizNo, String payload, String summary) {
        BlockchainRecord latest = chainMapper.selectLatest();
        String prevHash = latest == null || latest.getDataHash() == null
                ? HashUtils.GENESIS_HASH : latest.getDataHash();
        Long maxHeight = chainMapper.selectMaxBlockHeight();

        String dataHash = ChainPayloads.hashOf(bizType, bizNo, payload);
        long blockHeight = (maxHeight == null ? 4286000L : maxHeight) + 1;
        String recordNo = BizNoGenerator.nextChainNo();

        BlockchainRecord record = new BlockchainRecord();
        record.setRecordNo(recordNo);
        record.setBizType(bizType);
        record.setBizId(bizId);
        record.setBizNo(bizNo);
        record.setDataSummary(summary);
        record.setDataHash(dataHash);
        record.setPrevHash(prevHash);
        record.setBlockHeight(blockHeight);
        record.setTxHash(ChainPayloads.txHashOf(recordNo, dataHash));
        record.setChainStatus(1);
        record.setConfirmTime(LocalDateTime.now());
        record.setCostMs(600 + (int) (Math.random() * 400));
        record.setCreatedAt(LocalDateTime.now());
        chainMapper.insert(record);
        return record;
    }

    /** 校验单条存证：交易哈希 + 链式前驱哈希 */
    public VerifyResult verify(String recordNo) {
        BlockchainRecord record = getByRecordNo(recordNo);
        BlockchainRecord prev = chainMapper.selectOne(Wrappers.<BlockchainRecord>lambdaQuery()
                .lt(BlockchainRecord::getId, record.getId())
                .orderByDesc(BlockchainRecord::getId)
                .last("LIMIT 1"));
        String expectedPrev = prev == null ? HashUtils.GENESIS_HASH : prev.getDataHash();
        boolean chainValid = expectedPrev.equals(record.getPrevHash());
        boolean txValid = record.getTxHash() != null
                && record.getTxHash().equals(ChainPayloads.txHashOf(record.getRecordNo(), record.getDataHash()));
        boolean valid = chainValid && txValid;
        return new VerifyResult(recordNo, valid, HashUtils.shorten(record.getDataHash()),
                record.getBlockHeight() == null ? "-" : "#" + record.getBlockHeight(),
                valid ? "存证校验通过，链式哈希一致" : "存证校验失败，记录可能被篡改");
    }

    /**
     * 篡改校验：用当前业务数据重新计算哈希，与链上存证比对。
     * 这是「订单数据有没有被改动」的判定依据。
     */
    public TamperCheck checkTamper(int bizType, String bizNo, String payload, String summaryLabel) {
        BlockchainRecord record = findLatestByBiz(bizType, bizNo);
        if (record == null) {
            return new TamperCheck(bizNo, false, false, false, null, null,
                    "该" + summaryLabel + "尚未存证，无法校验");
        }
        String recomputed = ChainPayloads.hashOf(bizType, bizNo, payload);
        boolean dataMatched = recomputed.equals(record.getDataHash());
        BlockchainRecord prev = chainMapper.selectOne(Wrappers.<BlockchainRecord>lambdaQuery()
                .lt(BlockchainRecord::getId, record.getId())
                .orderByDesc(BlockchainRecord::getId)
                .last("LIMIT 1"));
        String expectedPrev = prev == null ? HashUtils.GENESIS_HASH : prev.getDataHash();
        boolean chainLinked = expectedPrev.equals(record.getPrevHash());
        String message;
        if (dataMatched && chainLinked) {
            message = "校验通过：业务数据与链上哈希一致，未被篡改";
        } else if (!dataMatched) {
            message = "校验失败：业务数据与链上哈希不一致，数据可能已被篡改";
        } else {
            message = "校验失败：链式前驱哈希不匹配";
        }
        return new TamperCheck(bizNo, true, dataMatched, chainLinked,
                HashUtils.shorten(record.getDataHash()), HashUtils.shorten(recomputed), message);
    }

    /** 按业务对象找最近一条存证 */
    public BlockchainRecord findLatestByBiz(int bizType, String bizNo) {
        return chainMapper.selectOne(Wrappers.<BlockchainRecord>lambdaQuery()
                .eq(BlockchainRecord::getBizType, bizType)
                .eq(BlockchainRecord::getBizNo, bizNo)
                .orderByDesc(BlockchainRecord::getId)
                .last("LIMIT 1"));
    }

    public PageResult<BlockchainRecord> page(Integer bizType, long current, long size) {
        Page<BlockchainRecord> page = chainMapper.selectPage(new Page<>(current, size),
                Wrappers.<BlockchainRecord>lambdaQuery()
                        .eq(bizType != null, BlockchainRecord::getBizType, bizType)
                        .orderByDesc(BlockchainRecord::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    public List<BlockchainRecord> latest(int limit) {
        return chainMapper.selectList(Wrappers.<BlockchainRecord>lambdaQuery()
                .orderByDesc(BlockchainRecord::getId)
                .last("LIMIT " + Math.max(1, Math.min(50, limit))));
    }

    public long countAll() {
        Long n = chainMapper.selectCount(Wrappers.<BlockchainRecord>lambdaQuery());
        return n == null ? 0 : n;
    }

    private BlockchainRecord getByRecordNo(String recordNo) {
        BlockchainRecord record = chainMapper.selectOne(Wrappers.<BlockchainRecord>lambdaQuery()
                .eq(BlockchainRecord::getRecordNo, recordNo).last("LIMIT 1"));
        if (record == null) {
            throw new BizException(ResultCode.NOT_FOUND, "存证记录不存在");
        }
        return record;
    }
}