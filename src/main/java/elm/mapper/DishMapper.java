package elm.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.entity.Dish;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DishMapper extends BaseMapper<Dish> {

    int deductStock(
            @Param("dishId") Long dishId,
            @Param("qty") int qty
    );
}