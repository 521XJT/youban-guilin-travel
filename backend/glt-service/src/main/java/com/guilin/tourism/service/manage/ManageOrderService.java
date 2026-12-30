package com.guilin.tourism.service.manage;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.entity.trade.OrderItem;
import com.guilin.tourism.domain.entity.trade.PaymentRecord;
import com.guilin.tourism.domain.entity.trade.RefundRecord;
import com.guilin.tourism.domain.mapper.trade.BizOrderMapper;
import com.guilin.tourism.domain.mapper.trade.OrderItemMapper;
import com.guilin.tourism.domain.mapper.trade.PaymentRecordMapper;
import com.guilin.tourism.domain.mapper.trade.RefundRecordMapper;
import com.guilin.tourism.domain.row.DistributionRow;
import com.guilin.tourism.service.security.ChainPayloads;
import com.guilin.tourism.service.security.ChainRecordService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 订单交易管理服务：订单查询 / 退款审核 / 统计 / 报表导出 / 区块链篡改校验。
 * 对应「订单交易管理模块」。
 */
@Service
public class ManageOrderService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BizOrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final RefundRecordMapper refundMapper;
    private final PaymentRecordMapper paymentMapper;
    private final ChainRecordService chainRecordService;

    public ManageOrderService(BizOrderMapper orderMapper, OrderItemMapper orderItemMapper,
                              RefundRecordMapper refundMapper, PaymentRecordMapper paymentMapper,
                              ChainRecordService chainRecordService) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.refundMapper = refundMapper;
        this.paymentMapper = paymentMapper;
        this.chainRecordService = chainRecordService;
    }

    public record OrderQuery(Integer orderStatus, Integer payStatus, Integer refundStatus,
                             Boolean farmerOnly, String keyword) {
    }

    /** 订单统计：状态分布 + 金额汇总 */
    public record OrderStats(long total, long unpaid, long paid, long finished, long refunding,
                             BigDecimal totalAmount, BigDecimal commissionAmount,
                             BigDecimal farmerAmount, long farmerOrders) {
    }

    public PageResult<BizOrder> page(OrderQuery q, long current, long size) {
        Page<BizOrder> page = orderMapper.selectPage(new Page<>(current, size), buildWrapper(q));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 按订单号取单条订单 */
    public BizOrder order(String orderNo) {
        return getOrder(orderNo);
    }

    public List<OrderItem> items(String orderNo) {
        BizOrder order = getOrder(orderNo);
        return orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery()
                .eq(OrderItem::getOrderId, order.getId())
                .orderByAsc(OrderItem::getId));
    }

    public PaymentRecord payment(String orderNo) {
        BizOrder order = getOrder(orderNo);
        return paymentMapper.selectOne(Wrappers.<PaymentRecord>lambdaQuery()
                .eq(PaymentRecord::getOrderId, order.getId())
                .orderByDesc(PaymentRecord::getId).last("LIMIT 1"));
    }

    public List<RefundRecord> refunds(String orderNo) {
        BizOrder order = getOrder(orderNo);
        return refundMapper.selectList(Wrappers.<RefundRecord>lambdaQuery()
                .eq(RefundRecord::getOrderId, order.getId())
                .orderByDesc(RefundRecord::getId));
    }

    /** 商品销售额排行 */
    public List<DistributionRow> topProducts() {
        return orderMapper.topProducts();
    }

    /** 热门景区排行 */
    public List<DistributionRow> topSpots() {
        return orderMapper.topSpots();
    }

    public OrderStats stats() {
        return new OrderStats(
                count(null, null, null, null, "zzz-none"),
                count(0, null, null, null, "zzz-none"),
                count(1, 1, null, null, "zzz-none"),
                count(4, null, null, null, "zzz-none"),
                count(null, null, 1, null, "zzz-none"),
                nz(orderMapper.sumPaidTotal()),
                nz(orderMapper.sumCommissionTotal()),
                nz(orderMapper.sumFarmerAmount()),
                count(null, null, null, true, "zzz-none"));
    }

    /** 退款审核：同意则订单转已退款并记录时间，驳回则恢复 */
    @Transactional(rollbackFor = Exception.class)
    public RefundRecord auditRefund(String orderNo, boolean approved, String reason,
                                    Long operatorId, String operatorName) {
        BizOrder order = getOrder(orderNo);
        RefundRecord refund = refundMapper.selectOne(Wrappers.<RefundRecord>lambdaQuery()
                .eq(RefundRecord::getOrderId, order.getId())
                .orderByDesc(RefundRecord::getId).last("LIMIT 1"));
        if (refund == null) {
            throw new BizException(ResultCode.NOT_FOUND, "该订单没有退款申请");
        }
        RefundRecord update = new RefundRecord();
        update.setId(refund.getId());
        update.setAuditStatus(approved ? 1 : 2);
        update.setRefundStatus(approved ? 2 : 3);
        update.setRefundReason(reason == null ? refund.getRefundReason() : reason);
        if (approved) {
            update.setRefundTime(LocalDateTime.now());
        }
        refundMapper.updateById(update);

        BizOrder orderUpdate = new BizOrder();
        orderUpdate.setId(order.getId());
        orderUpdate.setRefundStatus(approved ? 2 : 0);
        if (approved) {
            orderUpdate.setPayStatus(2);
            orderUpdate.setOrderStatus(6);
            orderUpdate.setCancelReason("退款审核通过：" + (reason == null ? "" : reason));
        }
        orderUpdate.setUpdatedAt(LocalDateTime.now());
        orderMapper.updateById(orderUpdate);
        return refundMapper.selectById(refund.getId());
    }

    /** 区块链篡改校验：用当前订单数据重算哈希，与链上存证比对 */
    public ChainRecordService.TamperCheck verifyOrderChain(String orderNo) {
        BizOrder order = getOrder(orderNo);
        return chainRecordService.checkTamper(ChainRecordService.BIZ_ORDER, order.getOrderNo(),
                ChainPayloads.order(order), "订单");
    }

    /** 导出订单报表（CSV，带 BOM 便于 Excel 直接打开） */
    public String exportCsv(OrderQuery q) {
        List<BizOrder> list = orderMapper.selectList(buildWrapper(q));
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("订单号,类型,游客ID,实付金额,平台佣金,经营者实收,支付状态,订单状态,是否助农,下单时间\n");
        for (BizOrder o : list) {
            sb.append(csv(o.getOrderNo())).append(',')
              .append(orderTypeName(o.getOrderType())).append(',')
              .append(o.getUserId()).append(',')
              .append(o.getPayAmount()).append(',')
              .append(o.getCommissionAmount()).append(',')
              .append(o.getOwnerAmount()).append(',')
              .append(payStatusName(o.getPayStatus())).append(',')
              .append(orderStatusName(o.getOrderStatus())).append(',')
              .append(o.getHasFarmerItem() != null && o.getHasFarmerItem() == 1 ? "是" : "否").append(',')
              .append(o.getCreatedAt() == null ? "" : o.getCreatedAt().format(TS)).append('\n');
        }
        return sb.toString();
    }

    private LambdaQueryWrapper<BizOrder> buildWrapper(OrderQuery q) {
        OrderQuery query = q == null ? new OrderQuery(null, null, null, null, null) : q;
        boolean farmer = Boolean.TRUE.equals(query.farmerOnly());
        return Wrappers.<BizOrder>lambdaQuery()
                .eq(query.orderStatus() != null, BizOrder::getOrderStatus, query.orderStatus())
                .eq(query.payStatus() != null, BizOrder::getPayStatus, query.payStatus())
                .eq(query.refundStatus() != null, BizOrder::getRefundStatus, query.refundStatus())
                .eq(farmer, BizOrder::getHasFarmerItem, 1)
                .and(query.keyword() != null && !query.keyword().isBlank() && !"zzz-none".equals(query.keyword()),
                        w -> w.like(BizOrder::getOrderNo, query.keyword())
                                .or().like(BizOrder::getContactName, query.keyword())
                                .or().like(BizOrder::getContactPhone, query.keyword()))
                .orderByDesc(BizOrder::getId);
    }

    /** 统计专用：不能带 ORDER BY，否则 H2/严格模式下 COUNT 会报错 */
    private long count(Integer orderStatus, Integer payStatus, Integer refundStatus,
                       Boolean farmerOnly, String ignored) {
        OrderQuery q = new OrderQuery(orderStatus, payStatus, refundStatus, farmerOnly, ignored);
        boolean farmer = Boolean.TRUE.equals(q.farmerOnly());
        Long n = orderMapper.selectCount(Wrappers.<BizOrder>lambdaQuery()
                .eq(q.orderStatus() != null, BizOrder::getOrderStatus, q.orderStatus())
                .eq(q.payStatus() != null, BizOrder::getPayStatus, q.payStatus())
                .eq(q.refundStatus() != null, BizOrder::getRefundStatus, q.refundStatus())
                .eq(farmer, BizOrder::getHasFarmerItem, 1));
        return n == null ? 0 : n;
    }

    private BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private BizOrder getOrder(String orderNo) {
        BizOrder order = orderMapper.selectOne(Wrappers.<BizOrder>lambdaQuery()
                .eq(BizOrder::getOrderNo, orderNo).last("LIMIT 1"));
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND, "订单不存在");
        }
        return order;
    }

    private String csv(String v) {
        if (v == null) {
            return "";
        }
        return v.contains(",") ? "\"" + v + "\"" : v;
    }

    public static String orderTypeName(Integer t) {
        if (t == null) {
            return "其他";
        }
        return switch (t) {
            case 1 -> "景区门票";
            case 2 -> "民宿住宿";
            case 3 -> "餐饮";
            case 4 -> "乡村体验";
            case 5 -> "农特产品";
            default -> "游玩项目";
        };
    }

    public static String payStatusName(Integer s) {
        if (s == null) {
            return "未知";
        }
        return switch (s) {
            case 0 -> "待支付";
            case 1 -> "已支付";
            case 2 -> "已退款";
            default -> "部分退款";
        };
    }

    public static String orderStatusName(Integer s) {
        if (s == null) {
            return "未知";
        }
        return switch (s) {
            case 0 -> "待付款";
            case 1 -> "待接单";
            case 2 -> "待出行";
            case 3 -> "服务中";
            case 4 -> "已完成";
            case 5 -> "已取消";
            default -> "已退款";
        };
    }
}