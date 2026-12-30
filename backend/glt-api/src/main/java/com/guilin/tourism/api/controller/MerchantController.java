package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.merchant.Farmer;
import com.guilin.tourism.domain.entity.merchant.Merchant;
import com.guilin.tourism.domain.entity.merchant.MerchantApply;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.merchant.Shop;
import com.guilin.tourism.service.merchant.MerchantService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 商户与农户管理接口。
 *
 * <pre>
 * POST /api/v1/merchant/applies                  提交入驻申请
 * GET  /api/v1/merchant/applies                  入驻申请列表（按状态筛选）
 * POST /api/v1/merchant/applies/{id}/audit       审核（通过时自动建档并上链资质存证）
 * GET  /api/v1/merchant/farmers                  农户列表（助农专区）
 * GET  /api/v1/merchant/merchants                商户列表
 * GET  /api/v1/merchant/shops                    店铺列表
 * GET  /api/v1/merchant/products                 商品管理列表
 * POST /api/v1/merchant/products/{id}/shelf      商品上架 / 下架
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/merchant")
public class MerchantController {

    private final MerchantService merchantService;

    public MerchantController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    @PostMapping("/applies")
    public Result<MerchantApply> submitApply(@RequestBody MerchantService.ApplyCommand command) {
        return Result.ok("入驻申请已提交，平台将在 1 个工作日内审核", merchantService.submitApply(command));
    }

    @GetMapping("/applies")
    @PreAuthorize("hasAuthority('merchant:apply:audit')")
    public Result<PageResult<MerchantApply>> applies(@RequestParam(required = false) Integer status,
                                                     @RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "10") long size) {
        return Result.ok(merchantService.pageApplies(status, page, size));
    }

    @PostMapping("/applies/{applyId}/audit")
    @PreAuthorize("hasAuthority('merchant:apply:audit')")
    public Result<MerchantService.AuditResult> audit(@PathVariable Long applyId,
                                                     @RequestBody MerchantService.AuditCommand command) {
        return Result.ok(command.approved() ? "审核通过" : "已驳回", merchantService.audit(applyId, command));
    }

    @GetMapping("/farmers")
    @PreAuthorize("hasAuthority('merchant:apply:audit')")
    public Result<List<Farmer>> farmers() {
        return Result.ok(merchantService.listFarmers());
    }

    @GetMapping("/merchants")
    @PreAuthorize("hasAuthority('merchant:apply:audit')")
    public Result<List<Merchant>> merchants() {
        return Result.ok(merchantService.listMerchants());
    }

    @GetMapping("/shops")
    @PreAuthorize("hasAuthority('merchant:apply:audit')")
    public Result<List<Shop>> shops() {
        return Result.ok(merchantService.listShops());
    }

    @GetMapping("/products")
    @PreAuthorize("hasAuthority('merchant:product:manage')")
    public Result<PageResult<Product>> products(@RequestParam(required = false) Integer auditStatus,
                                                @RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size) {
        return Result.ok(merchantService.pageProducts(auditStatus, page, size));
    }

    @PostMapping("/products/{productId}/shelf")
    @PreAuthorize("hasAuthority('merchant:product:manage')")
    public Result<Product> shelf(@PathVariable Long productId,
                                 @RequestParam(defaultValue = "true") boolean onShelf,
                                 @RequestParam(required = false) Long operatorId,
                                 @RequestParam(required = false) String operatorName) {
        return Result.ok(onShelf ? "商品已上架" : "商品已下架",
                merchantService.toggleProduct(productId, onShelf, operatorId, operatorName));
    }
}
