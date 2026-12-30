package com.guilin.tourism.service.merchant;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.merchant.Farmer;
import com.guilin.tourism.domain.entity.merchant.Merchant;
import com.guilin.tourism.domain.entity.merchant.MerchantApply;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.merchant.Shop;
import com.guilin.tourism.domain.mapper.merchant.FarmerMapper;
import com.guilin.tourism.domain.mapper.merchant.MerchantApplyMapper;
import com.guilin.tourism.domain.mapper.merchant.MerchantMapper;
import com.guilin.tourism.domain.mapper.merchant.ProductMapper;
import com.guilin.tourism.domain.mapper.merchant.ShopMapper;
import com.guilin.tourism.service.security.AuditLogService;
import com.guilin.tourism.service.security.ChainPayloads;
import com.guilin.tourism.service.security.ChainRecordService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 商户农户管理服务（商户农户与商品域）。
 *
 * <p>入驻链路：提交申请 → 平台审核 → 通过时自动建档（商户 / 农户）并把资质哈希上链。
 * 试点期商户、农户免费入驻，平台只在产生交易后按 5%~10% 分成。</p>
 */
@Service
public class MerchantService {

    private final MerchantApplyMapper applyMapper;
    private final MerchantMapper merchantMapper;
    private final FarmerMapper farmerMapper;
    private final ShopMapper shopMapper;
    private final ProductMapper productMapper;
    private final ChainRecordService chainRecordService;
    private final AuditLogService auditLogService;

    public MerchantService(MerchantApplyMapper applyMapper, MerchantMapper merchantMapper,
                           FarmerMapper farmerMapper, ShopMapper shopMapper, ProductMapper productMapper,
                           ChainRecordService chainRecordService, AuditLogService auditLogService) {
        this.applyMapper = applyMapper;
        this.merchantMapper = merchantMapper;
        this.farmerMapper = farmerMapper;
        this.shopMapper = shopMapper;
        this.productMapper = productMapper;
        this.chainRecordService = chainRecordService;
        this.auditLogService = auditLogService;
    }

    public record ApplyCommand(Integer applyType, String subjectName, String contactName, String contactPhone,
                               Long spotId, String county, String town, String village,
                               String mainCategory, String applyDesc) {
    }

    public record AuditCommand(boolean approved, String rejectReason, Long auditorId, String auditorName) {
    }

    /** 审核结果：申请单 + 通过时建档的商户 / 农户 */
    public record AuditResult(MerchantApply apply, Merchant merchant, Farmer farmer) {
    }

