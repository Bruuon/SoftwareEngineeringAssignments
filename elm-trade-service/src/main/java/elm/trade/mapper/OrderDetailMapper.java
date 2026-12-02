package elm.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import elm.trade.entity.OrderDetail;

import org.apache.ibatis.annotations.Mapper;

/** 订单明细数据访问 */
@Mapper
public interface OrderDetailMapper extends BaseMapper<OrderDetail> {}
