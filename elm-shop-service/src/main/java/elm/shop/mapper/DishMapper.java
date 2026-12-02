package elm.shop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.shop.entity.Dish;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DishMapper extends BaseMapper<Dish> {

    @Update(
            "UPDATE dishes "
                    + "SET stock = stock - #{qty}, updated_at = CURRENT_TIMESTAMP "
                    + "WHERE id = #{dishId} "
                    + "AND stock >= #{qty} "
                    + "AND is_deleted = 0")
    int deductStock(@Param("dishId") Long dishId, @Param("qty") int qty);

    @Update(
            "UPDATE dishes "
                    + "SET stock = stock + #{qty}, updated_at = CURRENT_TIMESTAMP "
                    + "WHERE id = #{dishId} "
                    + "AND is_deleted = 0")
    int restoreStock(@Param("dishId") Long dishId, @Param("qty") int qty);

    @Select(
            """
            SELECT id, shop_id, category_id, name, price,
                   stock, image, description, status, is_deleted AS deleted,
                   created_at, updated_at
              FROM dishes
             WHERE id = #{id} AND is_deleted = 0
               FOR UPDATE
            """)
    Dish lockById(@Param("id") Long id);
}
