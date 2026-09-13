package elm.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import elm.entity.ShoppingCartItem;
import org.apache.ibatis.annotations.Mapper;

/** 购物车条目数据访问 */
@Mapper
public interface ShoppingCartItemMapper extends BaseMapper<ShoppingCartItem> {
}
