package elm.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.trade.entity.Order;

import org.apache.ibatis.annotations.Mapper;

/** 订单数据访问 */
@Mapper
public interface OrderMapper extends BaseMapper<Order> {}
