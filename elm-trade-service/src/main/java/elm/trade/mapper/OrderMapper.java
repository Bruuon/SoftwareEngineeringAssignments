package elm.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.trade.entity.Order;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 订单数据访问 */
@Mapper
public interface OrderMapper extends BaseMapper<Order> {
    @Select("SELECT * FROM orders WHERE id = #{id} FOR UPDATE")
    Order lockById(Long id);
}
