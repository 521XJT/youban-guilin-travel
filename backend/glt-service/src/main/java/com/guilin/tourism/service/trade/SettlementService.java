package com.guilin.tourism.service.trade;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.trade.OrderItem;
import com.guilin.tourism.domain.entity.trade.SettlementBatch;
import com.guilin.tourism.domain.entity.trade.SettlementDetail;
import com.guilin.tourism.domain.mapper.trade.OrderItemMapper;
import com.guilin.tourism.domain.mapper.trade.SettlementBatchMapper;
import com.guilin.tourism.domain.mapper.trade.SettlementDetailMapper;
import com.guilin.tourism.domain.row.OwnerSettlementRow;
import com.guilin.tourism.service.security.ChainPayloads;
import com.guilin.tourism.service.security.ChainRecordService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 分成结算服务（交易与结算域）。
 *
 * <p>按结算周期把已支付订单明细聚合到经营主体，生成结算批次与明细；
 * 农户批次同时写入区块链存证，保证助农分成可追溯、不可篡改。</p>
 */
@Service
public class SettlementService {

    private final OrderItemMapper orderItemMapper;
    private final SettlementBatchMapper batchMapper;
    private final SettlementDetailMapper detailMapper;
    private final ChainRecordService chainRecordService;

    public SettlementService(OrderItemMapper orderItemMapper, SettlementBatchMapper batchMapper,
                             SettlementDetailMapper detailMapper, ChainRecordService chainRecordService) {
        this.orderItemMapper = orderItemMapper;
        this.batchMapper = batchMapper;
        this.detailMapper = detailMapper;
        this.chainRecordService = chainRecordService;
    }

    public record GenerateResult(LocalDate periodStart, LocalDate periodEnd,
                                 int batchCount, java.math.BigDecimal totalSettleAmount,
                                 List<String> batchNos) {
    }

    /**
     * 生成结算批次。重复调用会跳过已存在同周期的批次，保证幂等。
     */
    @Transactional(rollbackFor = Exception.class)
    public GenerateResult generate(LocalDate periodStart, LocalDate periodEnd, Long operatorId) {
        LocalDate start = periodStart == null ? LocalDate.now().minusDays(7) : periodStart;
        LocalDate end = periodEnd == null ? LocalDate.now().minusDays(1) : periodEnd;
        if (end.isBefore(start)) {
            throw new BizException(ResultCode.PARAM_ERROR, "结算周期的结束日期不能早于开始日期");
        }
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.plusDays(1).atStartOfDay();

        List<OwnerSettlementRow> rows = orderItemMapper.selectOwnerSettlement(from, to);
        List<String> batchNos = new ArrayList<>();
        java.math.BigDecimal totalSettle = java.math.BigDecimal.ZERO;

        for (OwnerSettlementRow row : rows) {
            Long exists = batchMapper.selectCount(Wrappers.<SettlementBatch>lambdaQuery()
                    .eq(SettlementBatch::getOwnerType, row.getOwnerType())
                    .eq(SettlementBatch::getOwnerId, row.getOwnerId())
                    .eq(SettlementBatch::getPeriodStart, start)
                    .eq(SettlementBatch::getPeriodEnd, end));
            if (exists != null && exists > 0) {
                continue;
            }
            SettlementBatch batch = new SettlementBatch();
            batch.setBatchNo(BizNoGenerator.next("ST"));
            batch.setOwnerType(row.getOwnerType());
            batch.setOwnerId(row.getOwnerId());
            batch.setOwnerName(row.getOwnerName());
            batch.setPeriodStart(start);
            batch.setPeriodEnd(end);
            batch.setOrderCount(row.getOrderCount());
            batch.setTotalAmount(row.getTotalAmount());
            batch.setCommissionAmount(row.getCommissionAmount());
            batch.setSettleAmount(row.getSettleAmount());
            batch.setSettleStatus(0);
            batch.setOperatorId(operatorId);
            batch.setCreatedAt(LocalDateTime.now());
            batch.setUpdatedAt(LocalDateTime.now());
            batchMapper.insert(batch);

            for (OrderItem item : orderItemMapper.selectPaidItemsByOwner(
                    row.getOwnerType(), row.getOwnerId(), from, to)) {
                SettlementDetail detail = new SettlementDetail();
                detail.setBatchId(batch.getId());
                detail.setOrderId(item.getOrderId());
                detail.setOrderNo(item.getOrderNo());
                detail.setOrderItemId(item.getId());
                detail.setBizType(bizTypeOf(item.getOwnerType()));
                detail.setOrderAmount(item.getAmount());
                detail.setCommissionRate(item.getCommissionRate());
                detail.setCommissionAmount(item.getCommissionAmount());
                detail.setSettleAmount(item.getOwnerAmount());
                detail.setCreatedAt(LocalDateTime.now());
                detailMapper.insert(detail);
            }

            // 农户结算批次上链存证，保证助农分成可追溯
            if (row.getOwnerType() != null && row.getOwnerType() == 2) {
                var chain = chainRecordService.record(ChainRecordService.BIZ_SETTLEMENT,
                        batch.getId(), batch.getBatchNo(),
                        ChainPayloads.settlement(batch),
                        "分成结算存证 · " + row.getOwnerName() + " · ¥" + row.getSettleAmount());
                SettlementBatch update = new SettlementBatch();
                update.setId(batch.getId());
                update.setChainRecordId(chain.getId());
                batchMapper.updateById(update);
            }
            batchNos.add(batch.getBatchNo());
            totalSettle = totalSettle.add(row.getSettleAmount());
        }
        return new GenerateResult(start, end, batchNos.size(), totalSettle, batchNos);
    }

    public PageResult<SettlementBatch> pageBatches(Integer ownerType, long current, long size) {
        Page<SettlementBatch> page = batchMapper.selectPage(new Page<>(current, size),
                Wrappers.<SettlementBatch>lambdaQuery()
                        .eq(ownerType != null, SettlementBatch::getOwnerType, ownerType)
                        .orderByDesc(SettlementBatch::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    public List<SettlementDetail> batchDetails(String batchNo) {
        SettlementBatch batch = batchMapper.selectOne(Wrappers.<SettlementBatch>lambdaQuery()
                .eq(SettlementBatch::getBatchNo, batchNo).last("LIMIT 1"));
        if (batch == null) {
            throw new BizException(ResultCode.NOT_FOUND, "结算批次不存在");
        }
        return detailMapper.selectList(Wrappers.<SettlementDetail>lambdaQuery()
                .eq(SettlementDetail::getBatchId, batch.getId())
                .orderByAsc(SettlementDetail::getId));
    }

    private int bizTypeOf(Integer ownerType) {
        return ownerType != null && ownerType == 2 ? 2 : 1;
    }
}
