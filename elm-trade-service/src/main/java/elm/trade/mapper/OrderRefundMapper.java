package elm.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.trade.entity.OrderRefund;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface OrderRefundMapper extends BaseMapper<OrderRefund> {
    @Select("SELECT * FROM order_refunds WHERE order_id = #{orderId} FOR UPDATE")
    OrderRefund lockByOrderId(Long orderId);
}
