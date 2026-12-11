package elm.shop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.shop.entity.ShopAudit;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ShopAuditMapper extends BaseMapper<ShopAudit> {

    @Select(
            """
            SELECT id, shop_id, merchant_id, new_shop_name, new_address, new_longitude, new_latitude,
                   new_phone, status, reason, created_at, updated_at
              FROM shop_audit
             WHERE id = #{id}
               FOR UPDATE
            """)
    ShopAudit lockById(@Param("id") Long id);
}
