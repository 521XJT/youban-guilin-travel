package com.guilin.tourism.service.manage;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.mapper.merchant.ProductMapper;
import com.guilin.tourism.domain.row.DistributionRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 助农商品管理服务：商品审核、信息维护、库存调整、销量统计与报表导出。
 * 对应大创方案里的「助农商品管理模块」。
 */
@Service
public class ManageProductService {

    public record ProductQuery(Integer productType, Integer auditStatus, Integer status,
                               Integer farmerDirect, String keyword) {
    }

    private final ProductMapper productMapper;

    public ManageProductService(ProductMapper productMapper) {
        this.productMapper = productMapper;
    }

    public PageResult<Product> page(ProductQuery q, long current, long size) {
        Page<Product> page = productMapper.selectPage(new Page<>(current, size), build(q));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 商品审核：通过后才在小程序展示；驳回要带上修改意见退回农户 */
    @Transactional(rollbackFor = Exception.class)
    public Product audit(Long productId, boolean approved, String remark, Long auditorId) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ResultCode.NOT_FOUND, "商品不存在");
        }
        if (product.getAuditStatus() != null && product.getAuditStatus() == 1 && approved) {
            throw new BizException(ResultCode.OPERATION_CONFLICT, "该商品已审核通过");
        }
        if (!approved && (remark == null || remark.isBlank())) {
            throw new BizException(ResultCode.PARAM_ERROR, "驳回商品必须填写修改意见");
        }
        Product update = new Product();
        update.setId(productId);
        update.setAuditStatus(approved ? 1 : 2);
        update.setAuditRemark(remark);
        update.setAuditorId(auditorId);
        // 审核通过后自动上架，驳回则强制下架
        update.setStatus(approved ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(update);
        return productMapper.selectById(productId);
    }

    /** 编辑商品信息（价格、库存、分类、产地等都走这里） */
    @Transactional(rollbackFor = Exception.class)
    public Product save(Product product) {
        if (product.getId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "缺少商品 ID");
        }
        if (product.getPrice() != null && product.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "价格不能为负数");
        }
        product.setAuditStatus(null);
        product.setAuditorId(null);
        product.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(product);
        return productMapper.selectById(product.getId());
    }

    /** 库存调整：支持传入增量（盘点补货）或直接设定 */
    @Transactional(rollbackFor = Exception.class)
    public Product updateStock(Long productId, Integer stock, Integer delta) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ResultCode.NOT_FOUND, "商品不存在");
        }
        int current = product.getStock() == null ? 0 : product.getStock();
        int target = stock != null ? stock : current + (delta == null ? 0 : delta);
        if (target < 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "库存不能为负数");
        }
        Product update = new Product();
        update.setId(productId);
        update.setStock(target);
        update.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(update);
        return productMapper.selectById(productId);
    }

    /** 上架 / 下架 */
    @Transactional(rollbackFor = Exception.class)
    public Product changeStatus(Long productId, boolean onShelf) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ResultCode.NOT_FOUND, "商品不存在");
        }
        if (onShelf && product.getAuditStatus() != null && product.getAuditStatus() == 2) {
            throw new BizException(ResultCode.OPERATION_CONFLICT, "审核未通过的商品不能上架");
        }
        Product update = new Product();
        update.setId(productId);
        update.setStatus(onShelf ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        productMapper.updateById(update);
        return productMapper.selectById(productId);
    }

    /** 商品销量排行（按累计销量） */
    public List<DistributionRow> salesRanking() {
        List<Product> all = productMapper.selectList(Wrappers.<Product>lambdaQuery()
                .orderByDesc(Product::getSoldCount));
        List<DistributionRow> rows = new ArrayList<>();
        for (Product p : all) {
            if (rows.size() >= 10) {
                break;
            }
            DistributionRow row = new DistributionRow();
            row.setLabel(p.getProductName());
            row.setValue(p.getSoldCount() == null ? 0 : p.getSoldCount());
            rows.add(row);
        }
        return rows;
    }

    /** 助农商品销售额排行（售价 × 销量，近似口径） */
    public List<DistributionRow> amountRanking() {
        List<Product> all = productMapper.selectList(Wrappers.<Product>lambdaQuery());
        all.sort(Comparator.comparing((Product p) -> amount(p)).reversed());
        List<DistributionRow> rows = new ArrayList<>();
        for (Product p : all) {
            if (rows.size() >= 8) {
                break;
            }
            DistributionRow row = new DistributionRow();
            row.setLabel(p.getProductName());
            row.setValue(amount(p).intValue());
            rows.add(row);
        }
        return rows;
    }

    public String exportCsv(ProductQuery q) {
        List<Product> list = productMapper.selectList(build(q));
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("商品编码,商品名称,类型,售价,库存,累计销量,是否农户直供,产地,审核状态,上下架状态\n");
        for (Product p : list) {
            sb.append(p.getProductCode()).append(',')
              .append(p.getProductName()).append(',')
              .append(typeName(p.getProductType())).append(',')
              .append(p.getPrice()).append(',')
              .append(p.getStock()).append(',')
              .append(p.getSoldCount()).append(',')
              .append(p.getIsFarmerDirect() != null && p.getIsFarmerDirect() == 1 ? "是" : "否").append(',')
              .append(p.getOriginPlace() == null ? "" : p.getOriginPlace()).append(',')
              .append(p.getAuditStatus() != null && p.getAuditStatus() == 1 ? "已通过" : "待审核").append(',')
              .append(p.getStatus() != null && p.getStatus() == 1 ? "在售" : "已下架").append('\n');
        }
        return sb.toString();
    }

    private BigDecimal amount(Product p) {
        BigDecimal price = p.getPrice() == null ? BigDecimal.ZERO : p.getPrice();
        int sold = p.getSoldCount() == null ? 0 : p.getSoldCount();
        return price.multiply(BigDecimal.valueOf(sold));
    }

    private LambdaQueryWrapper<Product> build(ProductQuery q) {
        ProductQuery query = q == null ? new ProductQuery(null, null, null, null, null) : q;
        return Wrappers.<Product>lambdaQuery()
                .eq(query.productType() != null, Product::getProductType, query.productType())
                .eq(query.auditStatus() != null, Product::getAuditStatus, query.auditStatus())
                .eq(query.status() != null, Product::getStatus, query.status())
                .eq(query.farmerDirect() != null, Product::getIsFarmerDirect, query.farmerDirect())
                .like(query.keyword() != null && !query.keyword().isBlank(), Product::getProductName, query.keyword())
                .orderByAsc(Product::getAuditStatus)
                .orderByDesc(Product::getSoldCount);
    }

    public static String typeName(Integer t) {
        if (t == null) return "其他";
        return switch (t) {
            case 1 -> "农特产品"; case 2 -> "民宿房型"; case 3 -> "餐饮套餐";
            case 4 -> "乡村体验"; case 5 -> "景区门票"; default -> "游玩项目";
        };
    }
}