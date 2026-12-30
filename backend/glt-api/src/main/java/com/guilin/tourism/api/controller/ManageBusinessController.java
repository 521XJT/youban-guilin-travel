package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.entity.trade.OrderItem;
import com.guilin.tourism.domain.entity.trade.PaymentRecord;
import com.guilin.tourism.domain.entity.trade.RefundRecord;
import com.guilin.tourism.domain.row.DistributionRow;
import com.guilin.tourism.service.manage.ManageOrderService;
import com.guilin.tourism.service.manage.ManageProductService;
import com.guilin.tourism.service.security.ChainRecordService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 助农商品管理 + 订单交易管理接口。
 *
 * <pre>
 * 商品：GET /manage/products            POST /manage/products/{id}/audit
 *       PUT /manage/products/{id}       POST /manage/products/{id}/stock
 *       POST /manage/products/{id}/status   GET /manage/products/stats   GET /manage/products/export
 * 订单：GET /manage/orders              GET /manage/orders/{orderNo}
 *       GET /manage/orders/{orderNo}/chain-verify   区块链篡改校验
 *       POST /manage/orders/{orderNo}/refund/audit  退款审核
 *       GET /manage/orders/stats        GET /manage/orders/export
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/manage")
public class ManageBusinessController {

    private final ManageProductService productService;
    private final ManageOrderService orderService;

    public ManageBusinessController(ManageProductService productService, ManageOrderService orderService) {
        this.productService = productService;
        this.orderService = orderService;
    }

    /* ---------------- 助农商品管理 ---------------- */

    @GetMapping("/products")
    @PreAuthorize("hasAuthority('product:manage')")
    public Result<PageResult<Product>> products(@RequestParam(required = false) Integer productType,
                                                @RequestParam(required = false) Integer auditStatus,
                                                @RequestParam(required = false) Integer status,
                                                @RequestParam(required = false) Integer farmerDirect,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size) {
        return Result.ok(productService.page(
                new ManageProductService.ProductQuery(productType, auditStatus, status, farmerDirect, keyword),
                page, size));
    }

    @PostMapping("/products/{productId}/audit")
    @PreAuthorize("hasAuthority('product:manage')")
    public Result<Product> auditProduct(@PathVariable Long productId,
                                        @RequestParam boolean approved,
                                        @RequestParam(required = false) String remark,
                                        @RequestParam(required = false) Long auditorId) {
        return Result.ok(approved ? "商品审核通过，已上架" : "已驳回并退回农户修改",
                productService.audit(productId, approved, remark, auditorId));
    }

    @PutMapping("/products/{productId}")
    @PreAuthorize("hasAuthority('product:manage')")
    public Result<Product> updateProduct(@PathVariable Long productId, @RequestBody Product product) {
        product.setId(productId);
        return Result.ok("商品信息已保存", productService.save(product));
    }

    @PostMapping("/products/{productId}/stock")
    @PreAuthorize("hasAuthority('product:manage')")
    public Result<Product> updateStock(@PathVariable Long productId,
                                       @RequestParam(required = false) Integer stock,
                                       @RequestParam(required = false) Integer delta) {
        return Result.ok("库存已更新", productService.updateStock(productId, stock, delta));
    }

    @PostMapping("/products/{productId}/status")
    @PreAuthorize("hasAuthority('product:manage')")
    public Result<Product> changeProductStatus(@PathVariable Long productId,
                                               @RequestParam boolean onShelf) {
        return Result.ok(onShelf ? "商品已上架" : "商品已下架", productService.changeStatus(productId, onShelf));
    }

    @GetMapping("/products/stats")
    @PreAuthorize("hasAuthority('product:manage')")
    public Result<Map<String, List<DistributionRow>>> productStats() {
        return Result.ok(Map.of(
                "salesRanking", productService.salesRanking(),
                "amountRanking", productService.amountRanking()));
    }

    @GetMapping("/products/export")
    @PreAuthorize("hasAuthority('product:manage')")
    public ResponseEntity<byte[]> exportProducts(@RequestParam(required = false) Integer productType,
                                                 @RequestParam(required = false) Integer auditStatus,
                                                 @RequestParam(required = false) Integer farmerDirect) {
        String csv = productService.exportCsv(
                new ManageProductService.ProductQuery(productType, auditStatus, null, farmerDirect, null));
        return csvResponse(csv, "products.csv");
    }

    /* ---------------- 订单交易管理 ---------------- */

    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('order:manage')")
    public Result<PageResult<BizOrder>> orders(@RequestParam(required = false) Integer orderStatus,
                                               @RequestParam(required = false) Integer payStatus,
                                               @RequestParam(required = false) Integer refundStatus,
                                               @RequestParam(required = false) Boolean farmerOnly,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(defaultValue = "1") long page,
                                               @RequestParam(defaultValue = "10") long size) {
        return Result.ok(orderService.page(
                new ManageOrderService.OrderQuery(orderStatus, payStatus, refundStatus, farmerOnly, keyword),
                page, size));
    }

    /** 订单详情：主表 + 明细 + 支付 + 退款记录 */
    @GetMapping("/orders/{orderNo}")
    @PreAuthorize("hasAuthority('order:manage')")
    public Result<Map<String, Object>> orderDetail(@PathVariable String orderNo) {
        BizOrder order = orderService.order(orderNo);
        List<OrderItem> items = orderService.items(orderNo);
        PaymentRecord payment = orderService.payment(orderNo);
        List<RefundRecord> refunds = orderService.refunds(orderNo);
        return Result.ok(Map.of(
                "items", items,
                "refunds", refunds,
                "payment", payment == null ? Map.of() : payment,
                "order", order == null ? Map.of() : order));
    }

    /** 区块链篡改校验：重算订单哈希与链上存证比对 */
    @PostMapping("/orders/{orderNo}/chain-verify")
    @PreAuthorize("hasAuthority('order:manage')")
    public Result<ChainRecordService.TamperCheck> verifyChain(@PathVariable String orderNo) {
        return Result.ok(orderService.verifyOrderChain(orderNo));
    }

    @PostMapping("/orders/{orderNo}/refund/audit")
    @PreAuthorize("hasAuthority('order:manage')")
    public Result<RefundRecord> auditRefund(@PathVariable String orderNo,
                                            @RequestParam boolean approved,
                                            @RequestParam(required = false) String reason,
                                            @RequestParam(required = false) Long operatorId,
                                            @RequestParam(required = false) String operatorName) {
        return Result.ok(approved ? "退款已通过" : "退款已驳回",
                orderService.auditRefund(orderNo, approved, reason, operatorId, operatorName));
    }

    @GetMapping("/orders/stats")
    @PreAuthorize("hasAuthority('order:manage')")
    public Result<Map<String, Object>> orderStats() {
        return Result.ok(Map.of(
                "stats", orderService.stats(),
                "topProducts", orderService.topProducts(),
                "topSpots", orderService.topSpots()));
    }

    @GetMapping("/orders/export")
    @PreAuthorize("hasAuthority('order:manage')")
    public ResponseEntity<byte[]> exportOrders(@RequestParam(required = false) Integer orderStatus,
                                               @RequestParam(required = false) Integer payStatus,
                                               @RequestParam(required = false) Boolean farmerOnly) {
        String csv = orderService.exportCsv(
                new ManageOrderService.OrderQuery(orderStatus, payStatus, null, farmerOnly, null));
        return csvResponse(csv, "orders.csv");
    }

    private ResponseEntity<byte[]> csvResponse(String csv, String fileName) {
        byte[] body = csv.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName)
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }
}