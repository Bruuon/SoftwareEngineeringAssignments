package elm.shop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.shop.entity.Shop;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ShopMapper extends BaseMapper<Shop> {

    @Select(
            """
            SELECT id, merchant_id, shop_name, address, longitude, latitude, phone,
                   description, logo, min_order_amount, delivery_fee, audit_status,
                   business_status, platform_status, reject_reason, reviewed_by, reviewed_at,
                   closed_at, created_at, updated_at
              FROM shops
             WHERE id = #{id}
               FOR UPDATE
            """)
    Shop lockById(@Param("id") Long id);
}
