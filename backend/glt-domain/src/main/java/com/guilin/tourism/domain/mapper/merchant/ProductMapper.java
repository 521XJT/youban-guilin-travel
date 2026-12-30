package com.guilin.tourism.domain.mapper.merchant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.row.ProductCardRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** 商品 Mapper（商户农户与商品域）。 */
@Mapper
public interface ProductMapper extends BaseMapper<Product> {

    /**
     * 小程序商品卡列表：商品关联店铺与经营主体，农户直供的商品带出产地信息。
     * productType / spotId / farmerDirect 为空表示不过滤。
     */
    @Select("""
            <script>
            SELECT p.id, p.product_name, p.product_type, p.price, p.market_price, p.unit,
                   p.stock, p.sold_count, p.is_farmer_direct, p.origin_place, p.shelf_life,
                   p.delivery_note, p.cover_media_id,
                   s.id AS shop_id, s.shop_name, s.shop_type, s.owner_type, s.spot_id, s.commission_rate,
                   CASE WHEN s.owner_type = 2 THEN f.farmer_name ELSE m.merchant_name END AS owner_name,
                   f.county AS county, f.village AS village
            FROM product p
            JOIN shop s ON s.id = p.shop_id
            LEFT JOIN merchant m ON m.id = s.merchant_id
            LEFT JOIN farmer f ON f.id = s.farmer_id
            WHERE p.is_deleted = 0 AND s.is_deleted = 0
              AND p.status = 1 AND p.audit_status = 1 AND s.status = 1
              <if test="productType != null"> AND p.product_type = #{productType} </if>
              <if test="spotId != null"> AND s.spot_id = #{spotId} </if>
              <if test="farmerDirect != null"> AND p.is_farmer_direct = #{farmerDirect} </if>
            ORDER BY p.sort_no, p.sold_count DESC, p.id
            </script>
            """)
    List<ProductCardRow> selectProductCards(@Param("productType") Integer productType,
                                            @Param("spotId") Long spotId,
                                            @Param("farmerDirect") Integer farmerDirect);
}
