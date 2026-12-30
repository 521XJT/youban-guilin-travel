package com.guilin.tourism.domain.row;

import lombok.Data;

import java.math.BigDecimal;

/** 商品卡片行：product 关联 shop 与经营主体后的展示投影。 */
@Data
public class ProductCardRow {

    private Long id;
    private String productName;
    private Integer productType;
    private BigDecimal price;
    private BigDecimal marketPrice;
    private String unit;
    private Integer stock;
    private Integer soldCount;
    private Integer isFarmerDirect;
    private String originPlace;
    private String shelfLife;
    private String deliveryNote;
    private Long coverMediaId;
    private Long shopId;
    private String shopName;
    private Integer shopType;
    private Integer ownerType;
    private String ownerName;
    private Long spotId;
    private BigDecimal commissionRate;
    private String county;
    private String village;
}
