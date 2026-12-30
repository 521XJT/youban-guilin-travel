package com.guilin.tourism.service.trade;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.merchant.Farmer;
import com.guilin.tourism.domain.entity.merchant.Merchant;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.merchant.ProductSku;
import com.guilin.tourism.domain.entity.merchant.Shop;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.entity.trade.OrderItem;
import com.guilin.tourism.domain.entity.trade.PaymentRecord;
import com.guilin.tourism.domain.entity.trade.RefundRecord;
import com.guilin.tourism.domain.mapper.merchant.FarmerMapper;
import com.guilin.tourism.domain.mapper.merchant.MerchantMapper;
import com.guilin.tourism.domain.mapper.merchant.ProductMapper;
import com.guilin.tourism.domain.mapper.merchant.ProductSkuMapper;
import com.guilin.tourism.domain.mapper.merchant.ShopMapper;
import com.guilin.tourism.domain.mapper.trade.BizOrderMapper;
import com.guilin.tourism.domain.mapper.trade.OrderItemMapper;
import com.guilin.tourism.domain.mapper.trade.PaymentRecordMapper;
import com.guilin.tourism.domain.mapper.trade.RefundRecordMapper;
import com.guilin.tourism.domain.row.ProductCardRow;
import com.guilin.tourism.service.security.ChainPayloads;
import com.guilin.tourism.service.security.ChainRecordService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 交易服务（交易与结算域）—— 助农与预订链路的编排。
 *
 * <p>下单时按「店铺 → 经营主体（商户 / 农户）」确定履约方与分成费率，
 * 订单明细按履约方拆分；支付成功后扣减库存、累加销量，并写入区块链存证。</p>
 */
@Service
public class TradeService {

    private static final long DEFAULT_USER_ID = 1L;

    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final ShopMapper shopMapper;
    private final MerchantMapper merchantMapper;
    private final FarmerMapper farmerMapper;
    private final BizOrderMapper bizOrderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final ChainRecordService chainRecordService;

    public TradeService(ProductMapper productMapper, ProductSkuMapper productSkuMapper,
                        ShopMapper shopMapper, MerchantMapper merchantMapper, FarmerMapper farmerMapper,
                        BizOrderMapper bizOrderMapper, OrderItemMapper orderItemMapper,
                        PaymentRecordMapper paymentRecordMapper, RefundRecordMapper refundRecordMapper,
                        ChainRecordService chainRecordService) {
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.shopMapper = shopMapper;
        this.merchantMapper = merchantMapper;
        this.farmerMapper = farmerMapper;
        this.bizOrderMapper = bizOrderMapper;
        this.orderItemMapper = orderItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.chainRecordService = chainRecordService;
    }

    public record OrderCreateCommand(Long userId, Long productId, Long skuId, Integer quantity,
                                     LocalDate useDate, String contactName, String contactPhone,
                                     Integer visitorCount, String remark) {
    }

    /** 订单详情视图：主表 + 明细 + 支付记录 */
    public record OrderView(BizOrder order, List<OrderItem> items, PaymentRecord payment) {
    }

    /** 商品列表（小程序端） */
    public List<ProductCardRow> listProducts(Integer productType, Long spotId, Integer farmerDirect) {
        return productMapper.selectProductCards(productType, spotId, farmerDirect);
    }

