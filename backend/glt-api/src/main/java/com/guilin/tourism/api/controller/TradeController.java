package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.row.ProductCardRow;
import com.guilin.tourism.service.trade.TradeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import com.guilin.tourism.api.security.SecurityUtils;

/**
 * 交易接口：商品浏览、下单支付、订单查询。
 *
 * <pre>
 * GET  /api/v1/trade/products                    商品 / 服务列表（助农、民宿、餐饮、体验、门票）
 * GET  /api/v1/trade/products/{productId}        商品详情
 * POST /api/v1/trade/orders                      下单（自动拆出履约方与平台分成，并写入存证）
 * POST /api/v1/trade/orders/{orderNo}/pay        支付回调（本地演示直接调用）
 * POST /api/v1/trade/orders/{orderNo}/cancel     取消订单（已支付自动生成退款单）
 * GET  /api/v1/trade/orders/mine                 我的订单
 * GET  /api/v1/trade/orders/{orderNo}            订单详情
 * GET  /api/v1/trade/orders                      后台订单列表
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/trade")
public class TradeController {

    private final TradeService tradeService;

    public TradeController(TradeService tradeService) {
        this.tradeService = tradeService;
    }

    @GetMapping("/products")
    public Result<List<ProductCardRow>> products(@RequestParam(required = false) Integer productType,
                                                 @RequestParam(required = false) Long spotId,
                                                 @RequestParam(required = false) Integer farmerDirect) {
        return Result.ok(tradeService.listProducts(productType, spotId, farmerDirect));
    }

    @GetMapping("/products/{productId}")
    public Result<ProductCardRow> product(@PathVariable Long productId) {
        return Result.ok(tradeService.getProduct(productId));
    }

    @PostMapping("/orders")
    public Result<TradeService.OrderView> createOrder(@RequestBody TradeService.OrderCreateCommand command) {
        return Result.ok("下单成功，请完成支付", tradeService.createOrder(command));
    }

    @PostMapping("/orders/{orderNo}/pay")
    public Result<TradeService.OrderView> pay(@PathVariable String orderNo) {
        return Result.ok("支付成功", tradeService.pay(orderNo));
    }

    @PostMapping("/orders/{orderNo}/cancel")
    public Result<TradeService.OrderView> cancel(@PathVariable String orderNo,
                                                 @RequestParam(required = false) String reason) {
        return Result.ok("订单已取消", tradeService.cancel(orderNo, reason));
    }

    @GetMapping("/orders/mine")
    public Result<PageResult<TradeService.OrderView>> myOrders(@RequestParam(required = false) Long userId,
                                                               @RequestParam(defaultValue = "1") long page,
                                                               @RequestParam(defaultValue = "10") long size) {
        return Result.ok(tradeService.myOrders(SecurityUtils.resolveUserId(userId), page, size));
    }

    @GetMapping("/orders/{orderNo}")
    public Result<TradeService.OrderView> orderDetail(@PathVariable String orderNo) {
        return Result.ok(tradeService.orderDetail(orderNo));
    }

    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('order:view')")
    public Result<PageResult<BizOrder>> pageOrders(@RequestParam(required = false) Integer orderStatus,
                                                   @RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        return Result.ok(tradeService.pageOrders(orderStatus, page, size));
    }
}