    /** 提交入驻申请（小程序或后台代提交） */
    @Transactional(rollbackFor = Exception.class)
    public MerchantApply submitApply(ApplyCommand command) {
        if (command == null || command.subjectName() == null || command.subjectName().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "申请主体名称不能为空");
        }
        MerchantApply apply = new MerchantApply();
        apply.setApplyNo(BizNoGenerator.next("AP"));
        apply.setApplyType(command.applyType() == null ? 2 : command.applyType());
        apply.setSubjectName(command.subjectName());
        apply.setContactName(command.contactName());
        apply.setContactPhone(command.contactPhone());
        apply.setSpotId(command.spotId());
        apply.setCounty(command.county());
        apply.setTown(command.town());
        apply.setVillage(command.village());
        apply.setMainCategory(command.mainCategory());
        apply.setApplyDesc(command.applyDesc());
        apply.setStatus(0);
        apply.setCreatedAt(LocalDateTime.now());
        apply.setUpdatedAt(LocalDateTime.now());
        applyMapper.insert(apply);
        return apply;
    }

    public PageResult<MerchantApply> pageApplies(Integer status, long current, long size) {
        Page<MerchantApply> page = applyMapper.selectPage(new Page<>(current, size),
                Wrappers.<MerchantApply>lambdaQuery()
                        .eq(status != null, MerchantApply::getStatus, status)
                        .orderByAsc(MerchantApply::getStatus)
                        .orderByDesc(MerchantApply::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /**
     * 审核入驻申请。通过时自动建档并把资质哈希上链存证。
     */
    @Transactional(rollbackFor = Exception.class)
    public AuditResult audit(Long applyId, AuditCommand command) {
        MerchantApply apply = applyMapper.selectById(applyId);
        if (apply == null) {
            throw new BizException(ResultCode.NOT_FOUND, "入驻申请不存在");
        }
        if (apply.getStatus() != null && apply.getStatus() == 1) {
            throw new BizException(ResultCode.OPERATION_CONFLICT, "该申请已审核通过");
        }
        MerchantApply update = new MerchantApply();
        update.setId(applyId);
        update.setAuditorId(command.auditorId());
        update.setAuditTime(LocalDateTime.now());
        update.setUpdatedAt(LocalDateTime.now());

        Merchant merchant = null;
        Farmer farmer = null;
        if (command.approved()) {
            update.setStatus(1);
            if (apply.getApplyType() != null && apply.getApplyType() == 1) {
                merchant = buildMerchant(apply);
                merchantMapper.insert(merchant);
            } else {
                farmer = buildFarmer(apply);
                farmerMapper.insert(farmer);
            }
            var chain = chainRecordService.record(ChainRecordService.BIZ_FARMER, apply.getId(), apply.getApplyNo(),
                    ChainPayloads.apply(apply),
                    (apply.getApplyType() != null && apply.getApplyType() == 1 ? "商户" : "农户")
                            + "入驻资质存证 · " + apply.getSubjectName());
            update.setChainRecordId(chain.getId());
        } else {
            update.setStatus(2);
            update.setRejectReason(command.rejectReason() == null ? "材料不符合要求" : command.rejectReason());
        }
        applyMapper.updateById(update);

        auditLogService.log(command.auditorId(), command.auditorName(), 2, "merchant",
                AuditLogService.ACTION_AUDIT, "merchant_apply", applyId,
                "{\"status\":" + apply.getStatus() + "}",
                "{\"status\":" + update.getStatus() + "}",
                (command.approved() ? "审核通过 " : "驳回 ") + apply.getSubjectName());

        return new AuditResult(applyMapper.selectById(applyId), merchant, farmer);
    }

    public List<Merchant> listMerchants() {
        return merchantMapper.selectList(Wrappers.<Merchant>lambdaQuery().orderByAsc(Merchant::getId));
    }

    public List<Farmer> listFarmers() {
        return farmerMapper.selectList(Wrappers.<Farmer>lambdaQuery().orderByAsc(Farmer::getId));
    }

    public List<Shop> listShops() {
        return shopMapper.selectList(Wrappers.<Shop>lambdaQuery().orderByAsc(Shop::getId));
    }

    public PageResult<Product> pageProducts(Integer auditStatus, long current, long size) {
        Page<Product> page = productMapper.selectPage(new Page<>(current, size),
                Wrappers.<Product>lambdaQuery()
                        .eq(auditStatus != null, Product::getAuditStatus, auditStatus)
                        .orderByAsc(Product::getStatus)
                        .orderByDesc(Product::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 商品上下架 */
    @Transactional(rollbackFor = Exception.class)
    public Product toggleProduct(Long productId, boolean onShelf, Long operatorId, String operatorName) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ResultCode.NOT_FOUND, "商品不存在");
        }
        Product update = new Product();
        update.setId(productId);
        update.setStatus(onShelf ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(update);
        auditLogService.log(operatorId, operatorName, 2, "merchant", AuditLogService.ACTION_UPDATE,
                "product", productId, "{\"status\":" + product.getStatus() + "}",
                "{\"status\":" + update.getStatus() + "}",
                (onShelf ? "上架 " : "下架 ") + product.getProductName());
        return productMapper.selectById(productId);
    }

    private Merchant buildMerchant(MerchantApply apply) {
        Merchant merchant = new Merchant();
        merchant.setMerchantCode(BizNoGenerator.next("MC"));
        merchant.setMerchantName(apply.getSubjectName());
        String category = apply.getMainCategory() == null ? "" : apply.getMainCategory();
        merchant.setMerchantType(category.contains("民宿") ? 1 : category.contains("餐饮") ? 2 : 4);
        merchant.setApplyId(apply.getId());
        merchant.setContactName(apply.getContactName());
        merchant.setContactPhone(apply.getContactPhone());
        merchant.setSpotId(apply.getSpotId());
        merchant.setCommissionRate(new BigDecimal("6.00"));
        merchant.setScore(new BigDecimal("5.0"));
        merchant.setOrderCount(0);
        merchant.setStatus(1);
        merchant.setCreatedAt(LocalDateTime.now());
        return merchant;
    }

    private Farmer buildFarmer(MerchantApply apply) {
        Farmer farmer = new Farmer();
        farmer.setFarmerCode(BizNoGenerator.next("FM"));
        farmer.setFarmerName(apply.getSubjectName());
        farmer.setApplyId(apply.getId());
        farmer.setPhone(apply.getContactPhone());
        farmer.setCounty(apply.getCounty());
        farmer.setTown(apply.getTown());
        farmer.setVillage(apply.getVillage());
        farmer.setFarmerType(apply.getSubjectName() != null && apply.getSubjectName().contains("合作社") ? 4 : 1);
        farmer.setCommissionRate(new BigDecimal("10.00"));
        farmer.setVerifyStatus(1);
        farmer.setScore(new BigDecimal("5.0"));
        farmer.setOrderCount(0);
        farmer.setStatus(1);
        farmer.setCreatedAt(LocalDateTime.now());
        return farmer;
    }
}