    /** 商品详情 */
    public ProductCardRow getProduct(Long productId) {
        List<ProductCardRow> rows = productMapper.selectProductCards(null, null, null);
        return rows.stream().filter(r -> r.getId().equals(productId)).findFirst()
                .orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "商品不存在或已下架"));
    }

    /**
     * 下单：生成订单与明细，拆出履约方与分成，并写入交易存证。
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderView createOrder(OrderCreateCommand command) {
        if (command == null || command.productId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "缺少商品 ID");
        }
        long userId = command.userId() == null ? DEFAULT_USER_ID : command.userId();
        int quantity = command.quantity() == null || command.quantity() < 1 ? 1 : command.quantity();

        Product product = productMapper.selectById(command.productId());
        if (product == null || product.getStatus() == null || product.getStatus() == 0) {
            throw new BizException(ResultCode.NOT_FOUND, "商品不存在或已下架");
        }
        if (product.getStock() != null && product.getStock() < quantity) {
            throw new BizException(ResultCode.PARAM_ERROR,
                    "库存不足，当前仅剩 " + product.getStock() + " 件");
        }
        Shop shop = shopMapper.selectById(product.getShopId());
        if (shop == null) {
            throw new BizException(ResultCode.NOT_FOUND, "店铺不存在");
        }

        // 履约方：农户直供商品归农户，其余归商户
        boolean farmerShop = shop.getOwnerType() != null && shop.getOwnerType() == 2;
        Long ownerId = farmerShop ? shop.getFarmerId() : shop.getMerchantId();
        String ownerName = farmerShop ? farmerName(shop.getFarmerId()) : merchantName(shop.getMerchantId());

        BigDecimal unitPrice = product.getPrice();
        String specName = null;
        if (command.skuId() != null) {
            ProductSku sku = productSkuMapper.selectById(command.skuId());
            if (sku != null) {
                unitPrice = sku.getPrice();
                specName = sku.getSpecName();
            }
        }
        BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal commissionRate = shop.getCommissionRate() == null
                ? BigDecimal.TEN : shop.getCommissionRate();
        BigDecimal commission = amount.multiply(commissionRate)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal ownerAmount = amount.subtract(commission);
        boolean farmerDirect = product.getIsFarmerDirect() != null && product.getIsFarmerDirect() == 1;

        BizOrder order = new BizOrder();
        order.setOrderNo(BizNoGenerator.nextOrderNo());
        order.setUserId(userId);
        order.setOrderType(toOrderType(product.getProductType()));
        order.setSpotId(shop.getSpotId());
        order.setTotalAmount(amount);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setPayAmount(amount);
        order.setCommissionAmount(commission);
        order.setOwnerAmount(ownerAmount);
        order.setHasFarmerItem(farmerDirect ? 1 : 0);
        order.setPayStatus(0);
        order.setOrderStatus(0);
        order.setRefundStatus(0);
        order.setChannel(1);
        order.setContactName(command.contactName());
        order.setContactPhone(command.contactPhone());
        order.setTravelDate(command.useDate());
        order.setVisitorCount(command.visitorCount() == null ? quantity : command.visitorCount());
        order.setRemark(command.remark());
        order.setCreatedAt(LocalDateTime.now());
        order.setUpdatedAt(LocalDateTime.now());
        bizOrderMapper.insert(order);

        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setOrderNo(order.getOrderNo());
        item.setProductId(product.getId());
        item.setSkuId(command.skuId());
        item.setShopId(shop.getId());
        item.setOwnerType(shop.getOwnerType());
        item.setOwnerId(ownerId);
        item.setOwnerName(ownerName);
        item.setProductName(product.getProductName());
        item.setSpecName(specName);
        item.setUnitPrice(unitPrice);
        item.setQuantity(quantity);
        item.setAmount(amount);
        item.setCommissionRate(commissionRate);
        item.setCommissionAmount(commission);
        item.setOwnerAmount(ownerAmount);
        item.setUseDate(command.useDate());
        item.setUseStatus(1);
        item.setCreatedAt(LocalDateTime.now());
        orderItemMapper.insert(item);

        // 关键交易数据上链存证（只存哈希与概要）
        var chain = chainRecordService.record(ChainRecordService.BIZ_ORDER, order.getId(), order.getOrderNo(),
                ChainPayloads.order(order),
                (farmerDirect ? "助农交易存证 · " : "订单交易存证 · ")
                        + product.getProductName() + " × " + quantity + " · ¥" + amount);
        BizOrder chainUpdate = new BizOrder();
        chainUpdate.setId(order.getId());
        chainUpdate.setChainRecordId(chain.getId());
        bizOrderMapper.updateById(chainUpdate);
        order.setChainRecordId(chain.getId());

        return new OrderView(order, List.of(item), null);
    }

    /**
     * 支付回调（本地演示为直接调用）。真实环境应由微信支付异步通知触发。
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderView pay(String orderNo) {
        BizOrder order = getOrder(orderNo);
        if (order.getPayStatus() != null && order.getPayStatus() == 1) {
            throw new BizException(ResultCode.OPERATION_CONFLICT, "订单已支付，请勿重复支付");
        }
        List<OrderItem> items = itemsOf(order.getId());

        PaymentRecord payment = new PaymentRecord();
        payment.setPayNo(BizNoGenerator.next("PAY"));
        payment.setOrderId(order.getId());
        payment.setOrderNo(order.getOrderNo());
        payment.setUserId(order.getUserId());
        payment.setPayChannel(1);
        payment.setTransactionId("420000" + System.currentTimeMillis());
        payment.setAmount(order.getPayAmount());
        payment.setPayStatus(1);
        payment.setPayTime(LocalDateTime.now());
        payment.setNotifyTime(LocalDateTime.now());
        payment.setCreatedAt(LocalDateTime.now());
        paymentRecordMapper.insert(payment);

        // 支付成功后扣库存、累加销量
        for (OrderItem item : items) {
            adjustStock(item);
        }

        BizOrder update = new BizOrder();
        update.setId(order.getId());
        update.setPayStatus(1);
        // 农特产品进入待发货 / 服务中，票务住宿类进入待出行
        update.setOrderStatus(order.getOrderType() != null && order.getOrderType() == 5 ? 3 : 2);
        update.setPaidAt(LocalDateTime.now());
        update.setUpdatedAt(LocalDateTime.now());
        bizOrderMapper.updateById(update);
        order = bizOrderMapper.selectById(order.getId());
        return new OrderView(order, items, payment);
    }

    /** 取消订单：未支付直接取消，已支付生成退款记录 */
    @Transactional(rollbackFor = Exception.class)
    public OrderView cancel(String orderNo, String reason) {
        BizOrder order = getOrder(orderNo);
        if (order.getOrderStatus() != null && order.getOrderStatus() == 4) {
            throw new BizException(ResultCode.OPERATION_CONFLICT, "订单已完成，无法取消");
        }
        List<OrderItem> items = itemsOf(order.getId());
        PaymentRecord payment = paymentRecordMapper.selectOne(Wrappers.<PaymentRecord>lambdaQuery()
                .eq(PaymentRecord::getOrderId, order.getId())
                .orderByDesc(PaymentRecord::getId).last("LIMIT 1"));

        BizOrder update = new BizOrder();
        update.setId(order.getId());
        update.setCancelReason(reason == null ? "用户取消" : reason);
        update.setUpdatedAt(LocalDateTime.now());
        if (order.getPayStatus() != null && order.getPayStatus() == 1) {
            RefundRecord refund = new RefundRecord();
            refund.setRefundNo(BizNoGenerator.next("RF"));
            refund.setOrderId(order.getId());
            refund.setPaymentId(payment == null ? null : payment.getId());
            refund.setRefundAmount(order.getPayAmount());
            refund.setRefundType(1);
            refund.setRefundReason(reason == null ? "用户取消订单" : reason);
            refund.setApplyUserId(order.getUserId());
            refund.setAuditStatus(1);
            refund.setRefundStatus(2);
            refund.setRefundTime(LocalDateTime.now());
            refund.setCreatedAt(LocalDateTime.now());
            refundRecordMapper.insert(refund);
            update.setPayStatus(2);
            update.setOrderStatus(6);
            update.setRefundStatus(2);
        } else {
            update.setOrderStatus(5);
        }
        bizOrderMapper.updateById(update);
        return new OrderView(bizOrderMapper.selectById(order.getId()), items, payment);
    }

    /** 我的订单（分页，含明细） */
    public PageResult<OrderView> myOrders(Long userId, long current, long size) {
        long uid = userId == null ? DEFAULT_USER_ID : userId;
        Page<BizOrder> page = bizOrderMapper.selectPage(new Page<>(current, size),
                Wrappers.<BizOrder>lambdaQuery()
                        .eq(BizOrder::getUserId, uid)
                        .orderByDesc(BizOrder::getId));
        List<OrderView> views = new ArrayList<>();
        for (BizOrder order : page.getRecords()) {
            views.add(new OrderView(order, itemsOf(order.getId()), null));
        }
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), views);
    }

    /** 订单详情 */
    public OrderView orderDetail(String orderNo) {
        BizOrder order = getOrder(orderNo);
        PaymentRecord payment = paymentRecordMapper.selectOne(Wrappers.<PaymentRecord>lambdaQuery()
                .eq(PaymentRecord::getOrderId, order.getId())
                .orderByDesc(PaymentRecord::getId).last("LIMIT 1"));
        return new OrderView(order, itemsOf(order.getId()), payment);
    }

    /** 后台订单列表（可按状态过滤） */
    public PageResult<BizOrder> pageOrders(Integer orderStatus, long current, long size) {
        Page<BizOrder> page = bizOrderMapper.selectPage(new Page<>(current, size),
                Wrappers.<BizOrder>lambdaQuery()
                        .eq(orderStatus != null, BizOrder::getOrderStatus, orderStatus)
                        .orderByDesc(BizOrder::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    private void adjustStock(OrderItem item) {
        Product product = productMapper.selectById(item.getProductId());
        if (product == null) {
            return;
        }
        Product update = new Product();
        update.setId(product.getId());
        update.setStock(Math.max(0, (product.getStock() == null ? 0 : product.getStock()) - item.getQuantity()));
        update.setSoldCount((product.getSoldCount() == null ? 0 : product.getSoldCount()) + item.getQuantity());
        update.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(update);
        if (item.getSkuId() != null) {
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            if (sku != null) {
                ProductSku skuUpdate = new ProductSku();
                skuUpdate.setId(sku.getId());
                skuUpdate.setStock(Math.max(0, (sku.getStock() == null ? 0 : sku.getStock()) - item.getQuantity()));
                skuUpdate.setSoldCount((sku.getSoldCount() == null ? 0 : sku.getSoldCount()) + item.getQuantity());
                productSkuMapper.updateById(skuUpdate);
            }
        }
    }

    private List<OrderItem> itemsOf(Long orderId) {
        return orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery()
                .eq(OrderItem::getOrderId, orderId)
                .orderByAsc(OrderItem::getId));
    }

    private BizOrder getOrder(String orderNo) {
        BizOrder order = bizOrderMapper.selectOne(Wrappers.<BizOrder>lambdaQuery()
                .eq(BizOrder::getOrderNo, orderNo)
                .last("LIMIT 1"));
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND, "订单不存在");
        }
        return order;
    }

    private String merchantName(Long merchantId) {
        Merchant merchant = merchantId == null ? null : merchantMapper.selectById(merchantId);
        return merchant == null ? "平台商户" : merchant.getMerchantName();
    }

    private String farmerName(Long farmerId) {
        Farmer farmer = farmerId == null ? null : farmerMapper.selectById(farmerId);
        return farmer == null ? "平台农户" : farmer.getFarmerName();
    }

    /** 商品类型（1农产 2民宿 3餐饮 4体验 5门票 6游玩）→ 订单类型（1门票 2民宿 3餐饮 4体验 5农产 6游玩） */
    private int toOrderType(Integer productType) {
        if (productType == null) {
            return 1;
        }
        return switch (productType) {
            case 1 -> 5;
            case 2 -> 2;
            case 3 -> 3;
            case 4 -> 4;
            case 5 -> 1;
            default -> 6;
        };
    }
}
